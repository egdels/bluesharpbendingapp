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
 * The detector the app calls "MPM": the McLeod pitch method, as {@link McLeodPitchDetector}
 * computes it, within the frequency range set for all detectors. The confidence of a result is the
 * clarity of the frame, a value between 0 and 1.
 */
public class MPMPitchDetector extends PitchDetector {

  /**
   * The frames below this clarity hold no note at all. What the app shows is decided by the
   * confidence threshold of its settings, which is applied to the clarity returned here.
   */
  private static final double MIN_CLARITY = 0.3;

  /** One per thread: the detector keeps its working memory between calls. */
  private static final ThreadLocal<McLeodPitchDetector> DETECTOR =
      ThreadLocal.withInitial(() -> new McLeodPitchDetector().minClarity(MIN_CLARITY));

  /** Created by {@link PitchDetector} and by the hybrid detector. */
  protected MPMPitchDetector() {
    super();
  }

  /**
   * Finds the pitch of a frame with the McLeod pitch method, see {@link McLeodPitchDetector}.
   *
   * @param audioData the samples
   * @param sampleRate their rate in Hz
   * @return the pitch in Hz and the clarity of the frame as confidence, or {@link
   *     #NO_DETECTED_PITCH} with a confidence of 0
   */
  @Override
  PitchDetectionResult detectPitch(double[] audioData, int sampleRate) {
    McLeodPitchDetector.Result result =
        DETECTOR.get().detect(audioData, sampleRate, minFrequency, maxFrequency);
    return new PitchDetectionResult(result.pitch(), result.clarity());
  }
}
