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


import {forward, sizeFor} from './Fft.js';

/**
 * Finds the pitch of a single note with the YIN method (A. de Cheveigne, H. Kawahara: "YIN, a
 * fundamental frequency estimator for speech and music", 2002), computed with a Fourier transform.
 * This is YinMethod of the shared Java code, line by line (see docs/pitch-detection.md).
 *
 * The method asks at which shift the first half of a frame differs least from what follows it.
 * Of all dips, the first that comes near the lowest is the note; the period is then measured at
 * its last return within the frame.
 *
 * An object keeps its working memory between calls.
 */
class YinMethod {

    /** The first dip within this much of the lowest is the note. */
    margin = 0.05;

    /** A frame whose lowest dip is higher than this holds no note. */
    maxDip = 0.6;

    #aRe = new Float64Array(0);
    #aIm = new Float64Array(0);
    #bRe = new Float64Array(0);
    #bIm = new Float64Array(0);
    #dip = new Float64Array(0);

    /**
     * Finds the pitch of a frame.
     *
     * @param {Float32Array|Float64Array|number[]} frame the samples
     * @param {number} sampleRate their rate in Hz
     * @param {number} minFrequency the lowest pitch to look for, in Hz
     * @param {number} maxFrequency the highest pitch to look for, in Hz
     * @return {{pitch: number, clarity: number}} the pitch in Hz, or -1, and how clear it is, 0 to 1
     */
    detect(frame, sampleRate, minFrequency, maxFrequency) {
        const nothing = {pitch: -1, clarity: 0.0};
        const n = frame.length;
        const half = Math.floor(n / 2);
        const maxTau = Math.min(half - 2, Math.ceil(sampleRate / (minFrequency * 0.9)));
        const minTau = Math.max(2, Math.floor(sampleRate / (maxFrequency * 1.1)));
        if (n < 16 || maxTau - minTau < 3) {
            return nothing;
        }
        // For every shift the half frame allows: the period is measured at its last return.
        const taus = half - 1;
        if (!this.#dips(frame, half, taus)) {
            return nothing;
        }
        const dip = this.#dip;
        // The lowest dip, and then the first that comes near it.
        let lowest = Number.MAX_VALUE;
        for (let tau = minTau + 1; tau < maxTau; tau++) {
            const value = dip[tau];
            if (value < dip[tau - 1] && value <= dip[tau + 1]) {
                lowest = Math.min(lowest, this.#depth(tau));
            }
        }
        if (lowest > this.maxDip) {
            return nothing;
        }
        const wanted = lowest + this.margin;
        let chosen = -1;
        for (let tau = minTau + 1; tau < maxTau; tau++) {
            const value = dip[tau];
            if (value < dip[tau - 1] && value <= dip[tau + 1] && this.#depth(tau) <= wanted) {
                chosen = tau;
                break;
            }
        }
        if (chosen < 0) {
            return nothing;
        }
        const depth = this.#depth(chosen);
        const clarity = Math.max(0.0, Math.min(1.0, 1.0 - depth));
        return {pitch: sampleRate / this.#overPeriods(this.#bottom(chosen), depth, taus), clarity: clarity};
    }

    /** Where the dip at a shift really lies, between the samples. */
    #bottom(tau) {
        const before = this.#dip[tau - 1];
        const at = this.#dip[tau];
        const after = this.#dip[tau + 1];
        const bend = before - 2 * at + after;
        if (Math.abs(bend) < 1e-12) {
            return tau;
        }
        const move = 0.5 * (before - after) / bend;
        return Math.abs(move) <= 1 ? tau + move : tau;
    }

    /** How deep the dip at a shift really is, between the samples. */
    #depth(tau) {
        const before = this.#dip[tau - 1];
        const at = this.#dip[tau];
        const after = this.#dip[tau + 1];
        const bend = before - 2 * at + after;
        if (Math.abs(bend) < 1e-12) {
            return at;
        }
        const move = 0.5 * (before - after) / bend;
        return Math.abs(move) <= 1 ? at - 0.25 * (before - after) * move : at;
    }

    /** The period, measured at the last of its returns within the frame. */
    #overPeriods(period, depth, maxTau) {
        const dip = this.#dip;
        let best = period;
        // Step by step, so that a small error of the first measure never leads to a wrong dip.
        for (let count = 2; count * best < maxTau - 1; count = count < 4 ? count + 1 : count + (count >> 1)) {
            const expected = count * best;
            const from = Math.max(2, Math.floor(expected - 0.25 * best));
            const to = Math.min(maxTau - 1, Math.ceil(expected + 0.25 * best));
            let found = -1;
            for (let tau = from; tau <= to; tau++) {
                const value = dip[tau];
                if (value < dip[tau - 1] && value <= dip[tau + 1] && (found < 0 || value < dip[found])) {
                    found = tau;
                }
            }
            // A note that moves within the frame returns less and less clearly: stop there.
            if (found < 0 || this.#depth(found) > depth + 0.1) {
                break;
            }
            best = this.#bottom(found) / count;
        }
        return best;
    }

    /**
     * Fills the dips for the shifts up to the given one. False if the frame is silent.
     *
     * The products of the first half with the frame at every shift come from three transforms.
     */
    #dips(frame, half, taus) {
        const n = frame.length;
        const size = sizeFor(n + half);
        if (this.#aRe.length !== size) {
            this.#aRe = new Float64Array(size);
            this.#aIm = new Float64Array(size);
            this.#bRe = new Float64Array(size);
            this.#bIm = new Float64Array(size);
        }
        if (this.#dip.length < taus + 1) {
            this.#dip = new Float64Array(taus + 1);
        }
        const aRe = this.#aRe;
        const aIm = this.#aIm;
        const bRe = this.#bRe;
        const bIm = this.#bIm;
        const dip = this.#dip;
        let mean = 0;
        for (let i = 0; i < n; i++) {
            mean += frame[i];
        }
        mean /= n;
        let first = 0;
        for (let i = 0; i < size; i++) {
            const sample = i < n ? frame[i] - mean : 0.0;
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
        forward(aRe, aIm);
        forward(bRe, bIm);
        // conj(A) * B, and its conjugate at once: transforming that forward gives the products.
        for (let i = 0; i < size; i++) {
            const re = aRe[i] * bRe[i] + aIm[i] * bIm[i];
            const im = aRe[i] * bIm[i] - aIm[i] * bRe[i];
            aRe[i] = re;
            aIm[i] = -im;
        }
        forward(aRe, aIm);
        dip[0] = 1.0;
        let shifted = first;
        let sum = 0;
        for (let tau = 1; tau <= taus; tau++) {
            const leaves = frame[tau - 1] - mean;
            const enters = frame[tau + half - 1] - mean;
            shifted += enters * enters - leaves * leaves;
            const difference = Math.max(0.0, first + shifted - 2.0 * aRe[tau] / size);
            sum += difference;
            dip[tau] = sum > 1e-12 ? difference * tau / sum : 1.0;
        }
        return true;
    }
}

export default YinMethod;
