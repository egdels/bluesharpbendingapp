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
package de.schliweb.bluesharpbendingapp.model.microphone;

/**
 * What is done to the sound of the desktop microphone before a detector is asked.
 *
 * <ul>
 *   <li>A high-pass filter takes away what lies below the notes: mains hum, the rumble of a fan. It
 *       lets through half of what sounds at about 140 Hz and nearly all above 300 Hz.
 *   <li>A gate: a frame quieter than a thousandth of full scale is silence, and no detector is
 *       asked.
 * </ul>
 *
 * <p>There was a third step, called noise reduction: it learnt the mean level of every sample of
 * the first ten frames and took one and a half times that away from every later sample. On
 * recordings it lost notes in every case that was measured, most when the player was already
 * playing while it learnt (see docs/pitch-detection.md), and was removed.
 */
public class AudioSignalFilter {

  /** How much of the last output the high-pass filter keeps. */
  private static final double HP_ALPHA = 0.98;

  /** A frame quieter than this (root mean square, full scale being 1) is silence. */
  static final double MIN_RMS_THRESHOLD = 0.001;

  private double previousSample = 0;
  private double previousFiltered = 0;

  /** Filters a frame in place. The filter remembers where the last frame ended. */
  public void applyHighPassFilter(double[] audioData) {
    for (int i = 0; i < audioData.length; i++) {
      double filtered = HP_ALPHA * (previousFiltered + audioData[i] - previousSample);
      previousSample = audioData[i];
      previousFiltered = filtered;
      audioData[i] = filtered;
    }
  }

  /** Whether a frame of this level is silence. */
  public boolean isBelowNoiseGate(double rms) {
    return rms < MIN_RMS_THRESHOLD;
  }

  /** Forgets the last frame: the microphone was opened anew. */
  public void reset() {
    previousSample = 0;
    previousFiltered = 0;
  }
}
