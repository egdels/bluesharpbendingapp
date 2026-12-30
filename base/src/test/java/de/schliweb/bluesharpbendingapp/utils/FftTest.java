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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Random;
import org.apache.commons.math3.complex.Complex;
import org.apache.commons.math3.transform.DftNormalization;
import org.apache.commons.math3.transform.FastFourierTransformer;
import org.apache.commons.math3.transform.TransformType;
import org.junit.jupiter.api.Test;

/** The application's own FFT against the one of Commons Math, which it replaced. */
class FftTest {

  @Test
  void agreesWithCommonsMath() {
    Random random = new Random(7);
    for (int n : new int[] {1, 2, 8, 1024, 4096, 16384}) {
      double[] re = new double[n];
      double[] im = new double[n];
      for (int i = 0; i < n; i++) {
        re[i] = random.nextGaussian();
      }
      Complex[] expected =
          new FastFourierTransformer(DftNormalization.STANDARD)
              .transform(re.clone(), TransformType.FORWARD);
      Fft.forward(re, im);
      for (int i = 0; i < n; i++) {
        assertEquals(expected[i].getReal(), re[i], 1e-9, "real part " + i + " of " + n);
        assertEquals(expected[i].getImaginary(), im[i], 1e-9, "imaginary part " + i + " of " + n);
      }
    }
  }

  @Test
  void aToneGivesOneLine() {
    int n = 1024;
    double[] re = new double[n];
    double[] im = new double[n];
    for (int i = 0; i < n; i++) {
      re[i] = Math.cos(2 * Math.PI * 16 * i / n);
    }
    Fft.forward(re, im);
    for (int i = 0; i < n; i++) {
      double magnitude = Math.hypot(re[i], im[i]);
      assertEquals(i == 16 || i == n - 16 ? n / 2.0 : 0.0, magnitude, 1e-9, "bin " + i);
    }
  }

  @Test
  void refusesOtherSizes() {
    assertThrows(
        IllegalArgumentException.class, () -> Fft.forward(new double[1000], new double[1000]));
    assertThrows(IllegalArgumentException.class, () -> Fft.forward(new double[8], new double[4]));
    assertThrows(IllegalArgumentException.class, () -> Fft.forward(new double[0], new double[0]));
  }
}
