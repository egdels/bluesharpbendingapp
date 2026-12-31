#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Turns harmonica recordings into test data for the pitch detectors.

The recordings themselves are not part of the repository. Put them, in any format ffmpeg reads,
into a folder of their own and run

  python3 -m venv venv
  venv/bin/pip install numpy librosa soundfile
  venv/bin/python tools/pitch-corpus/prepare.py RECORDINGS_FOLDER CORPUS_FOLDER

For every recording the corpus folder then holds

  <name>__+0.wav        the recording, one channel, 44100 Hz, 16 bit
  <name>__+0.csv        what is played in it, every 256 samples: time_s, f0_hz, state
  <name>__-3.wav ...    the same piece in other keys, with their own .csv

and base's recording benchmark (./gradlew :base:recordingBenchmark -Precordings=CORPUS_FOLDER)
measures the detectors against it.

Other keys. A recording is moved to another key by reading its samples at another rate: every
frequency in it is multiplied by the same factor, exactly, and nothing is smeared as it is by a
method that keeps the tempo. The piece gets faster or slower by that factor, which does not matter
to a detector that looks at 46 ms at a time. Reeds, mouth and room move with the pitch, as they
roughly do on a harp in another key.

What is played. Nobody wrote down the notes of these recordings, so the reference is computed:
pYIN (a probabilistic YIN with a path through the whole piece, which sees 93 ms at a time and the
notes before and after) follows the pitch of every version on its own. A moment counts as

  V  a note, where the versions agree on the pitch (moved back to the original key) within 30
     cents; its pitch is the median of what the versions say;
  U  no note, where every version says so and the signal is weak;
  X  anything else: chords (which repeat at the rate of a low note that nobody plays, and are
     told from a note by their missing partials), the beginning and end of notes, places where
     the reference itself is unsure. These moments are not counted for or against a detector.

