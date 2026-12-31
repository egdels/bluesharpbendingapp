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

/**
 * Asks both methods and names a note only if they agree, as the Hybrid of the apps: the pitch is
 * the McLeod method's, the confidence the higher of the two. The fewest wrong notes, for twice
 * the work.
 */
class HybridPitchDetector {

    static NO_DETECTED_PITCH = -1; // Indicates no pitch detected
    static DEFAULT_MIN_FREQUENCY = 80.0; // Default minimum frequency in Hz
    static DEFAULT_MAX_FREQUENCY = 4835.0; // Default maximum frequency in Hz

    static minFrequency = HybridPitchDetector.DEFAULT_MIN_FREQUENCY;
    static maxFrequency = HybridPitchDetector.DEFAULT_MAX_FREQUENCY;

    /** Sets the lowest pitch to look for, in Hz. */
    static setMinFrequency(frequency) {
        HybridPitchDetector.minFrequency = frequency;
        MPMPitchDetector.setMinFrequency(frequency);
        YINPitchDetector.setMinFrequency(frequency);
    }

    static getMinFrequency() {
        return HybridPitchDetector.minFrequency;
    }

    /** Sets the highest pitch to look for, in Hz. */
    static setMaxFrequency(frequency) {
        HybridPitchDetector.maxFrequency = frequency;
        MPMPitchDetector.setMaxFrequency(frequency);
        YINPitchDetector.setMaxFrequency(frequency);
    }

    static getMaxFrequency() {
        return HybridPitchDetector.maxFrequency;
    }

    /** The two methods agree if their pitches are closer than this. */
    static SAME_NOTE_CENTS = 50.0;

    /**
     * Finds the pitch of a frame.
     *
     * @param {Float32Array|number[]} audioData the samples
     * @param {number} sampleRate their rate in Hz
     * @return {{pitch: number, confidence: number}} the pitch in Hz or NO_DETECTED_PITCH, and the confidence
     */
    static detectPitch(audioData, sampleRate) {
        const nothing = {pitch: HybridPitchDetector.NO_DETECTED_PITCH, confidence: 0.0};
        const mpm = MPMPitchDetector.detectPitch(audioData, sampleRate);
        if (mpm.pitch === MPMPitchDetector.NO_DETECTED_PITCH) {
            return nothing;
        }
        const yin = YINPitchDetector.detectPitch(audioData, sampleRate);
        if (yin.pitch === YINPitchDetector.NO_DETECTED_PITCH
            || Math.abs(1200 * Math.log2(mpm.pitch / yin.pitch)) >= HybridPitchDetector.SAME_NOTE_CENTS) {
            return nothing;
        }
        return {pitch: mpm.pitch, confidence: Math.max(mpm.confidence, yin.confidence)};
    }
}

export default HybridPitchDetector;
