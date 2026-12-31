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
 * Finds the pitch of a single note with the McLeod pitch method (P. McLeod, G. Wyvill: "A smarter
 * way to find pitch", 2005), computed with a Fourier transform.
 *
 * <p>The method asks at which shift a frame looks most like itself (the normalised square
 * difference function, a value between -1 and 1 for every shift): a note of period T looks like
 * itself at T, 2T, 3T and so on. A harmonica reed sounds strong overtones, so the frame also looks
 * a good deal like itself at T/2 or T/3. The rule that tells these apart is the heart of the
 * method: of all peaks, take the first that reaches a given share of the highest one. The
 * overtone's peak is lower than the note's and is passed over; the peaks at 2T and 3T are as high
 * as the note's but come later.
 *
 * <p>How near "near" is was measured on recordings of harmonicas: at 0.95 the fewest frames are
 * given a wrong note. Lower, and the overtone is taken where it is strong; higher, and the note an
 * octave below.
 *
 * <p>Two things are added here for the harmonica. The shift is measured where it can be measured
 * best: a high note has a period of twenty samples, of which a peak can be placed to a few
 * hundredths; the same peak returns after thirty periods, where the same uncertainty is a thirtieth
 * of it in pitch. And a frame counts as a note only if it looks like itself clearly enough: breath
 * noise does not.
 *
 * <p>An object keeps its working memory between calls and is to be used by one thread.
 */
public final class McLeodPitchDetector {

  /** The pitch in Hz (or {@link PitchDetector#NO_DETECTED_PITCH}) and how clear it is, 0 to 1. */
  public record Result(double pitch, double clarity) {

    public boolean isNote() {
      return pitch > 0;
    }
  }

  /**
   * Someone who knows more than one frame tells: a model that hears a second of the piece, or a
   * player's last notes.
   */
  public interface Hint {

    /** How much speaks for a note of this frequency sounding now, from 0 (nothing) to 1. */
    double support(double frequency);
  }

  /** A peak this far below the highest can still be the note if a hint speaks for it. */
  private static final double CANDIDATE_SHARE = 0.8;

  /** A hint weaker than this is not followed. */
  private static final double MIN_SUPPORT = 0.3;

  private static final Result NOTHING = new Result(PitchDetector.NO_DETECTED_PITCH, 0.0);

  /** The first peak that reaches this share of the highest peak is the note. */
  private double peakShare = 0.95;

  /** A frame that looks less like itself than this holds no note. */
  private double minClarity = 0.6;

  /** Whether the period is measured over as many periods as the frame allows. */
  private boolean isMeasuringOverPeriods = true;

  private double[] re = new double[0];
  private double[] im = new double[0];
  private double[] nsdf = new double[0];

  public McLeodPitchDetector peakShare(double share) {
    this.peakShare = share;
    return this;
  }

  public McLeodPitchDetector minClarity(double clarity) {
    this.minClarity = clarity;
    return this;
  }

  public McLeodPitchDetector measuringOverPeriods(boolean isOn) {
    this.isMeasuringOverPeriods = isOn;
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
    return detect(frame, sampleRate, minFrequency, maxFrequency, null);
  }

  /**
   * Finds the pitch of a frame with the help of a hint: of the periods the frame could have, the
   * one the hint supports most is taken, and measured in the frame. Without a hint, or if it
   * supports none of them, the rule of the method decides.
   */
  public Result detect(
      double[] frame, int sampleRate, double minFrequency, double maxFrequency, Hint given) {
    int n = frame.length;
    int maxLag = Math.min(n / 2, (int) Math.ceil(sampleRate / (minFrequency * 0.9)));
    int minLag = Math.max(2, (int) Math.floor(sampleRate / (maxFrequency * 1.1)));
    if (n < 16 || maxLag - minLag < 3) {
      return NOTHING;
    }
    // For every shift up to half the frame: the period is measured there in the end.
    if (!similarity(frame, n / 2)) {
      return NOTHING;
    }

    // The highest peak, and then the first that comes near it.
    // A peak is as high as it is between the samples: a high note has a period of twenty samples,
    // and the sample next to the top of its peak lies well below the top.
    double highest = 0;
    for (int lag = minLag + 1; lag < maxLag; lag++) {
      double value = nsdf[lag];
      if (value > nsdf[lag - 1] && value >= nsdf[lag + 1]) {
        highest = Math.max(highest, height(lag));
      }
    }
    if (highest < minClarity) {
      return NOTHING;
    }
    double wanted = highest * peakShare;
    int peak = -1;
    for (int lag = minLag + 1; lag < maxLag; lag++) {
      double value = nsdf[lag];
      if (value > nsdf[lag - 1] && value >= nsdf[lag + 1] && height(lag) >= wanted) {
        peak = lag;
        break;
      }
    }
    if (given != null) {
      double most = MIN_SUPPORT;
      for (int lag = minLag + 1; lag < maxLag; lag++) {
        double value = nsdf[lag];
        if (value > nsdf[lag - 1]
            && value >= nsdf[lag + 1]
            && height(lag) >= highest * CANDIDATE_SHARE) {
          double support = given.support(sampleRate / top(lag));
          if (support > most) {
            most = support;
            peak = lag;
          }
        }
      }
    }
    if (peak < 0) {
      return NOTHING;
    }

    double clarity = height(peak);
    double period = top(peak);
    if (isMeasuringOverPeriods) {
      period = overPeriods(period, clarity, n / 2);
    }
    return new Result(sampleRate / period, Math.min(1.0, clarity));
  }

  /**
   * Fills {@link #nsdf} for the shifts below the given one. False if the frame is silent.
   *
   * <p>The products of the frame with itself at every shift are the inverse transform of its power
   * spectrum; the frame is followed by as many zeros so that it does not meet its own beginning.
   */
  private boolean similarity(double[] frame, int lags) {
    int n = frame.length;
    int size = Integer.highestOneBit(2 * n - 1) << 1;
    if (re.length != size) {
      re = new double[size];
      im = new double[size];
    }
    if (nsdf.length < lags + 1) {
      nsdf = new double[lags + 1];
    }

    double mean = 0;
    for (double sample : frame) {
      mean += sample;
    }
    mean /= n;
    double energy = 0;
    for (int i = 0; i < n; i++) {
      double sample = frame[i] - mean;
      re[i] = sample;
      energy += sample * sample;
    }
    java.util.Arrays.fill(re, n, size, 0.0);
    java.util.Arrays.fill(im, 0.0);
    if (energy <= 1e-12) {
      return false;
    }

    Fft.forward(re, im);
    for (int i = 0; i < size; i++) {
      re[i] = re[i] * re[i] + im[i] * im[i];
      im[i] = 0.0;
    }
    // The power spectrum is real and even: transforming it forward gives the same as backward.
    Fft.forward(re, im);

    // Under the fraction: the energy of the two stretches that are laid over each other.
    double both = 2 * energy;
    nsdf[0] = 1.0;
    for (int lag = 1; lag <= lags; lag++) {
      double left = frame[lag - 1] - mean;
      double right = frame[n - lag] - mean;
      both -= left * left + right * right;
      nsdf[lag] = both > 1e-12 ? 2.0 * re[lag] / size / both : 0.0;
    }
    return true;
  }

  /** Where the peak at a shift really lies, between the samples. */
  private double top(int lag) {
    double before = nsdf[lag - 1];
    double at = nsdf[lag];
    double after = nsdf[lag + 1];
    double bend = before - 2 * at + after;
    if (Math.abs(bend) < 1e-12) {
      return lag;
    }
    double move = 0.5 * (before - after) / bend;
    return Math.abs(move) <= 1 ? lag + move : lag;
  }

  /** How high the peak at a shift really is, between the samples. */
  private double height(int lag) {
    double before = nsdf[lag - 1];
    double at = nsdf[lag];
    double after = nsdf[lag + 1];
    double bend = before - 2 * at + after;
    if (Math.abs(bend) < 1e-12) {
      return at;
    }
    double move = 0.5 * (before - after) / bend;
    return Math.abs(move) <= 1 ? at - 0.25 * (before - after) * move : at;
  }

  /**
   * The period, measured at the last of its returns within the frame: the peak there can be placed
   * as exactly as the first, and the period is that place divided by the count.
   */
  private double overPeriods(double period, double clarity, int maxLag) {
    double best = period;
    // Step by step, so that a small error of the first measure never leads to a wrong peak.
    for (int count = 2; count * best < maxLag - 1; count = nextCount(count)) {
      double expected = count * best;
      int from = Math.max(1, (int) Math.floor(expected - 0.25 * best));
      int to = Math.min(maxLag - 1, (int) Math.ceil(expected + 0.25 * best));
      int peak = -1;
      double highest = 0;
      for (int lag = from; lag <= to; lag++) {
        double value = nsdf[lag];
        if (value > highest && value > nsdf[lag - 1] && value >= nsdf[lag + 1]) {
          highest = value;
          peak = lag;
        }
      }
      // A note that moves within the frame returns less and less clearly: stop there.
      if (peak < 0 || highest < 0.85 * clarity) {
        break;
      }
      best = top(peak) / count;
    }
    return best;
  }

  private static int nextCount(int count) {
    return count < 4 ? count + 1 : count + count / 2;
  }
}
