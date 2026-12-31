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

/** A fast Fourier transform for the detectors: radix 2, in place, not normalised. */
final class Fft {

  private Fft() {}

  /** The cosines of the last size asked for: computing them costs more than the transform. */
  private static volatile double[] lastTable = new double[0];

  /** cos(2 pi k / n) for k from 0 to n / 2. */
  private static double[] table(int n) {
    double[] table = lastTable;
    if (table.length != n / 2 + 1) {
      table = new double[n / 2 + 1];
      for (int k = 0; k < table.length; k++) {
        table[k] = Math.cos(2.0 * Math.PI * k / n);
      }
      lastTable = table;
    }
    return table;
  }

  /**
   * Transforms a signal to its spectrum.
   *
   * @param re the real parts; replaced by those of the spectrum
   * @param im the imaginary parts; replaced by those of the spectrum
   * @throws IllegalArgumentException if the length is not a power of two or the arrays differ in
   *     length
   */
  static void forward(double[] re, double[] im) {
    int n = re.length;
    if (n == 0 || (n & (n - 1)) != 0 || im.length != n) {
      throw new IllegalArgumentException("FFT size must be a power of two: " + n);
    }
    // Bit reversal.
    for (int i = 1, j = 0; i < n; i++) {
      int bit = n >> 1;
      for (; (j & bit) != 0; bit >>= 1) {
        j ^= bit;
      }
      j ^= bit;
      if (i < j) {
        double t = re[i];
        re[i] = re[j];
        re[j] = t;
        t = im[i];
        im[i] = im[j];
        im[j] = t;
      }
    }
    double[] cos = table(n);
    // The sine of an angle is the cosine a quarter turn before.
    int quarter = n >> 2;
    for (int size = 2; size <= n; size <<= 1) {
      int half = size >> 1;
      int stride = n / size;
      for (int start = 0; start < n; start += size) {
        for (int k = 0, at = 0; k < half; k++, at += stride) {
          double wr = cos[at];
          // (Two points have no quarter turn; their only angle is zero.)
          double wi = n < 4 ? 0.0 : at <= quarter ? -cos[quarter - at] : -cos[at - quarter];
          int a = start + k;
          int b = a + half;
          double xr = re[b] * wr - im[b] * wi;
          double xi = re[b] * wi + im[b] * wr;
          re[b] = re[a] - xr;
          im[b] = im[a] - xi;
          re[a] += xr;
          im[a] += xi;
        }
      }
    }
  }
}
