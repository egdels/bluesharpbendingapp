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


/*
 * Tests of the web app's pitch detection. They need Node only:
 *
 *   node --test webapp/src/test/javascript        (or ./gradlew :webapp:jsTest)
 */
import {describe, test} from 'node:test';
import assert from 'node:assert/strict';
import MPMPitchDetector from '../../main/resources/static/scripts/MPMPitchDetector.js';
import YINPitchDetector from '../../main/resources/static/scripts/YINPitchDetector.js';
import HybridPitchDetector from '../../main/resources/static/scripts/HybridPitchDetector.js';
import PitchListener from '../../main/resources/static/scripts/PitchListener.js';
import {forward} from '../../main/resources/static/scripts/Fft.js';

const RATE = 44100;
const DETECTORS = {MPM: MPMPitchDetector, YIN: YINPitchDetector, HYBRID: HybridPitchDetector};

/** A tone with overtones of the given strengths (the first is the note itself). */
function tone(frequency, strengths = [1], length = 4096, rate = RATE) {
    const samples = new Float32Array(length);
    for (let i = 0; i < length; i++) {
        strengths.forEach((strength, k) => {
            samples[i] += 0.2 * strength * Math.sin(2 * Math.PI * frequency * (k + 1) * i / rate);
        });
    }
    return samples;
}

/** Noise that is the same in every run. */
function noise(length, level = 0.2) {
    const samples = new Float32Array(length);
    let seed = 12345;
    for (let i = 0; i < length; i++) {
        seed = (seed * 1103515245 + 12345) & 0x7fffffff;
        samples[i] = level * (seed / 0x3fffffff - 1);
    }
    return samples;
}

const cents = (a, b) => 1200 * Math.log2(a / b);

function wideRange() {
    for (const detector of Object.values(DETECTORS)) {
        detector.setMinFrequency(detector.DEFAULT_MIN_FREQUENCY);
        detector.setMaxFrequency(detector.DEFAULT_MAX_FREQUENCY);
    }
}

describe('Fft', () => {
    test('finds the one frequency of a sine', () => {
        const re = new Float64Array(64);
        const im = new Float64Array(64);
        for (let i = 0; i < 64; i++) {
            re[i] = Math.cos(2 * Math.PI * 5 * i / 64);
        }
        forward(re, im);
        for (let k = 0; k < 64; k++) {
            const size = Math.hypot(re[k], im[k]);
            assert.ok(Math.abs(size - (k === 5 || k === 59 ? 32 : 0)) < 1e-9, `bin ${k}: ${size}`);
        }
    });

    test('refuses a size that is no power of two', () => {
        assert.throws(() => forward(new Float64Array(12), new Float64Array(12)));
    });
});

for (const [name, detector] of Object.entries(DETECTORS)) {
    describe(name, () => {
        test('finds the notes of a harp within a cent, low to high', () => {
            wideRange();
            for (const frequency of [98.0, 196.0, 261.63, 440.0, 1046.5, 2093.0, 3136.0]) {
                const result = detector.detectPitch(tone(frequency), RATE);
                assert.ok(Math.abs(cents(result.pitch, frequency)) < 1, `${frequency}: ${result.pitch}`);
                assert.ok(result.confidence > 0.95, `${frequency}: confidence ${result.confidence}`);
            }
        });

        test('names the note, not its strong overtones', () => {
            wideRange();
            // As a reed sounds: the octave and the twelfth louder than the note itself.
            const result = detector.detectPitch(tone(293.66, [0.4, 1.0, 0.8, 0.3]), RATE);
            assert.ok(Math.abs(cents(result.pitch, 293.66)) < 5, String(result.pitch));
        });

        test('follows a bend between two notes', () => {
            wideRange();
            const bent = 440 * Math.pow(2, -70 / 1200);
            const result = detector.detectPitch(tone(bent, [1, 0.5]), RATE);
            assert.ok(Math.abs(cents(result.pitch, bent)) < 1, String(result.pitch));
        });

        test('hears no note in silence', () => {
            wideRange();
            assert.equal(detector.detectPitch(new Float32Array(4096), RATE).pitch, detector.NO_DETECTED_PITCH);
        });

        test('is not sure of noise', () => {
            wideRange();
            const result = detector.detectPitch(noise(4096), RATE);
            assert.ok(result.pitch === detector.NO_DETECTED_PITCH || result.confidence < 0.7, JSON.stringify(result));
        });

        test('looks only where the harp sounds', () => {
            detector.setMinFrequency(400);
            detector.setMaxFrequency(2000);
            assert.equal(detector.getMinFrequency(), 400);
            assert.equal(detector.getMaxFrequency(), 2000);
            const below = detector.detectPitch(tone(150), RATE);
            assert.ok(below.pitch === detector.NO_DETECTED_PITCH || below.pitch > 300, JSON.stringify(below));
            const within = detector.detectPitch(tone(880), RATE);
            assert.ok(Math.abs(cents(within.pitch, 880)) < 1, String(within.pitch));
            wideRange();
        });
    });
}

