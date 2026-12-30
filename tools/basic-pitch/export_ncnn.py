#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Converts the Basic Pitch model to the NCNN format the app ships.

The app ships base/src/main/resources/basic_pitch/nmp.ncnn.param and nmp.ncnn.bin, made from
basic_pitch/saved_models/icassp_2022/nmp.onnx of Spotify basic-pitch 0.4.0
(sha256 2c3c1d144bfa61ad236e92e169c13535c880469a12a047d4e73451f2c059a0ec).

NCNN's converter cannot read that file as it is: its front-end (a constant-Q transform written
with 1D convolutions, reshapes and a batch normalisation) uses operators and tensor shapes NCNN
has no layer for. So the network is written again here in PyTorch, with the weights of the ONNX
file, in a form that needs only plain NCNN layers, and that module is converted with pnnx:

  * every tensor has four dimensions (batch, channels, height, width) from end to end;
  * the two kernel convolutions of an octave (real and imaginary part) are one convolution, and
    the factor each frequency bin is scaled with is folded into its weights;
  * minimum and maximum of the level are taken over all dimensions but the batch;
  * the division by the level range adds 1e-20 instead of testing for zero.

Usage (Python 3.11 or newer):

  python3 -m venv venv
  venv/bin/pip install torch==2.14.1 pnnx==20261020 onnx==1.24.0 numpy
  venv/bin/pip install onnxruntime==1.32.0 ncnn==1.0.20261020   # only for --verify
  venv/bin/python tools/basic-pitch/export_ncnn.py path/to/nmp.onnx [--verify] [--out DIR]

