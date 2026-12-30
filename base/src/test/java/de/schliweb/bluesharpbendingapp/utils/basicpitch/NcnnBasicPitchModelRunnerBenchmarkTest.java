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

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Micro-benchmark for {@link NcnnBasicPitchModelRunner} inference latency. It is meant as a
 * measurement tool, not a hard pass/fail test: it asserts only that inference produced output, and
 * prints the measured latencies (median / min / max over several iterations) using the {@code
 * [DEBUG_LOG]} prefix so the numbers show up in the test output.
 *
 * <p>Because results depend heavily on the host CPU, treat the printed numbers as relative
 * comparisons, not as absolute targets.
 */
class NcnnBasicPitchModelRunnerBenchmarkTest {

  /** Length of the synthetic benchmark signal in seconds. */
  private static final double SIGNAL_SECONDS = 2.0;

  /** Sample rate of the synthetic benchmark signal. */
  private static final double SAMPLE_RATE = 22050;

  /** Number of warm-up inferences (JIT/graph warm-up) excluded from the measurement. */
  private static final int WARMUP_ITERATIONS = 2;

  /** Number of measured inferences per configuration. */
  private static final int MEASURED_ITERATIONS = 10;

  @Test
  void benchmarkThreadCounts() throws Exception {
    double[] audio = synthesizeChord();

    System.out.println(
        "[DEBUG_LOG] Basic Pitch inference benchmark: signal="
            + SIGNAL_SECONDS
            + "s @ "
            + (int) SAMPLE_RATE
            + " Hz, warmup="
            + WARMUP_ITERATIONS
            + ", measured="
            + MEASURED_ITERATIONS
            + " iterations");

    for (int threads : new int[] {1, 2, 4}) {
      try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel(threads)) {
        measure(runner, audio, "threads=" + threads);
      }
    }
  }

  /**
   * Measures how the inference latency scales with the analysed buffer length. The production code
   * feeds a sliding window into {@link NcnnBasicPitchModelRunner#run}, which splits the buffer into
   * several model windows; shortening the window is therefore the cheapest way to reduce latency.
   * This benchmark quantifies the expected gain of going from a 2 s to a 1 s window.
   */
  @Test
  void benchmarkSignalLengths() throws Exception {
    double[] lengthsSeconds = {2.0, 1.0, 0.5};

    System.out.println(
        "[DEBUG_LOG] Basic Pitch inference benchmark by signal length @ "
            + (int) SAMPLE_RATE
            + " Hz, default threads, warmup="
            + WARMUP_ITERATIONS
            + ", measured="
            + MEASURED_ITERATIONS
            + " iterations");

    for (double seconds : lengthsSeconds) {
      try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel()) {
        measure(runner, synthesizeChord(seconds), String.format("signal=%4.1f s", seconds));
      }
    }
  }

  private static void measure(NcnnBasicPitchModelRunner runner, double[] audio, String name) {
    for (int i = 0; i < WARMUP_ITERATIONS; i++) {
      assertTrue(runner.run(audio, SAMPLE_RATE).note().length > 0, "model must produce frames");
    }
    long[] timingsNanos = new long[MEASURED_ITERATIONS];
    for (int i = 0; i < MEASURED_ITERATIONS; i++) {
      long start = System.nanoTime();
      BasicPitchOutput out = runner.run(audio, SAMPLE_RATE);
      timingsNanos[i] = System.nanoTime() - start;
      assertTrue(out.note().length > 0, "model must produce note frames");
    }
    Arrays.sort(timingsNanos);
    System.out.printf(
        "[DEBUG_LOG] %-16s median=%7.2f ms  min=%7.2f ms  max=%7.2f ms%n",
        name,
        timingsNanos[timingsNanos.length / 2] / 1_000_000.0,
        timingsNanos[0] / 1_000_000.0,
        timingsNanos[timingsNanos.length - 1] / 1_000_000.0);
  }

  /** Synthesizes a C major chord (C4/E4/G4) used as a deterministic benchmark signal. */
  private static double[] synthesizeChord() {
    return synthesizeChord(SIGNAL_SECONDS);
  }

  /** Synthesizes a C major chord (C4/E4/G4) of the given length used as a benchmark signal. */
  private static double[] synthesizeChord(double seconds) {
    int n = (int) (SAMPLE_RATE * seconds);
    double[] audio = new double[n];
    double[] freqs = {261.63, 329.63, 392.00};
    for (int i = 0; i < n; i++) {
      double t = i / SAMPLE_RATE;
      double v = 0;
      for (double f : freqs) {
        v += Math.sin(2 * Math.PI * f * t);
      }
      audio[i] = 0.3 * v / freqs.length;
    }
    return audio;
  }
}
