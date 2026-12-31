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
 * Tests of the npm package (package.json, npm/src), which hands out the web app's scripts:
 * that everything it names is there and works when asked through the package.
 */
import {describe, test} from 'node:test';
import assert from 'node:assert/strict';
import {existsSync, readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';

const root = new URL('../../../../', import.meta.url);
const pack = JSON.parse(readFileSync(new URL('package.json', root), 'utf8'));

describe('npm package', () => {
    test('every file it exports is there', () => {
        for (const [name, entry] of Object.entries(pack.exports)) {
            assert.ok(existsSync(fileURLToPath(new URL(entry.import, root))), `${name}: ${entry.import}`);
        }
    });

    test('its main entry hands out the detectors, the notes and the chords', async () => {
        const all = await import(new URL(pack.main, root));
        assert.deepEqual(Object.keys(all).sort(), [
            'ChordDetectionResult', 'ChordDetector', 'HybridPitchDetector', 'MPMPitchDetector',
            'McLeodMethod', 'NoteLookup', 'NoteUtils', 'PitchListener', 'YINPitchDetector', 'YinMethod']);
    });

    test('a detector asked through the package finds a note', async () => {
        const {MPMPitchDetector, YINPitchDetector, HybridPitchDetector, NoteLookup} =
            await import(new URL(pack.exports['.'].import, root));
        const samples = new Float32Array(4096);
        for (let i = 0; i < samples.length; i++) {
            samples[i] = 0.3 * Math.sin(2 * Math.PI * 440 * i / 44100);
        }
        NoteLookup.concertPitch = 440;
        for (const detector of [MPMPitchDetector, YINPitchDetector, HybridPitchDetector]) {
            const result = detector.detectPitch(samples, 44100);
            assert.equal(NoteLookup.getNoteName(result.pitch), 'A4');
            assert.ok(Math.abs(result.pitch - 440) < 0.1, String(result.pitch));
        }
    });

    test('the audio thread\'s file is there and names nothing that is missing', () => {
        const folder = new URL('webapp/src/main/resources/static/scripts/', root);
        const seen = new Set();
        const follow = name => {
            if (seen.has(name)) {
                return;
            }
            seen.add(name);
            const text = readFileSync(new URL(name, folder), 'utf8');
            for (const found of text.matchAll(/^import .* from '\.\/(.+)';$/gm)) {
                follow(found[1]);
            }
        };
        follow('PitchProcessor.js');
        assert.ok(seen.has('McLeodMethod.js') && seen.has('YinMethod.js') && seen.has('Fft.js'), [...seen].join(' '));
    });
});
