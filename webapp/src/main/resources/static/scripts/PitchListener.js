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


import YINPitchDetector from './YINPitchDetector.js';
import MPMPitchDetector from './MPMPitchDetector.js';
import HybridPitchDetector from './HybridPitchDetector.js';

/**
 * Cuts the sound of the microphone into frames and asks a detector for the pitch of each, the
 * same way wherever the sound comes from (the audio thread or, in older browsers, the page).
 *
 * A frame is about 90 ms long and a new one starts every quarter of that, so the display follows
 * the playing closely. Measured on recordings of harmonicas (see docs/pitch-detection.md), frames
 * of this length name fewer wrong notes than shorter ones; the web app used to wait for 8192
 * samples before it looked at all. A frame quieter than the gate holds no note, as in the desktop
 * app.
 */
class PitchListener {

    /** The level (RMS) below which a frame is taken for silence. */
    static GATE = 0.001;

    static DETECTORS = {YIN: YINPitchDetector, MPM: MPMPitchDetector, HYBRID: HybridPitchDetector};

    /**
     * The samples of a frame at a sample rate: the largest power of two within 100 ms, which is
     * 4096 at 44.1 and 48 kHz, 8192 at 96 kHz and 1024 at the 16 kHz of some headsets.
     */
    static frameLength(sampleRate) {
        let length = 1024;
        while (length * 2 <= sampleRate * 0.1) {
            length *= 2;
        }
        return length;
    }

    #frame;
    #ordered;
    #at = 0;
    #filled = 0;
    #sinceLast = 0;
    #hop;
    #sampleRate;
    #detector;
    #onResult;

    /**
     * @param {Object} options
     * @param {number} options.sampleRate the rate of the samples in Hz
     * @param {string} options.algorithm YIN, MPM or HYBRID
     * @param {number} [options.minFrequency] the lowest pitch of the harp, in Hz
     * @param {number} [options.maxFrequency] the highest pitch of the harp, in Hz
     * @param {function({pitch: number, confidence: number})} onResult called for every frame;
     *     a pitch of -1 says that the frame holds no note
     */
    constructor(options, onResult) {
        this.#sampleRate = options.sampleRate;
        this.#detector = PitchListener.DETECTORS[options.algorithm] || MPMPitchDetector;
        if (options.minFrequency > 0 && options.maxFrequency > options.minFrequency) {
            this.#detector.setMinFrequency(options.minFrequency);
            this.#detector.setMaxFrequency(options.maxFrequency);
        }
        const length = PitchListener.frameLength(this.#sampleRate);
        this.#frame = new Float32Array(length);
        this.#ordered = new Float32Array(length);
        this.#hop = length / 4;
        this.#onResult = onResult;
    }

    /** Takes what the microphone delivered since the last call. */
    push(samples) {
        const frame = this.#frame;
        const length = frame.length;
        for (let i = 0; i < samples.length; i++) {
            frame[this.#at] = samples[i];
            this.#at = (this.#at + 1) % length;
            if (this.#filled < length) {
                this.#filled++;
            }
            if (++this.#sinceLast >= this.#hop && this.#filled === length) {
                this.#sinceLast = 0;
                this.#onResult(this.#look());
            }
        }
    }

    #look() {
        const frame = this.#frame;
        const ordered = this.#ordered;
        const length = frame.length;
        // The oldest sample first.
        ordered.set(frame.subarray(this.#at), 0);
        ordered.set(frame.subarray(0, this.#at), length - this.#at);
        let energy = 0;
        for (let i = 0; i < length; i++) {
            energy += ordered[i] * ordered[i];
        }
        if (Math.sqrt(energy / length) < PitchListener.GATE) {
            return {pitch: -1, confidence: 0.0};
        }
        return this.#detector.detectPitch(ordered, this.#sampleRate);
    }
}

export default PitchListener;
