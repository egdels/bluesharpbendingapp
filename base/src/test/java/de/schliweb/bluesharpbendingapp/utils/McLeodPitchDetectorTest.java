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
package de.schliweb.bluesharpbendingapp.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class McLeodPitchDetectorTest {

  private static final int RATE = 44100;
  private static final int FRAME = 2048;

  private final McLeodPitchDetector detector = new McLeodPitchDetector();

  /** A tone of partials with the given amplitudes, the first being the fundamental. */
  private static double[] tone(double frequency, double... partials) {
    double[] frame = new double[FRAME];
    for (int i = 0; i < FRAME; i++) {
      for (int p = 0; p < partials.length; p++) {
        frame[i] += partials[p] * Math.sin(2 * Math.PI * frequency * (p + 1) * i / RATE + p);
      }
    }
    return frame;
  }

  private static double cents(double pitch, double frequency) {
    return 1200 * Math.log(pitch / frequency) / Math.log(2);
  }

  @ParameterizedTest
  @ValueSource(doubles = {130.81, 261.63, 440.0, 987.77, 1567.98, 3135.96})
  void findsASineToAFractionOfACent(double frequency) {
    McLeodPitchDetector.Result result = detector.detect(tone(frequency, 1), RATE, 100, 3600);

    assertTrue(result.isNote());
    assertEquals(0, cents(result.pitch(), frequency), 0.5);
    assertTrue(result.clarity() > 0.95);
  }

  @ParameterizedTest
  @ValueSource(doubles = {196.0, 293.66, 523.25, 880.0, 1174.66})
  void namesTheNoteAndNotItsStrongOvertones(double frequency) {
    // A reed's fundamental is often the weakest of its first partials.
    double[] frame = tone(frequency, 0.15, 0.6, 1.0, 0.5, 0.2);

    McLeodPitchDetector.Result result =
        detector.detect(frame, RATE, frequency * 0.5, frequency * 8);

    assertEquals(0, cents(result.pitch(), frequency), 2);
  }

  @ParameterizedTest
  @ValueSource(doubles = {261.63, 440.0, 1046.5, 2093.0})
  void doesNotNameTheOctaveBelowAPlainNote(double frequency) {
    double[] frame = tone(frequency, 1.0, 0.5, 0.3);

    McLeodPitchDetector.Result result =
        detector.detect(frame, RATE, frequency * 0.3, frequency * 4);

    assertEquals(0, cents(result.pitch(), frequency), 2);
  }

  @Test
  void hearsNoNoteInSilenceOrNoise() {
    assertFalse(detector.detect(new double[FRAME], RATE, 100, 3600).isNote());

    Random random = new Random(7);
    double[] noise = new double[FRAME];
    for (int i = 0; i < FRAME; i++) {
      noise[i] = random.nextGaussian() * 0.1;
    }
    assertFalse(detector.detect(noise, RATE, 100, 3600).isNote());
  }

  @Test
  void hearsNoNoteInAFrameTooShortForTheRange() {
    assertFalse(detector.detect(new double[8], RATE, 100, 3600).isNote());
  }

  @Test
  void aNoteInNoiseIsLessClearThanAloneButStillFound() {
    double[] frame = tone(440, 1.0, 0.5);
    double clear = detector.detect(frame, RATE, 100, 3600).clarity();
    Random random = new Random(3);
    for (int i = 0; i < FRAME; i++) {
      frame[i] += random.nextGaussian() * 0.2;
    }

    McLeodPitchDetector.Result result = detector.detect(frame, RATE, 100, 3600);

    assertEquals(0, cents(result.pitch(), 440), 5);
    assertTrue(result.clarity() < clear);
  }

  @Test
  void aHintChoosesAmongThePeriodsTheFrameCouldHave() {
    // Without help this frame is the low note; a hint that speaks for the upper tone is followed,
    // because the frame looks enough like itself at that period too.
    double[] frame = tone(220, 0.3, 1.0);
    assertEquals(0, cents(detector.detect(frame, RATE, 100, 3600).pitch(), 220), 2);

    McLeodPitchDetector.Result hinted =
        detector.detect(frame, RATE, 100, 3600, f -> Math.abs(cents(f, 440)) < 50 ? 1.0 : 0.0);

    assertEquals(0, cents(hinted.pitch(), 440), 5);
  }

  @Test
  void aHintForAPeriodTheFrameDoesNotHaveIsNotFollowed() {
    double[] frame = tone(440, 1.0, 0.4);

    McLeodPitchDetector.Result hinted =
        detector.detect(frame, RATE, 100, 3600, f -> Math.abs(cents(f, 587)) < 50 ? 1.0 : 0.0);

    assertEquals(0, cents(hinted.pitch(), 440), 2);
  }

  @Test
  void theDefaultConfidenceOfTheSettingsIsTheOneOfTheMicrophone() {
    String[] confidences =
        de.schliweb.bluesharpbendingapp.model.microphone.AbstractMicrophone
            .getSupportedConfidences();
    int index = new de.schliweb.bluesharpbendingapp.model.MainModel().getStoredConfidenceIndex();

    assertEquals("0.7", confidences[index]);
  }

  @Test
  void theAppsMpmDetectorUsesTheMethod() {
    PitchDetector.setMinFrequency(100);
    PitchDetector.setMaxFrequency(3600);
    try {
      PitchDetector.PitchDetectionResult result =
          PitchDetector.detectPitchMPM(tone(293.66, 0.15, 0.6, 1.0, 0.5), RATE);

      assertEquals(0, cents(result.pitch(), 293.66), 2);
      assertTrue(result.confidence() > 0.9);
    } finally {
      PitchDetector.setMinFrequency(PitchDetector.getDefaultMinFrequency());
      PitchDetector.setMaxFrequency(PitchDetector.getDefaultMaxFrequency());
    }
  }
}