describe('HYBRID', () => {
    test('passes its range on to both methods', () => {
        HybridPitchDetector.setMinFrequency(300);
        HybridPitchDetector.setMaxFrequency(1500);
        assert.equal(MPMPitchDetector.getMinFrequency(), 300);
        assert.equal(YINPitchDetector.getMaxFrequency(), 1500);
        wideRange();
    });
});

describe('PitchListener', () => {
    /** Feeds a listener in pieces as the audio thread does and collects what it reports. */
    function listen(samples, options, piece = 128) {
        const results = [];
        const listener = new PitchListener(options, result => results.push(result));
        for (let at = 0; at + piece <= samples.length; at += piece) {
            listener.push(samples.subarray(at, at + piece));
        }
        return results;
    }

    test('a frame is at most 100 ms at any rate', () => {
        assert.equal(PitchListener.frameLength(44100), 4096);
        assert.equal(PitchListener.frameLength(48000), 4096);
        assert.equal(PitchListener.frameLength(96000), 8192);
        assert.equal(PitchListener.frameLength(22050), 2048);
        assert.equal(PitchListener.frameLength(16000), 1024);
    });

    test('reports once the first frame is full, then every quarter frame', () => {
        const results = listen(tone(523.25, [1], 48000, 48000), {sampleRate: 48000, algorithm: 'MPM'});
        // (48000 - 4096) / 1024 further frames after the first.
        assert.equal(results.length, 1 + Math.floor((48000 - 4096) / 1024));
        for (const result of results) {
            assert.ok(Math.abs(cents(result.pitch, 523.25)) < 1, String(result.pitch));
        }
    });

    test('puts the pieces together in the order of the sound', () => {
        // A tone that rises: a frame put together wrongly would not be clear.
        const samples = new Float32Array(48000);
        let phase = 0;
        for (let i = 0; i < samples.length; i++) {
            phase += 2 * Math.PI * (440 + 20 * i / samples.length) / 48000;
            samples[i] = 0.2 * Math.sin(phase);
        }
        const results = listen(samples, {sampleRate: 48000, algorithm: 'YIN'}, 1000);
        assert.ok(results.length > 30);
        for (const result of results) {
            assert.ok(result.pitch > 438 && result.pitch < 462 && result.confidence > 0.95, JSON.stringify(result));
        }
    });

    test('takes what is quieter than the gate for silence', () => {
        const quiet = tone(440, [1], 16384).map(sample => sample * 0.002);
        const results = listen(quiet, {sampleRate: RATE, algorithm: 'MPM'});
        assert.ok(results.length > 0);
        assert.ok(results.every(result => result.pitch === -1));
    });

    test('finds the note at the low rate of a headset too', () => {
        const results = listen(tone(392, [1, 0.6], 16000, 16000), {sampleRate: 16000, algorithm: 'HYBRID'});
        assert.ok(results.length > 40);
        for (const result of results) {
            assert.ok(Math.abs(cents(result.pitch, 392)) < 2, String(result.pitch));
        }
    });

    test('gives the harp range to the detector', () => {
        listen(tone(440, [1], 8192), {sampleRate: RATE, algorithm: 'HYBRID', minFrequency: 250, maxFrequency: 2200});
        assert.equal(MPMPitchDetector.getMinFrequency(), 250);
        assert.equal(YINPitchDetector.getMaxFrequency(), 2200);
        wideRange();
    });
});
