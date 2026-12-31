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
 * Finds the pitch of a single note with the McLeod pitch method (P. McLeod, G. Wyvill: "A smarter
 * way to find pitch", 2005), computed with a Fourier transform. This is McLeodPitchDetector of the
 * shared Java code, line by line, so that the web app hears what the apps hear; what is measured
 * there on recordings of harmonicas holds here (see docs/pitch-detection.md).
 *
 * The method asks at which shift a frame looks most like itself. A harmonica reed sounds strong
 * overtones, so the frame also looks a good deal like itself at half or a third of the period.
 * The rule that tells these apart: of all peaks, take the first that reaches a given share of the
 * highest one. The period is then measured at its last return within the frame, where it can be
 * measured best, and a frame counts as a note only if it looks like itself clearly enough.
 *
 * An object keeps its working memory between calls.
 */
class McLeodMethod {

    /** The first peak that reaches this share of the highest peak is the note. */
    peakShare = 0.95;

    /** A frame that looks less like itself than this holds no note. */
    minClarity = 0.6;

    #re = new Float64Array(0);
    #im = new Float64Array(0);
    #nsdf = new Float64Array(0);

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
        const lags = Math.floor(n / 2);
        const maxLag = Math.min(lags, Math.ceil(sampleRate / (minFrequency * 0.9)));
        const minLag = Math.max(2, Math.floor(sampleRate / (maxFrequency * 1.1)));
        if (n < 16 || maxLag - minLag < 3) {
            return nothing;
        }
        // For every shift up to half the frame: the period is measured there in the end.
        if (!this.#similarity(frame, lags)) {
            return nothing;
        }
        const nsdf = this.#nsdf;
        // The highest peak, and then the first that comes near it. A peak is as high as it is
        // between the samples: a high note has a period of twenty samples, and the sample next to
        // the top of its peak lies well below the top.
        let highest = 0;
        for (let lag = minLag + 1; lag < maxLag; lag++) {
            const value = nsdf[lag];
            if (value > nsdf[lag - 1] && value >= nsdf[lag + 1]) {
                highest = Math.max(highest, this.#height(lag));
            }
        }
        if (highest < this.minClarity) {
            return nothing;
        }
        const wanted = highest * this.peakShare;
        let peak = -1;
        for (let lag = minLag + 1; lag < maxLag; lag++) {
            const value = nsdf[lag];
            if (value > nsdf[lag - 1] && value >= nsdf[lag + 1] && this.#height(lag) >= wanted) {
                peak = lag;
                break;
            }
        }
        if (peak < 0) {
            return nothing;
        }
        const clarity = this.#height(peak);
        const period = this.#overPeriods(this.#top(peak), clarity, lags);
        return {pitch: sampleRate / period, clarity: Math.min(1.0, clarity)};
    }

    /**
     * Fills the similarity for the shifts up to the given one. False if the frame is silent.
     *
     * The products of the frame with itself at every shift are the inverse transform of its power
     * spectrum; the frame is followed by as many zeros so that it does not meet its own beginning.
     */
    #similarity(frame, lags) {
        const n = frame.length;
        const size = sizeFor(2 * n);
        if (this.#re.length !== size) {
            this.#re = new Float64Array(size);
            this.#im = new Float64Array(size);
        }
        if (this.#nsdf.length < lags + 1) {
            this.#nsdf = new Float64Array(lags + 1);
        }
        const re = this.#re;
        const im = this.#im;
        const nsdf = this.#nsdf;
        let mean = 0;
        for (let i = 0; i < n; i++) {
            mean += frame[i];
        }
        mean /= n;
        let energy = 0;
        for (let i = 0; i < n; i++) {
            const sample = frame[i] - mean;
            re[i] = sample;
            energy += sample * sample;
        }
        re.fill(0.0, n);
        im.fill(0.0);
        if (energy <= 1e-12) {
            return false;
        }
        forward(re, im);
        for (let i = 0; i < size; i++) {
            re[i] = re[i] * re[i] + im[i] * im[i];
            im[i] = 0.0;
        }
        // The power spectrum is real and even: transforming it forward gives the same as backward.
        forward(re, im);
        // Under the fraction: the energy of the two stretches that are laid over each other.
        let both = 2 * energy;
        nsdf[0] = 1.0;
        for (let lag = 1; lag <= lags; lag++) {
            const left = frame[lag - 1] - mean;
            const right = frame[n - lag] - mean;
            both -= left * left + right * right;
            nsdf[lag] = both > 1e-12 ? 2.0 * re[lag] / size / both : 0.0;
        }
        return true;
    }

    /** Where the peak at a shift really lies, between the samples. */
    #top(lag) {
        const before = this.#nsdf[lag - 1];
        const at = this.#nsdf[lag];
        const after = this.#nsdf[lag + 1];
        const bend = before - 2 * at + after;
        if (Math.abs(bend) < 1e-12) {
            return lag;
        }
        const move = 0.5 * (before - after) / bend;
        return Math.abs(move) <= 1 ? lag + move : lag;
    }

    /** How high the peak at a shift really is, between the samples. */
    #height(lag) {
        const before = this.#nsdf[lag - 1];
        const at = this.#nsdf[lag];
        const after = this.#nsdf[lag + 1];
        const bend = before - 2 * at + after;
        if (Math.abs(bend) < 1e-12) {
            return at;
        }
        const move = 0.5 * (before - after) / bend;
        return Math.abs(move) <= 1 ? at - 0.25 * (before - after) * move : at;
    }

    /**
     * The period, measured at the last of its returns within the frame: the peak there can be
     * placed as exactly as the first, and the period is that place divided by the count.
     */
    #overPeriods(period, clarity, maxLag) {
        const nsdf = this.#nsdf;
        let best = period;
        // Step by step, so that a small error of the first measure never leads to a wrong peak.
        for (let count = 2; count * best < maxLag - 1; count = count < 4 ? count + 1 : count + (count >> 1)) {
            const expected = count * best;
            const from = Math.max(1, Math.floor(expected - 0.25 * best));
            const to = Math.min(maxLag - 1, Math.ceil(expected + 0.25 * best));
            let peak = -1;
            let highest = 0;
            for (let lag = from; lag <= to; lag++) {
                const value = nsdf[lag];
                if (value > highest && value > nsdf[lag - 1] && value >= nsdf[lag + 1]) {
                    highest = value;
                    peak = lag;
                }
            }
            // A note that moves within the frame returns less and less clearly: stop there.
            if (peak < 0 || highest < 0.85 * clarity) {
                break;
            }
            best = this.#top(peak) / count;
        }
        return best;
    }
}

export default McLeodMethod;
