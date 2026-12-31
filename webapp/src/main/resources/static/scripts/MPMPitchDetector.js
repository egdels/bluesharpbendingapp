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


import McLeodMethod from './McLeodMethod.js';

/**
 * The pitch of a single note by the McLeod pitch method, as the apps find it: see McLeodMethod.
 * The confidence is how clearly the frame repeats itself, from 0 to 1.
 */
class MPMPitchDetector {

    static NO_DETECTED_PITCH = -1; // Indicates no pitch detected
    static DEFAULT_MIN_FREQUENCY = 80.0; // Default minimum frequency in Hz
    static DEFAULT_MAX_FREQUENCY = 4835.0; // Default maximum frequency in Hz

    static minFrequency = MPMPitchDetector.DEFAULT_MIN_FREQUENCY;
    static maxFrequency = MPMPitchDetector.DEFAULT_MAX_FREQUENCY;

    /** Sets the lowest pitch to look for, in Hz. */
    static setMinFrequency(frequency) {
        MPMPitchDetector.minFrequency = frequency;
    }

    static getMinFrequency() {
        return MPMPitchDetector.minFrequency;
    }

    /** Sets the highest pitch to look for, in Hz. */
    static setMaxFrequency(frequency) {
        MPMPitchDetector.maxFrequency = frequency;
    }

    static getMaxFrequency() {
        return MPMPitchDetector.maxFrequency;
    }

    /** A frame less clear than this is no note at all; above it the app's confidence decides. */
    static MIN_CLARITY = 0.3;

    static #method = Object.assign(new McLeodMethod(), {minClarity: MPMPitchDetector.MIN_CLARITY});

    /**
     * Finds the pitch of a frame.
     *
     * @param {Float32Array|number[]} audioData the samples
     * @param {number} sampleRate their rate in Hz
     * @return {{pitch: number, confidence: number}} the pitch in Hz or NO_DETECTED_PITCH, and the confidence
     */
    static detectPitch(audioData, sampleRate) {
        const result = MPMPitchDetector.#method.detect(
            audioData, sampleRate, MPMPitchDetector.minFrequency, MPMPitchDetector.maxFrequency);
        return {pitch: result.pitch, confidence: result.clarity};
    }
}

export default MPMPitchDetector;
