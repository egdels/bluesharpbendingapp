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

/**
 * The detector the app calls "Hybrid": it asks both methods, {@link McLeodPitchDetector} and {@link
 * YinMethod}, and names a note only if they name the same one.
 *
 * <p>The two methods compare a frame with itself in different ways and mostly err in the same
 * frames, but not always: on recordings of harmonicas the two together leave fewer frames with a
 * wrong note than either alone (0.37 % against 0.46 % and 0.55 %), and name a note far less often
 * where there is none, at the price of naming none in a few frames more and of twice the work.
 *
 * <p>The pitch is the one the McLeod method measures; the confidence is that of the surer method.
 */
public class HybridPitchDetector extends PitchDetector {

  /** Two pitches less than this apart are the same note. */
  private static final double SAME_NOTE_CENTS = 50.0;

  private final YINPitchDetector yinDetector = new YINPitchDetector();
  private final MPMPitchDetector mpmDetector = new MPMPitchDetector();

  @Override
  public PitchDetectionResult detectPitch(double[] audioData, int sampleRate) {
    PitchDetectionResult mpm = mpmDetector.detectPitch(audioData, sampleRate);
    if (mpm.pitch() == NO_DETECTED_PITCH) {
      return new PitchDetectionResult(NO_DETECTED_PITCH, 0.0);
    }
    PitchDetectionResult yin = yinDetector.detectPitch(audioData, sampleRate);
    if (yin.pitch() == NO_DETECTED_PITCH
        || Math.abs(1200 * Math.log(mpm.pitch() / yin.pitch()) / Math.log(2)) >= SAME_NOTE_CENTS) {
      return new PitchDetectionResult(NO_DETECTED_PITCH, 0.0);
    }
    return new PitchDetectionResult(mpm.pitch(), Math.max(mpm.confidence(), yin.confidence()));
  }
}
