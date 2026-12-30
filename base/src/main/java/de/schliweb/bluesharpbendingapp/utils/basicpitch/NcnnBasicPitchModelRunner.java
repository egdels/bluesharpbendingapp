/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the "Software"),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */
package de.schliweb.bluesharpbendingapp.utils.basicpitch;

import de.schliweb.bluesharpbendingapp.utils.ncnn.NcnnNet;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Implementation of {@link BasicPitchModelRunner} backed by NCNN ({@link NcnnNet}), for the desktop
 * and for Android. It runs the Basic Pitch ICASSP-2022 model, converted to NCNN by {@code
 * tools/basic-pitch/export_ncnn.py}, and reproduces the windowing/unwrapping of the reference
 * Python implementation ({@code basic_pitch.inference.run_inference}) so that the resulting {@link
 * BasicPitchOutput} frame tensors match the prototype.
 *
 * <p>Processing steps:
 *
 * <ol>
 *   <li>resample the input to {@value AudioResampler#TARGET_SAMPLE_RATE} Hz mono ({@link
 *       AudioResampler}),
 *   <li>pad {@value #OVERLAP_LEN}/2 zeros to the front,
 *   <li>cut into overlapping windows of {@value #AUDIO_N_SAMPLES} samples (hop {@value #HOP_SIZE}),
 *   <li>run the model per window (input {@code in0}, outputs {@code out0/out1/out2} =
 *       onset/note/contour),
 *   <li>drop {@value #N_OVERLAPPING_FRAMES}/2 overlap frames at both ends of each window,
 *       concatenate and trim to the original audio length.
 * </ol>
 *
 * <p>The network is loaded once and reused for every call. Instances are safe to share between
 * threads: NCNN is called on one thread, one run after the other.
 */
public final class NcnnBasicPitchModelRunner implements BasicPitchModelRunner, AutoCloseable {

  /** Number of audio samples per model window (2 s at 22050 Hz minus one hop). */
  public static final int AUDIO_N_SAMPLES = 43844;

  /** Hop of the model's time frames in samples. */
  public static final int FFT_HOP = 256;

  /** Model time frames per second (integer, as in the reference implementation). */
  public static final int ANNOTATIONS_FPS = AudioResampler.TARGET_SAMPLE_RATE / FFT_HOP;

  /** Number of frames by which two consecutive windows overlap. */
  public static final int N_OVERLAPPING_FRAMES = 30;

  /** Overlap of two consecutive windows in samples. */
  public static final int OVERLAP_LEN = N_OVERLAPPING_FRAMES * FFT_HOP;

  /** Distance between the starts of two consecutive windows in samples. */
  public static final int HOP_SIZE = AUDIO_N_SAMPLES - OVERLAP_LEN;

  /** Time frames the model returns for one window. */
  public static final int FRAMES_PER_WINDOW = 172;

  /** Number of contour bins per frame (three per semitone). */
  public static final int NUM_CONTOUR_BINS = 264;

  /** Classpath resource of the bundled model, without the two file suffixes. */
  public static final String BUNDLED_MODEL_RESOURCE = "/basic_pitch/nmp";

  private static final String PARAM_SUFFIX = ".ncnn.param";
  private static final String BIN_SUFFIX = ".ncnn.bin";

  private static final String[] OUTPUTS = {"out0", "out1", "out2"}; // onset, note, contour

  private final NcnnNet net;
  private final AtomicBoolean closed = new AtomicBoolean();

  private NcnnBasicPitchModelRunner(NcnnNet net) {
    this.net = net;
  }

  /**
   * Loads a model from the contents of its two files.
   *
   * @param param contents of the {@code .ncnn.param} file
   * @param bin contents of the {@code .ncnn.bin} file
   * @param threads worker threads one model run may use, at least 1
   * @throws IOException if the two do not make a model
   * @throws UnsatisfiedLinkError if the native NCNN library is missing
   */
  public NcnnBasicPitchModelRunner(byte[] param, byte[] bin, int threads) throws IOException {
    this(NcnnNet.fromBytes(param, bin, threads));
  }

  /**
   * Loads a model from the classpath.
   *
   * @param resourcePath resource path without the suffixes {@code .ncnn.param} / {@code .ncnn.bin}
   * @param threads worker threads one model run may use, at least 1
   * @throws IllegalArgumentException if one of the two resources does not exist
   * @throws IOException if the two do not make a model
   * @throws UnsatisfiedLinkError if the native NCNN library is missing
   */
  public static NcnnBasicPitchModelRunner fromResource(String resourcePath, int threads)
      throws IOException {
    return new NcnnBasicPitchModelRunner(
        readResource(resourcePath + PARAM_SUFFIX),
        readResource(resourcePath + BIN_SUFFIX),
        threads);
  }

  /**
   * Loads the bundled model with {@link #defaultThreads()} worker threads.
   *
   * @throws IOException if the bundled model cannot be loaded
   * @throws UnsatisfiedLinkError if the native NCNN library is missing
   */
  public static NcnnBasicPitchModelRunner fromBundledModel() throws IOException {
    return fromResource(BUNDLED_MODEL_RESOURCE, defaultThreads());
  }

  /**
   * Loads the bundled model.
   *
   * @param threads worker threads one model run may use, at least 1
   * @throws IOException if the bundled model cannot be loaded
   * @throws UnsatisfiedLinkError if the native NCNN library is missing
   */
  public static NcnnBasicPitchModelRunner fromBundledModel(int threads) throws IOException {
    return fromResource(BUNDLED_MODEL_RESOURCE, threads);
  }

  /** Worker threads used when none are asked for: two, or one on a single-core machine. */
  public static int defaultThreads() {
    return Math.min(2, Math.max(1, Runtime.getRuntime().availableProcessors()));
  }

  /** Whether both files of the bundled model are on the classpath. */
  public static boolean isBundledModelAvailable() {
    return isModelResourceAvailable(BUNDLED_MODEL_RESOURCE);
  }

  /**
   * Whether both files of a model are on the classpath.
   *
   * @param resourcePath resource path without the suffixes
   */
  public static boolean isModelResourceAvailable(String resourcePath) {
    return NcnnBasicPitchModelRunner.class.getResource(resourcePath + PARAM_SUFFIX) != null
        && NcnnBasicPitchModelRunner.class.getResource(resourcePath + BIN_SUFFIX) != null;
  }

  private static byte[] readResource(String path) throws IOException {
    try (InputStream in = NcnnBasicPitchModelRunner.class.getResourceAsStream(path)) {
      if (in == null) {
        throw new IllegalArgumentException("Model resource not found: " + path);
      }
      return in.readAllBytes();
    }
  }

  @Override
  public BasicPitchOutput run(double[] audioData, double sampleRate) {
    if (audioData == null) {
      throw new IllegalArgumentException("audioData must not be null");
    }
    if (closed.get()) {
      throw new IllegalStateException("Basic Pitch model runner is closed");
    }
    double[] resampled = AudioResampler.resampleTo22050(audioData, sampleRate);
    int originalLength = resampled.length;

    // Pad OVERLAP_LEN/2 zeros to the front (reference get_audio_input).
    int frontPad = OVERLAP_LEN / 2;
    double[] padded = new double[frontPad + originalLength];
    System.arraycopy(resampled, 0, padded, frontPad, originalLength);

    List<float[][]> noteWindows = new ArrayList<>();
    List<float[][]> onsetWindows = new ArrayList<>();
    List<float[][]> contourWindows = new ArrayList<>();

    for (int i = 0; i < padded.length; i += HOP_SIZE) {
      float[] input = new float[AUDIO_N_SAMPLES];
      int available = Math.min(AUDIO_N_SAMPLES, padded.length - i);
      for (int s = 0; s < available; s++) {
        input[s] = (float) padded[i + s];
      }
      float[][] out =
          net.run(
              new NcnnNet.Input[] {NcnnNet.Input.planes(input, 1, 1, AUDIO_N_SAMPLES)}, OUTPUTS);
      onsetWindows.add(toFrames(out[0], BasicPitchOutput.NUM_NOTES, OUTPUTS[0]));
      noteWindows.add(toFrames(out[1], BasicPitchOutput.NUM_NOTES, OUTPUTS[1]));
      contourWindows.add(toFrames(out[2], NUM_CONTOUR_BINS, OUTPUTS[2]));
    }

    int outputFrames =
        (int)
            Math.floor(
                (double) originalLength * ANNOTATIONS_FPS / AudioResampler.TARGET_SAMPLE_RATE);

    float[][] note = unwrap(noteWindows, outputFrames);
    float[][] onset = unwrap(onsetWindows, outputFrames);
    float[][] contour = unwrap(contourWindows, outputFrames);

    return new BasicPitchOutput(
        note, onset, contour, (double) AudioResampler.TARGET_SAMPLE_RATE / FFT_HOP);
  }

  /** Splits a flattened model output (frame by frame) into one array per frame. */
  private static float[][] toFrames(float[] flat, int bins, String name) {
    if (flat.length != FRAMES_PER_WINDOW * bins) {
      throw new IllegalStateException(
          "Model output "
              + name
              + " has "
              + flat.length
              + " values, expected "
              + FRAMES_PER_WINDOW * bins);
    }
    float[][] frames = new float[FRAMES_PER_WINDOW][bins];
    for (int f = 0; f < FRAMES_PER_WINDOW; f++) {
      System.arraycopy(flat, f * bins, frames[f], 0, bins);
    }
    return frames;
  }

  /**
   * Removes the overlapping frames at both ends of every window, concatenates the windows and trims
   * the result to the number of frames of the original audio (reference unwrap_output).
   */
  private static float[][] unwrap(List<float[][]> windows, int outputFrames) {
    int nOlap = N_OVERLAPPING_FRAMES / 2;
    List<float[]> frames = new ArrayList<>();
    for (float[][] window : windows) {
      int end = window.length - nOlap;
      for (int f = nOlap; f < end; f++) {
        frames.add(window[f]);
      }
    }
    int total = Math.max(0, Math.min(outputFrames, frames.size()));
    float[][] out = new float[total][];
    for (int f = 0; f < total; f++) {
      out[f] = frames.get(f);
    }
    return out;
  }

  /** Frees the native network; calling it twice is harmless. */
  @Override
  public void close() {
    if (closed.compareAndSet(false, true)) {
      net.close();
    }
  }
}