Without --out the two files are written to base/src/main/resources/basic_pitch/. --verify runs
the original with ONNX Runtime and the result with NCNN on a set of signals and prints the
largest difference of the three outputs (expected: about 1e-3 on values between 0 and 1).
"""

import argparse
import hashlib
import pathlib
import shutil
import subprocess
import sys
import tempfile

import numpy as np
import onnx
import torch
import torch.nn as nn
import torch.nn.functional as F
from onnx import numpy_helper

EXPECTED_SHA256 = "2c3c1d144bfa61ad236e92e169c13535c880469a12a047d4e73451f2c059a0ec"
REPO = pathlib.Path(__file__).resolve().parents[2]
RESOURCES = REPO / "base/src/main/resources/basic_pitch"

N_SAMPLES = 43844  # one model window at 22050 Hz
N_FRAMES = 172
N_BINS = 309  # CQT bins, three per semitone
N_OCTAVES = 9
BINS_PER_OCTAVE = 36
N_CONTOUR_BINS = 264
SUB_HARMONIC_SHIFT = 36  # half the frequency: one octave down
HARMONIC_SHIFTS = [36, 57, 72, 84, 93, 101]  # harmonics 2..7 in CQT bins

# The ONNX file's outputs, in the order the NCNN model returns them (out0, out1, out2).
ONNX_OUTPUTS = {
    "onset": "StatefulPartitionedCall:2",
    "note": "StatefulPartitionedCall:1",
    "contour": "StatefulPartitionedCall:0",
}
# Nodes of the ONNX graph that hold constants needed here.
NODE_BIN_SCALE = 185
NODE_NORM_SCALE = 211
NODE_NORM_SHIFT = 212


class BasicPitch(nn.Module):
    """Basic Pitch with the weights of nmp.onnx; input [1, 1, 1, 43844], audio at 22050 Hz."""

    def __init__(self, onnx_path):
        super().__init__()
        graph = onnx.load(str(onnx_path)).graph
        init = {t.name: numpy_helper.to_array(t) for t in graph.initializer}
        nodes = list(graph.node)
        convs = [n for n in nodes if n.op_type == "Conv"]

        def weight(node):
            return torch.from_numpy(init[node.input[1]].copy())

        def bias(node):
            return torch.from_numpy(init[node.input[2]].copy())

        # Front-end. Per octave: two kernel convolutions (36 bins each, real and imaginary part)
        # and, except for the last octave, the low-pass that halves the sample rate.
        scale = torch.from_numpy(init[nodes[NODE_BIN_SCALE].input[1]].copy()).reshape(N_BINS)
        self.kernels = nn.ModuleList()
        self.low_pass = nn.ModuleList()
        ci = 0
        for k in range(N_OCTAVES):
            real, imag = convs[ci], convs[ci + 1]
            ci += 2
            # The 309 bins in their final order start with the lowest octave, of which only the
            # upper 21 bins exist; "first" is where this octave's bins start in that order.
            last = k == N_OCTAVES - 1
            missing = N_OCTAVES * BINS_PER_OCTAVE - N_BINS  # 15
            keep = slice(missing, BINS_PER_OCTAVE) if last else slice(0, BINS_PER_OCTAVE)
            first = max((N_OCTAVES - 1 - k) * BINS_PER_OCTAVE - missing, 0)
            s = scale[first : first + (keep.stop - keep.start)].reshape(-1, 1, 1, 1)
            w_real, w_imag = weight(real)[keep] * s, weight(imag)[keep] * s
            b_real, b_imag = bias(real)[keep] * s.flatten(), bias(imag)[keep] * s.flatten()
            conv = nn.Conv2d(1, 2 * w_real.shape[0], (1, 256), stride=(1, 256 >> k))
            conv.weight.data = torch.cat([w_real, w_imag])
            conv.bias.data = torch.cat([b_real, b_imag])
            self.kernels.append(conv)
            if not last:
                low = convs[ci]
                ci += 1
                lp = nn.Conv2d(1, 1, (1, 256), stride=(1, 2))
                lp.weight.data = weight(low)
                lp.bias.data = bias(low)
                self.low_pass.append(lp)

        rest = convs[ci:]
        if len(rest) != 6:
            raise ValueError(f"expected 6 convolutions after the front-end, found {len(rest)}")

        def conv2d(node, stride, padding):
            w = weight(node)
            c = nn.Conv2d(w.shape[1], w.shape[0], w.shape[2:], stride=stride, padding=padding)
            c.weight.data = w
            c.bias.data = bias(node)
            return c

        self.onset_in = conv2d(rest[0], (1, 3), (2, 1))  # 5x5 on the stacked CQT
        self.contour_1 = conv2d(rest[1], 1, (1, 19))  # 3x39
        self.contour_2 = conv2d(rest[2], 1, (2, 2))  # 5x5
        self.note_1 = conv2d(rest[3], (1, 3), (3, 2))  # 7x7
        self.note_2 = conv2d(rest[4], 1, (3, 1))  # 7x3
        self.onset_out = conv2d(rest[5], 1, (1, 1))  # 3x3
        self.norm_scale = float(init[nodes[NODE_NORM_SCALE].input[1]].reshape(-1)[0])
        self.norm_shift = float(init[nodes[NODE_NORM_SHIFT].input[1]].reshape(-1)[0])

    def forward(self, x):
        power = []
        for k in range(N_OCTAVES):
            y = self.kernels[k](F.pad(x, (128, 128, 0, 0), mode="reflect"))  # [1, 2n, 1, 172]
            n = y.shape[1] // 2
            real, imag = y[:, :n], y[:, n:]
            power.append(real * real + imag * imag)
            if k < N_OCTAVES - 1:
                x = self.low_pass[k](F.pad(x, (127, 127, 0, 0)))
        p = torch.cat(power[::-1], dim=1)  # [1, 309, 1, 172]
        p = p.permute(0, 2, 3, 1)  # [1, 1, 172, 309]
        db = torch.log(p + 1e-10) * (10.0 / 2.302585092994046)
        db = db - torch.amin(db, dim=(1, 2, 3), keepdim=True)
        db = db / (torch.amax(db, dim=(1, 2, 3), keepdim=True) + 1e-20)
        c = db * self.norm_scale + self.norm_shift
        # Harmonic stacking: the same picture shifted by the distance of each harmonic.
        channels = [F.pad(c, (SUB_HARMONIC_SHIFT, 0, 0, 0))[:, :, :, :N_CONTOUR_BINS], c[:, :, :, :N_CONTOUR_BINS]]
        padded = F.pad(c, (0, HARMONIC_SHIFTS[-1] + N_CONTOUR_BINS - N_BINS, 0, 0))
        for shift in HARMONIC_SHIFTS:
            channels.append(padded[:, :, :, shift : shift + N_CONTOUR_BINS])
        h = torch.cat(channels, dim=1)  # [1, 8, 172, 264]
        contour = torch.sigmoid(self.contour_2(torch.relu(self.contour_1(h))))
        note = torch.sigmoid(self.note_2(torch.relu(self.note_1(contour))))
        onset = torch.sigmoid(self.onset_out(torch.cat([note, torch.relu(self.onset_in(h))], dim=1)))
        return onset, note, contour  # [1, 1, 172, 88], [1, 1, 172, 88], [1, 1, 172, 264]


def test_signals():
    rs = np.random.RandomState(1)
    t = np.arange(N_SAMPLES) / 22050.0
    out = {"noise": rs.randn(N_SAMPLES) * 0.1, "silence": np.zeros(N_SAMPLES)}
    tones = {"c5": [523.25], "chord": [523.25, 659.26, 783.99], "low": [196.0, 392.0], "high": [1568.0, 2093.0]}
    for name, freqs in tones.items():
        mix = sum(sum(a * np.sin(2 * np.pi * f * h * t) for h, a in ((1, 0.5), (2, 0.3), (3, 0.15))) for f in freqs)
        out[name] = mix / len(freqs) + rs.randn(N_SAMPLES) * 0.002
    out["sweep"] = 0.4 * np.sin(2 * np.pi * (200 + 600 * t) * t)
    return {k: v.astype(np.float32) for k, v in out.items()}


def export(onnx_path, out_dir):
    pnnx = shutil.which("pnnx") or str(pathlib.Path(sys.executable).with_name("pnnx"))
    model = BasicPitch(onnx_path).eval()
    torch.manual_seed(0)
    example = torch.randn(1, 1, 1, N_SAMPLES) * 0.1
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        torch.jit.trace(model, example).save(str(tmp / "nmp.pt"))
        # fp16=0: the weights stay single precision, as the app computes in single precision.
        subprocess.run([pnnx, "nmp.pt", f"inputshape=[1,1,1,{N_SAMPLES}]", "fp16=0"], cwd=tmp, check=True, stdout=subprocess.DEVNULL)
        out_dir.mkdir(parents=True, exist_ok=True)
        for name in ("nmp.ncnn.param", "nmp.ncnn.bin"):
            shutil.copyfile(tmp / name, out_dir / name)
            digest = hashlib.sha256((out_dir / name).read_bytes()).hexdigest()
            print(f"wrote {out_dir / name}  sha256 {digest}")
    return model


def verify(onnx_path, out_dir):
    import ncnn
    import onnxruntime

    session = onnxruntime.InferenceSession(str(onnx_path), providers=["CPUExecutionProvider"])
    net = ncnn.Net()
    net.opt.use_fp16_packed = net.opt.use_fp16_storage = net.opt.use_fp16_arithmetic = False
    net.opt.num_threads = 1
    if net.load_param(str(out_dir / "nmp.ncnn.param")) or net.load_model(str(out_dir / "nmp.ncnn.bin")):
        sys.exit("NCNN could not load the exported model")
    worst = 0.0
    flips = 0
    for name, signal in test_signals().items():
        reference = session.run(list(ONNX_OUTPUTS.values()), {session.get_inputs()[0].name: signal.reshape(1, -1, 1)})
        extractor = net.create_extractor()
        # ncnn.Mat does not copy the array: clone it, or the input is gone before the run.
        extractor.input("in0", ncnn.Mat(np.ascontiguousarray(signal.reshape(1, 1, -1))).clone())
        diffs = []
        for i, ref in enumerate(reference):
            out = np.array(extractor.extract(f"out{i}")[1]).reshape(N_FRAMES, -1)
            diffs.append(float(np.abs(ref[0] - out).max()))
            flips += int(((ref[0] > 0.5) != (out > 0.5)).sum())
        worst = max(worst, *diffs)
        print(f"{name:8} largest difference onset/note/contour: " + " ".join(f"{d:.1e}" for d in diffs))
    print(f"largest difference {worst:.1e}, values on the other side of 0.5: {flips}")
    if worst > 5e-3:
        sys.exit("the exported model differs from the original by more than 5e-3")


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    parser.add_argument("onnx", type=pathlib.Path, help="nmp.onnx of basic-pitch 0.4.0")
    parser.add_argument("--out", type=pathlib.Path, default=RESOURCES, help="directory for the two NCNN files")
    parser.add_argument("--verify", action="store_true", help="compare the result with the original")
    args = parser.parse_args()
    digest = hashlib.sha256(args.onnx.read_bytes()).hexdigest()
    if digest != EXPECTED_SHA256:
        sys.exit(f"unexpected model {args.onnx}: sha256 {digest}, expected {EXPECTED_SHA256}")
    export(args.onnx, args.out)
    if args.verify:
        verify(args.onnx, args.out)


if __name__ == "__main__":
    main()
