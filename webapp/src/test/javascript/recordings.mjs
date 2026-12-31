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
 * Measures the web app's pitch detectors against recordings of harmonicas, as the recording
 * benchmark of the shared Java code does for the apps (see docs/pitch-detection.md). The
 * recordings are not part of the repository; tools/pitch-corpus/prepare.py makes the folder.
 *
 *   node webapp/src/test/javascript/recordings.mjs <corpus> [--keys=REGEX] [--frame=2048]
 *        [--hop=2205] [--confidence=0.7] [--scripts=<folder of detectors to measure>]
 *
 * Counted as in the Java benchmark: where the reference holds one steady note, whether the
 * detector names it (within 50 cents), names another, or says nothing; and where nothing is
 * played, how often it names a note all the same. A note counts only at the app's confidence.
 */
import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL, fileURLToPath} from 'node:url';

const args = process.argv.slice(2);
const corpus = args.find(each => !each.startsWith('--'));
const option = (name, standard) => {
    const given = args.find(each => each.startsWith('--' + name + '='));
    return given ? given.substring(name.length + 3) : standard;
};
if (!corpus) {
    console.error('Usage: node recordings.mjs <corpus> [--keys=REGEX] [--frame=N] [--hop=N] [--confidence=X] [--scripts=DIR]');
    process.exit(2);
}
const here = path.dirname(fileURLToPath(import.meta.url));
const scripts = path.resolve(option('scripts', path.join(here, '../../main/resources/static/scripts')));
const FRAME = parseInt(option('frame', '2048'), 10);
const HOP = parseInt(option('hop', '2205'), 10);
const CONFIDENCE = parseFloat(option('confidence', '0.7'));
const KEYS = new RegExp(option('keys', '_(\\+0|-3|\\+4)$'));
const LABEL_HOP = 256;

const detectors = {};
for (const name of ['MPM', 'YIN', 'Hybrid']) {
    const file = path.join(scripts, name + 'PitchDetector.js');
    detectors[name] = (await import(pathToFileURL(file).href)).default;
}

/** Reads a 16 bit mono wav. */
function samplesOf(file) {
    const bytes = fs.readFileSync(file);
    let at = 12;
    while (bytes.toString('ascii', at, at + 4) !== 'data') {
        at += 8 + bytes.readUInt32LE(at + 4);
    }
    const count = bytes.readUInt32LE(at + 4) / 2;
    const samples = new Float32Array(count);
    for (let i = 0; i < count; i++) {
        samples[i] = bytes.readInt16LE(at + 8 + 2 * i) / 32768;
    }
    return {samples, rate: bytes.readUInt32LE(24)};
}

function labelsOf(file) {
    const pitch = [];
    const state = [];
    for (const line of fs.readFileSync(file, 'utf8').split('\n').slice(1)) {
        const parts = line.split(',');
        if (parts.length === 3) {
            pitch.push(parseFloat(parts[1]));
            state.push(parts[2].trim());
        }
    }
    return {pitch, state};
}

const cents = (a, b) => 1200 * Math.log2(a / b);

/** What a frame holds according to the reference: a pitch, 0 for nothing, NaN for unsure. */
function truth(labels, start) {
    const first = Math.ceil(start / LABEL_HOP);
    const last = Math.min(labels.pitch.length - 1, Math.floor((start + FRAME) / LABEL_HOP));
    if (first > last) {
        return NaN;
    }
    const isNote = labels.state[first] === 'V';
    const values = [];
    for (let i = first; i <= last; i++) {
        if (labels.state[i] === 'X' || (labels.state[i] === 'V') !== isNote) {
            return NaN;
        }
        values.push(labels.pitch[i]);
    }
    if (!isNote) {
        return 0;
    }
    values.sort((a, b) => a - b);
    if (cents(values[values.length - 1], values[0]) > 60) {
        return NaN;
    }
    return values[values.length >> 1];
}

const stats = {};
for (const name of Object.keys(detectors)) {
    stats[name] = {notes: 0, right: 0, wrong: 0, silent: 0, falseNotes: 0, millis: 0, calls: 0};
}
let pieces = 0;
for (const file of fs.readdirSync(corpus).filter(each => each.endsWith('.wav')).sort()) {
    const base = file.substring(0, file.length - 4);
    if (!KEYS.test(base)) {
        continue;
    }
    pieces++;
    const {samples, rate} = samplesOf(path.join(corpus, file));
    const labels = labelsOf(path.join(corpus, base + '.csv'));
    // Wider than any harp: three octaves and more, and room below the lowest note.
    let low = Number.MAX_VALUE;
    let high = 0;
    labels.state.forEach((state, i) => {
        if (state === 'V') {
            low = Math.min(low, labels.pitch[i]);
            high = Math.max(high, labels.pitch[i]);
        }
    });
    const min = high === 0 ? 80 : low * 0.85;
    const max = high === 0 ? 4000 : Math.max(high * 1.15, min * 9);
    for (const [name, detector] of Object.entries(detectors)) {
        detector.setMinFrequency(min);
        detector.setMaxFrequency(max);
        const counts = stats[name];
        for (let start = 0; start + FRAME <= samples.length; start += HOP) {
            const expected = truth(labels, start);
            if (Number.isNaN(expected)) {
                continue;
            }
            const frame = samples.subarray(start, start + FRAME);
            const before = performance.now();
            const result = detector.detectPitch(frame, rate);
            counts.millis += performance.now() - before;
            counts.calls++;
            const isNote = result.pitch > 0 && result.confidence >= CONFIDENCE;
            if (expected === 0) {
                counts.silent++;
                counts.falseNotes += isNote ? 1 : 0;
            } else {
                counts.notes++;
                if (isNote) {
                    if (Math.abs(cents(result.pitch, expected)) <= 50) {
                        counts.right++;
                    } else {
                        counts.wrong++;
                    }
                }
            }
        }
    }
}
const percent = (part, all) => (all ? (100 * part / all).toFixed(2) : '-').padStart(7);
console.log(`${pieces} pieces, frame ${FRAME}, hop ${HOP}, confidence ${CONFIDENCE}, detectors of ${scripts}`);
console.log('detector    right % missed %  wrong %  false %  µs/call');
for (const [name, c] of Object.entries(stats)) {
    console.log(name.padEnd(9), percent(c.right, c.notes), percent(c.notes - c.right - c.wrong, c.notes),
        percent(c.wrong, c.notes), percent(c.falseNotes, c.silent), (1000 * c.millis / c.calls).toFixed(0).padStart(8));
}
