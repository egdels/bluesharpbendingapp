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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link NcnnBasicPitchModelRunner} with the bundled model and the native NCNN library
 * that the build provides for the machine it runs on ({@code gradle/ncnn-host.gradle}).
 */
class NcnnBasicPitchModelRunnerTest {

  /** A chord of sine tones. */
  private static double[] chord(double sampleRate, double seconds, double... freqs) {
    int n = (int) (sampleRate * seconds);
    double[] audio = new double[n];
    for (int i = 0; i < n; i++) {
      double t = i / sampleRate;
      double v = 0;
      for (double f : freqs) {
        v += Math.sin(2 * Math.PI * f * t);
      }
      audio[i] = 0.3 * v / freqs.length;
    }
    return audio;
  }

  @Test
  void windowingConstantsMatchReferenceImplementation() {
    assertEquals(43844, NcnnBasicPitchModelRunner.AUDIO_N_SAMPLES);
    assertEquals(256, NcnnBasicPitchModelRunner.FFT_HOP);
    assertEquals(86, NcnnBasicPitchModelRunner.ANNOTATIONS_FPS);
    assertEquals(30, NcnnBasicPitchModelRunner.N_OVERLAPPING_FRAMES);
    assertEquals(7680, NcnnBasicPitchModelRunner.OVERLAP_LEN);
    assertEquals(36164, NcnnBasicPitchModelRunner.HOP_SIZE);
  }

  @Test
  void rejectsMissingResource() {
    assertThrows(
        IllegalArgumentException.class,
        () -> NcnnBasicPitchModelRunner.fromResource("/does/not/exist", 1));
    assertFalse(NcnnBasicPitchModelRunner.isModelResourceAvailable("/does/not/exist"));
  }

  @Test
  void rejectsBytesThatAreNotAModel() {
    assertThrows(
        IOException.class,
        () -> new NcnnBasicPitchModelRunner("no model".getBytes(), new byte[16], 1));
  }

  @Test
  void bundledModelResourceIsAvailable() {
    assertTrue(
        NcnnBasicPitchModelRunner.isBundledModelAvailable(),
        "bundled model resource must be present: "
            + NcnnBasicPitchModelRunner.BUNDLED_MODEL_RESOURCE);
  }

  @Test
  void detectsCMajorChord() throws Exception {
    double sampleRate = 22050;
    double[] audio = chord(sampleRate, 2.0, 261.63, 329.63, 392.00);
    try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel()) {
      BasicPitchOutput out = runner.run(audio, sampleRate);
      assertEquals(172, out.note().length, "two seconds are 172 frames");
      assertEquals(88, out.note()[0].length, "note matrix must have 88 columns");
      assertEquals(88, out.onset()[0].length, "onset matrix must have 88 columns");
      assertEquals(264, out.contour()[0].length, "contour matrix must have 264 columns");

      List<NoteEvent> events =
          BasicPitchProvider.extractNoteEvents(out, BasicPitchProvider.DEFAULT_NOTE_THRESHOLD);
      boolean hasC = events.stream().anyMatch(e -> Math.round(e.midi()) % 12 == 0);
      boolean hasE = events.stream().anyMatch(e -> Math.round(e.midi()) % 12 == 4);
      boolean hasG = events.stream().anyMatch(e -> Math.round(e.midi()) % 12 == 7);
      assertTrue(hasC && hasE && hasG, "C/E/G must be detected, got: " + events);
    }
  }

  /** The strongest note of a single tone is that tone, at every sample rate the apps use. */
  @Test
  void singleToneIsFoundAtItsPitch() throws Exception {
    try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel()) {
      for (double sampleRate : new double[] {22050, 44100, 48000}) {
        BasicPitchOutput out = runner.run(chord(sampleRate, 1.0, 440.0), sampleRate);
        float[] frame = out.note()[out.note().length / 2];
        int best = 0;
        for (int i = 1; i < frame.length; i++) {
          if (frame[i] > frame[best]) {
            best = i;
          }
        }
        assertEquals(69, BasicPitchOutput.MIN_MIDI + best, "A4 at " + sampleRate + " Hz");
        assertTrue(frame[best] > 0.5, "A4 must be clearly active, was " + frame[best]);
      }
    }
  }

  @Test
  void silenceGivesNoNotes() throws Exception {
    try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel()) {
      BasicPitchOutput out = runner.run(new double[22050], 22050);
      assertTrue(
          BasicPitchProvider.extractNoteEvents(out, BasicPitchProvider.DEFAULT_NOTE_THRESHOLD)
              .isEmpty());
    }
  }

  /** The number of worker threads must not change the result beyond rounding. */
  @Test
  void resultDoesNotDependOnTheNumberOfThreads() throws Exception {
    double[] audio = chord(22050, 1.0, 261.63, 329.63, 392.00);
    try (NcnnBasicPitchModelRunner one = NcnnBasicPitchModelRunner.fromBundledModel(1);
        NcnnBasicPitchModelRunner four = NcnnBasicPitchModelRunner.fromBundledModel(4)) {
      float[][] a = one.run(audio, 22050).note();
      float[][] b = four.run(audio, 22050).note();
      for (int f = 0; f < a.length; f++) {
        for (int n = 0; n < a[f].length; n++) {
          assertEquals(a[f][n], b[f][n], 1e-4f);
        }
      }
    }
  }

  /**
   * Several runners used and closed on threads that end: NCNN must keep working afterwards (on
   * Android its OpenMP runtime does not survive the end of the last thread that used it, which is
   * why every call goes through one lasting thread).
   */
  @Test
  void survivesThreadsThatEnd() throws Exception {
    double[] audio = chord(22050, 0.5, 440.0);
    for (int i = 0; i < 3; i++) {
      Throwable[] failure = new Throwable[1];
      Thread thread =
          new Thread(
              () -> {
                try (NcnnBasicPitchModelRunner runner =
                    NcnnBasicPitchModelRunner.fromBundledModel()) {
                  runner.run(audio, 22050);
                } catch (Throwable t) {
                  failure[0] = t;
                }
              });
      thread.start();
      thread.join();
      assertEquals(null, failure[0]);
    }
  }

  @Test
  void closedRunnerRefusesToRunAndClosesTwice() throws Exception {
    NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel();
    runner.close();
    assertDoesNotThrow(runner::close);
    assertThrows(IllegalStateException.class, () -> runner.run(new double[100], 22050));
  }
}
