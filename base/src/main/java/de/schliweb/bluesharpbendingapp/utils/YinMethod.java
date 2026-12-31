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
 * Finds the pitch of a single note with the YIN method (A. de Cheveigné, H. Kawahara: "YIN, a
 * fundamental frequency estimator for speech and music", 2002), computed with a Fourier transform.
 *
 * <p>The method lays the first half of a frame over the frame at every shift and adds up the
 * squared differences. Divided by their mean up to that shift, the sum is 1 for a shift that fits
 * no better than the shorter ones and near 0 for the period of a note.
 *
 * <p>The paper takes the first dip below a fixed threshold. A harmonica reed sounds strong
 * overtones, which make dips at a half and a third of the period, and no fixed threshold tells them
 * from the dip of a quiet or breathy note: on recordings it leaves 3 % of the frames with a wrong
 * note. Here the first dip is taken that comes within a margin of the lowest one, which leaves 0.5
 * %. The dips are measured between the samples.
 *
 * <p>An object keeps its working memory between calls and is to be used by one thread.
 */
public final class YinMethod {

  /** The pitch in Hz (or {@link PitchDetector#NO_DETECTED_PITCH}) and how clear it is, 0 to 1. */
  public record Result(double pitch, double clarity) {

    public boolean isNote() {
      return pitch > 0;
    }
  }

  private static final Result NOTHING = new Result(PitchDetector.NO_DETECTED_PITCH, 0.0);

  /** A dip this little above the lowest one is as good as the lowest. */
  private double margin = 0.05;

  /** A frame whose lowest dip is higher than this holds no note. */
  private double maxDip = 0.6;

  private double[] aRe = new double[0];
  private double[] aIm = new double[0];
  private double[] bRe = new double[0];
  private double[] bIm = new double[0];
  private double[] dip = new double[0];

  public YinMethod margin(double value) {
    this.margin = value;
    return this;
  }

  public YinMethod maxDip(double value) {
    this.maxDip = value;
    return this;
  }

  /**
   * Finds the pitch of a frame.
   *
   * @param frame the samples
   * @param sampleRate their rate in Hz
   * @param minFrequency the lowest pitch to look for, in Hz
   * @param maxFrequency the highest pitch to look for, in Hz
   */
  public Result detect(double[] frame, int sampleRate, double minFrequency, double maxFrequency) {
    int n = frame.length;
    int half = n / 2;
    int maxTau = Math.min(half - 2, (int) Math.ceil(sampleRate / (minFrequency * 0.9)));
    int minTau = Math.max(2, (int) Math.floor(sampleRate / (maxFrequency * 1.1)));
    if (n < 16 || maxTau - minTau < 3) {
      return NOTHING;
    }
    // For every shift the half frame allows: the period is measured at its last return.
    int taus = half - 1;
    if (!dips(frame, half, taus)) {
      return NOTHING;
    }

    // The lowest dip, and then the first that comes near it.
    double lowest = Double.MAX_VALUE;
    for (int tau = minTau + 1; tau < maxTau; tau++) {
      double value = dip[tau];
      if (value < dip[tau - 1] && value <= dip[tau + 1]) {
        lowest = Math.min(lowest, depth(tau));
      }
    }
    if (lowest > maxDip) {
      return NOTHING;
    }
    double wanted = lowest + margin;
    int chosen = -1;
    for (int tau = minTau + 1; tau < maxTau; tau++) {
      double value = dip[tau];
      if (value < dip[tau - 1] && value <= dip[tau + 1] && depth(tau) <= wanted) {
        chosen = tau;
        break;
      }
    }
    if (chosen < 0) {
      return NOTHING;
    }

    double clarity = Math.max(0.0, Math.min(1.0, 1.0 - depth(chosen)));
    return new Result(sampleRate / overPeriods(bottom(chosen), depth(chosen), taus), clarity);
  }

  /** Where the dip at a shift really lies, between the samples. */
  private double bottom(int tau) {
    double before = dip[tau - 1];
    double at = dip[tau];
    double after = dip[tau + 1];
    double bend = before - 2 * at + after;
    if (Math.abs(bend) < 1e-12) {
      return tau;
    }
    double move = 0.5 * (before - after) / bend;
    return Math.abs(move) <= 1 ? tau + move : tau;
  }

  /**
   * The period, measured at the last of its returns within the shifts: the dip there can be placed
   * as exactly as the first, and the period is that place divided by the count.
   */
  private double overPeriods(double period, double depth, int maxTau) {
    double best = period;
    // Step by step, so that a small error of the first measure never leads to a wrong dip.
    for (int count = 2;
        count * best < maxTau - 1;
        count = count < 4 ? count + 1 : count + count / 2) {
      double expected = count * best;
      int from = Math.max(2, (int) Math.floor(expected - 0.25 * best));
      int to = Math.min(maxTau - 1, (int) Math.ceil(expected + 0.25 * best));
      int found = -1;
      for (int tau = from; tau <= to; tau++) {
        double value = dip[tau];
        if (value < dip[tau - 1] && value <= dip[tau + 1] && (found < 0 || value < dip[found])) {
          found = tau;
        }
      }
      // A note that moves within the frame returns less and less clearly: stop there.
      if (found < 0 || depth(found) > depth + 0.1) {
        break;
      }
      best = bottom(found) / count;
    }
    return best;
  }

  /** How low the dip at a shift really is, between the samples. */
  private double depth(int tau) {
    double before = dip[tau - 1];
    double at = dip[tau];
    double after = dip[tau + 1];
    double bend = before - 2 * at + after;
    if (Math.abs(bend) < 1e-12) {
      return at;
    }
    double move = 0.5 * (before - after) / bend;
    return Math.abs(move) <= 1 ? at - 0.25 * (before - after) * move : at;
  }

  /**
   * Fills {@link #dip} for the shifts up to the given one. False if the frame is silent.
   *
   * <p>The squared difference of two stretches is their two energies less twice their product; the
   * products of the first half with the frame at every shift come from one pass through the
   * spectra.
   */
  private boolean dips(double[] frame, int half, int taus) {
    int n = frame.length;
    int size = Integer.highestOneBit(n + half - 1) << 1;
    if (aRe.length != size) {
      aRe = new double[size];
      aIm = new double[size];
      bRe = new double[size];
      bIm = new double[size];
    }
    if (dip.length < taus + 1) {
      dip = new double[taus + 1];
    }

    double mean = 0;
    for (double sample : frame) {
      mean += sample;
    }
    mean /= n;
    double first = 0;
    for (int i = 0; i < size; i++) {
      double sample = i < n ? frame[i] - mean : 0.0;
      bRe[i] = sample;
      bIm[i] = 0.0;
      aRe[i] = i < half ? sample : 0.0;
      aIm[i] = 0.0;
      if (i < half) {
        first += sample * sample;
      }
    }
    if (first <= 1e-12) {
      return false;
    }

    Fft.forward(aRe, aIm);
    Fft.forward(bRe, bIm);
    // conj(A) * B, and its conjugate at once: transforming that forward gives the products.
    for (int i = 0; i < size; i++) {
      double re = aRe[i] * bRe[i] + aIm[i] * bIm[i];
      double im = aRe[i] * bIm[i] - aIm[i] * bRe[i];
      aRe[i] = re;
      aIm[i] = -im;
    }
    Fft.forward(aRe, aIm);

    dip[0] = 1.0;
    double shifted = first;
    double sum = 0;
    for (int tau = 1; tau <= taus; tau++) {
      double leaves = frame[tau - 1] - mean;
      double enters = frame[tau + half - 1] - mean;
      shifted += enters * enters - leaves * leaves;
      double difference = Math.max(0.0, first + shifted - 2.0 * aRe[tau] / size);
      sum += difference;
      dip[tau] = sum > 1e-12 ? difference * tau / sum : 1.0;
    }
    return true;
  }
}