So the reference is not the truth: it is right to about 10 cents where it says V. It tells whether
a detector finds the note, takes an overtone or an octave for it, or hears a note in breath noise.
How exact a detector is to the cent is measured with the synthetic signals of the other benchmark.
"""

import argparse
import csv
import subprocess
import sys
from pathlib import Path

import librosa
import numpy as np
import soundfile

RATE = 44100
HOP = 256
FRAME = 4096
# In semitones. Sharp and flat, small and large, so that every piece is heard in seven keys.
SHIFTS = [0, -5, -3, -1, 2, 4, 7]
# The lowest and highest note a harp in the app can sound, with room for the shifts.
F_MIN = 70.0
F_MAX = 3600.0
AGREE_CENTS = 30.0
MIN_VERSIONS = 5
# Below this level (relative to the loudest 93 ms of the piece) nothing is played.
SILENCE_DB = -35.0
AUDIO = {".wav", ".ogg", ".oga", ".mp3", ".flac", ".m4a", ".opus", ".aiff", ".aif", ".wma"}


def decode(path: Path) -> np.ndarray:
    """One channel at 44100 Hz, as ffmpeg decodes and mixes it."""
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"],
        check=True,
        capture_output=True,
    ).stdout
    signal = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
    peak = np.max(np.abs(signal)) if signal.size else 0.0
    return signal / peak * 0.9 if peak > 0 else signal


def shifted(signal: np.ndarray, semitones: int) -> np.ndarray:
    if semitones == 0:
        return signal
    factor = 2.0 ** (semitones / 12.0)
    # Read as if it had been sampled faster by the factor: every frequency rises by it.
    return librosa.resample(signal, orig_sr=RATE * factor, target_sr=RATE, res_type="soxr_vhq")


def follow(signal: np.ndarray):
    f0, voiced, _ = librosa.pyin(
        signal,
        fmin=F_MIN,
        fmax=F_MAX,
        sr=RATE,
        frame_length=FRAME,
        hop_length=HOP,
        resolution=0.05,
        center=True,
    )
    level = librosa.feature.rms(y=signal, frame_length=FRAME, hop_length=HOP, center=True)[0]
    return np.where(voiced, f0, np.nan), level


def single_notes(signal: np.ndarray, pitch: np.ndarray) -> np.ndarray:
    """Whether the spectrum at each moment is that of one note of the given pitch.

    A chord repeats, too: C, E and G together repeat at the rate of the C two octaves below, and
    that is the pitch a method that looks for repetition reports, in every key alike. Such a
    "note" has no first, second or third partial; two notes a fifth apart leave out the first.
    One reed sounds all its lower partials. So a moment counts as a note only if its first
    partial is there (no more than 25 dB below the strongest), at most one of its first four is
    missing, and nothing strong sounds between the partials. A note whose first partial is weaker
    than that is left out with the chords; the synthetic benchmark has such notes.
    """
    size = 2 * FRAME
    spectrum = np.abs(
        librosa.stft(signal, n_fft=size, win_length=FRAME, hop_length=HOP, window="hann", center=True)
    )
    bin_hz = RATE / size
    top_bin = int(7000 / bin_hz)
    hum_bin = int(60 / bin_hz)
    result = np.zeros(len(pitch), dtype=bool)
    for frame in range(min(len(pitch), spectrum.shape[1])):
        f0 = pitch[frame]
        if f0 <= 0:
            continue
        column = spectrum[:top_bin, frame].copy()
        column[:hum_bin] = 0
        loudest = column.max()
        if loudest <= 0:
            continue
        partials = []
        for number in range(1, 5):
            centre = number * f0 / bin_hz
            if number * f0 > 5000:
                break
            low = int(np.floor(centre * 0.97))
            high = int(np.ceil(centre * 1.03)) + 1
            partials.append(column[low:high].max())
        strongest = max(partials)
        missing = sum(1 for level in partials if level < strongest * 10 ** (-40 / 20))
        if missing > 1 or partials[0] < strongest * 10 ** (-25 / 20):
            continue
        if strongest < loudest * 10 ** (-12 / 20):
            continue
        # Nothing strong between the partials: no second note, no accompaniment.
        strong = np.nonzero(column > loudest * 10 ** (-15 / 20))[0]
        ratio = strong * bin_hz / f0
        off = np.abs(ratio - np.rint(ratio)) / np.maximum(ratio, 1e-9)
        between = (np.rint(ratio) < 1) | (off > 0.04)
        result[frame] = not np.any(between)
    return result


def at(times: np.ndarray, track: np.ndarray, track_times: np.ndarray) -> np.ndarray:
    """The track's value at the given times: the nearest frame's."""
    index = np.clip(np.rint(times * RATE / HOP).astype(int), 0, len(track) - 1)
    del track_times
    return track[index]


def reference(signal: np.ndarray):
    """For every version: (samples, times, f0, state)."""
    versions = {}
    for semitones in SHIFTS:
        samples = shifted(signal, semitones)
        f0, level = follow(samples)
        versions[semitones] = (samples, f0, level)

    base_f0, base_level = versions[0][1], versions[0][2]
    frames = len(base_f0)
    base_times = np.arange(frames) * HOP / RATE

    # Every version's pitch at the moments of the original, moved back to the original key.
    back = np.full((len(SHIFTS), frames), np.nan)
    for row, semitones in enumerate(SHIFTS):
        factor = 2.0 ** (semitones / 12.0)
        f0 = versions[semitones][1]
        back[row] = at(base_times / factor, f0, None) / factor

    heard = np.sum(~np.isnan(back), axis=0)
    with np.errstate(all="ignore"):
        median = np.nanmedian(back, axis=0)
        cents = 1200.0 * np.abs(np.log2(back / median))
    agreeing = np.sum(cents <= AGREE_CENTS, axis=0)
    with np.errstate(divide="ignore"):
        decibel = 20.0 * np.log10(base_level / max(np.max(base_level), 1e-12))

    state = np.full(frames, "X", dtype="<U1")
    voiced = (agreeing >= MIN_VERSIONS) & (agreeing == heard)
    voiced &= single_notes(signal, np.where(voiced, median, 0.0))
    state[voiced] = "V"
    state[(heard == 0) & (decibel < SILENCE_DB)] = "U"
    pitch = np.where(voiced, median, 0.0)

    result = {}
    for semitones in SHIFTS:
        factor = 2.0 ** (semitones / 12.0)
        samples = versions[semitones][0]
        count = 1 + len(samples) // HOP
        times = np.arange(count) * HOP / RATE
        index = np.clip(np.rint(times * factor * RATE / HOP).astype(int), 0, frames - 1)
        result[semitones] = (samples, times, pitch[index] * factor, state[index])
    return result


def write(folder: Path, name: str, semitones: int, samples, times, f0, state):
    stem = f"{name}__{semitones:+d}"
    soundfile.write(folder / f"{stem}.wav", samples, RATE, subtype="PCM_16")
    with open(folder / f"{stem}.csv", "w", newline="") as out:
        writer = csv.writer(out)
        writer.writerow(["time_s", "f0_hz", "state"])
        for moment, pitch, what in zip(times, f0, state):
            writer.writerow([f"{moment:.5f}", f"{pitch:.3f}", what])


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("recordings", type=Path)
    parser.add_argument("corpus", type=Path)
    parser.add_argument("--only", help="only recordings whose name contains this")
    arguments = parser.parse_args()

    arguments.corpus.mkdir(parents=True, exist_ok=True)
    files = sorted(p for p in arguments.recordings.rglob("*") if p.suffix.lower() in AUDIO)
    if arguments.only:
        files = [p for p in files if arguments.only in p.name]
    if not files:
        print(f"No recordings in {arguments.recordings}", file=sys.stderr)
        return 1

    for path in files:
        name = "".join(c if c.isalnum() or c in "-." else "_" for c in path.stem)
        if (arguments.corpus / f"{name}__+0.csv").exists():
            print(f"{name}: there already")
            continue
        signal = decode(path)
        if signal.size < RATE:
            print(f"{name}: shorter than a second, left out")
            continue
        versions = reference(signal)
        for semitones, (samples, times, f0, state) in versions.items():
            write(arguments.corpus, name, semitones, samples, times, f0, state)
        state = versions[0][3]
        share = {what: 100.0 * np.mean(state == what) for what in "VUX"}
        print(
            f"{name}: {signal.size / RATE:.1f} s, note {share['V']:.0f} %, "
            f"none {share['U']:.0f} %, unsure {share['X']:.0f} %"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
