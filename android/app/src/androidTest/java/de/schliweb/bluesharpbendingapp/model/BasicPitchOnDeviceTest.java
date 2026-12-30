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
package de.schliweb.bluesharpbendingapp.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.util.Log;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.model.harmonica.Harmonica;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.BasicPitchOutput;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchEngine;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.NcnnBasicPitchModelRunner;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/**
 * Basic Pitch on the device: the native NCNN library is built for the device's processor, so only
 * here it shows that it loads, finds a chord, and computes the same with every number of threads.
 */
public class BasicPitchOnDeviceTest {

  private static final String TAG = "BasicPitchOnDevice";

  private static Harmonica harp() {
    return AbstractHarmonica.create(AbstractHarmonica.KEY.C, AbstractHarmonica.TUNE.RICHTER);
  }

  /** C major, each note with six harmonics, at 44.1 kHz. */
  private static double[] chord(int samples) {
    double[] frequencies = {261.63, 329.63, 392.00};
    double[] audio = new double[samples];
    for (int i = 0; i < samples; i++) {
      double t = i / 44100.0;
      double sum = 0;
      for (double frequency : frequencies) {
        for (int k = 1; k <= 6; k++) {
          sum += Math.sin(2 * Math.PI * frequency * k * t) / k;
        }
      }
      audio[i] = sum / 8;
    }
    return audio;
  }

  private static void logTimes(String what, double[] millis) {
    Arrays.sort(millis);
    Log.i(
        TAG,
        String.format(
            Locale.ROOT,
            "%s: median %.1f ms, min %.1f ms, max %.1f ms",
            what,
            millis[millis.length / 2],
            millis[0],
            millis[millis.length - 1]));
  }

  @Test
  public void basicPitchDetectsCMajorBlowChord() throws Exception {
    try (MultiPitchEngine engine = MultiPitchEngine.createBasicPitch(harp())) {
      assertEquals(
          "NCNN or the model could not be loaded",
          MultiPitchEngine.Engine.BASIC_PITCH,
          engine.selectedEngine());
      MultiPitchEngine.EngineResult result = engine.process(chord(44100), 44100.0, 0.0);
      List<String> labels = result.mapping().labels();
      assertTrue("expected 1B, 2B, 3B in " + labels, labels.containsAll(List.of("1B", "2B", "3B")));
      assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, result.engineUsed());
    }
  }

  @Test
  public void basicPitchSurvivesThreadsThatEnd() throws Exception {
    double[] audio = chord(44100);
    try (MultiPitchEngine engine = MultiPitchEngine.createBasicPitch(harp())) {
      assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, engine.selectedEngine());
      for (int round = 0; round < 3; round++) {
        AtomicReference<List<String>> labels = new AtomicReference<>(List.of());
        Thread thread =
            new Thread(() -> labels.set(engine.process(audio, 44100.0, 0.0).mapping().labels()));
        thread.start();
        thread.join();
        Thread.sleep(300);
        assertTrue(
            "expected 1B, 2B, 3B in " + labels.get(),
            labels.get().containsAll(List.of("1B", "2B", "3B")));
      }
    }
  }

  @Test
  public void logsTheInferenceTime() throws Exception {
    double[] audio = chord(2 * 44100);
    try (MultiPitchEngine engine = MultiPitchEngine.createBasicPitch(harp())) {
      assertEquals(MultiPitchEngine.Engine.BASIC_PITCH, engine.selectedEngine());
      for (int i = 0; i < 3; i++) {
        engine.process(audio, 44100.0, 0.0);
      }
      double[] millis = new double[15];
      for (int i = 0; i < millis.length; i++) {
        long start = System.nanoTime();
        engine.process(audio, 44100.0, 0.0);
        millis[i] = (System.nanoTime() - start) / 1e6;
      }
      logTimes("2 s window", millis);
      assertTrue(millis[millis.length / 2] > 0);
    }
  }

  @Test
  public void theThreadCountDoesNotChangeTheNumbers() throws Exception {
    // A chord with a sweep on top, so that the pictures are not the same in every row.
    double[] audio = new double[3 * 22050];
    for (int i = 0; i < audio.length; i++) {
      double t = i / 22050.0;
      audio[i] =
          0.3 * Math.sin(2 * Math.PI * 261.63 * t)
              + 0.2 * Math.sin(2 * Math.PI * 392.0 * t)
              + 0.2 * Math.sin(2 * Math.PI * (300 + 500 * t) * t);
    }
    BasicPitchOutput expected;
    try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel(1)) {
      expected = runner.run(audio, 22050.0);
    }
    for (int threads = 2; threads <= 4; threads++) {
      BasicPitchOutput actual;
      try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel(threads)) {
        actual = runner.run(audio, 22050.0);
      }
      String with = ", " + threads + " threads";
      assertEquals("note" + with, 0f, largestDifference(expected.note(), actual.note()), 0f);
      assertEquals("onset" + with, 0f, largestDifference(expected.onset(), actual.onset()), 0f);
      assertEquals(
          "contour" + with, 0f, largestDifference(expected.contour(), actual.contour()), 0f);
    }
    boolean hasNote = false;
    for (float[] row : expected.note()) {
      for (float value : row) {
        hasNote |= value > 0.5f;
      }
    }
    assertTrue(hasNote);
  }

  @Test
  public void logsTheTimeOfOneWindowByThreadCount() throws Exception {
    double[] full = chord(44100);
    double[] audio = new double[22050];
    for (int i = 0; i < audio.length; i++) {
      audio[i] = full[i * 2];
    }
    for (int threads = 1; threads <= 4; threads++) {
      try (NcnnBasicPitchModelRunner runner = NcnnBasicPitchModelRunner.fromBundledModel(threads)) {
        for (int i = 0; i < 3; i++) {
          runner.run(audio, 22050.0);
        }
        double[] millis = new double[15];
        for (int i = 0; i < millis.length; i++) {
          long start = System.nanoTime();
          runner.run(audio, 22050.0);
          millis[i] = (System.nanoTime() - start) / 1e6;
        }
        logTimes("one window, " + threads + " threads", millis);
      }
    }
  }

  private static float largestDifference(float[][] a, float[][] b) {
    assertEquals(a.length, b.length);
    float largest = 0f;
    for (int i = 0; i < a.length; i++) {
      assertEquals(a[i].length, b[i].length);
      for (int j = 0; j < a[i].length; j++) {
        largest = Math.max(largest, Math.abs(a[i][j] - b[i][j]));
      }
    }
    return largest;
  }
}
