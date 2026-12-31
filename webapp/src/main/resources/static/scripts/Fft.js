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


/**
 * A Fourier transform of a power-of-two size, in place: the same as Fft in the shared Java code.
 */
let cosines = new Float64Array(0);

function table(n) {
    if (cosines.length !== n / 2 + 1) {
        cosines = new Float64Array(n / 2 + 1);
        for (let k = 0; k < cosines.length; k++) {
            cosines[k] = Math.cos(2.0 * Math.PI * k / n);
        }
    }
    return cosines;
}

/**
 * Transforms forward.
 *
 * @param {Float64Array} re the real parts, replaced by those of the result
 * @param {Float64Array} im the imaginary parts, replaced by those of the result
 */
export function forward(re, im) {
    const n = re.length;
    if (n === 0 || (n & (n - 1)) !== 0 || im.length !== n) {
        throw new Error('FFT size must be a power of two: ' + n);
    }
    // Bit reversal.
    for (let i = 1, j = 0; i < n; i++) {
        let bit = n >> 1;
        for (; (j & bit) !== 0; bit >>= 1) {
            j ^= bit;
        }
        j ^= bit;
        if (i < j) {
            let t = re[i];
            re[i] = re[j];
            re[j] = t;
            t = im[i];
            im[i] = im[j];
            im[j] = t;
        }
    }
    const cos = table(n);
    // The sine of an angle is the cosine a quarter turn before.
    const quarter = n >> 2;
    for (let size = 2; size <= n; size <<= 1) {
        const half = size >> 1;
        const stride = n / size;
        for (let start = 0; start < n; start += size) {
            for (let k = 0, at = 0; k < half; k++, at += stride) {
                const wr = cos[at];
                // (Two points have no quarter turn; their only angle is zero.)
                const wi = n < 4 ? 0.0 : at <= quarter ? -cos[quarter - at] : -cos[at - quarter];
                const a = start + k;
                const b = a + half;
                const xr = re[b] * wr - im[b] * wi;
                const xi = re[b] * wi + im[b] * wr;
                re[b] = re[a] - xr;
                im[b] = im[a] - xi;
                re[a] += xr;
                im[a] += xi;
            }
        }
    }
}

/** The power of two that holds at least this many values, doubled: as Java's highestOneBit(n - 1) << 1. */
export function sizeFor(n) {
    let size = 1;
    while (size < n) {
        size <<= 1;
    }
    return size;
}
