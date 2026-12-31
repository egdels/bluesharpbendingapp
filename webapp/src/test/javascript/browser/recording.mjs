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
 * Lets a recording be the microphone of the web app in a real browser and compares what the page
 * shows with the reference pitches of the recording. See README.md in this folder.
 *
 *   node recording.mjs --playwright=<folder> --wav=<file> --csv=<file>
 *        [--base=http://localhost:8080] [--browser=chromium|firefox|webkit] [--page=letsbend|tuner]
 *        [--algorithm=MPM|YIN|HYBRID] [--key=<harp key>] [--seconds=<how long>] [--brief=1]
 *        [--scenario=listen|page-way|mute-thread|right-only|restart|ended|error:<name>]
 *
 * The recording is a wav file and a csv file with the lines "time_s,f0_hz,state" (V for a note,
 * U for none), as tools/pitch-corpus/prepare.py writes them.
 *
 * Scenarios: page-way takes the audio thread away, mute-thread gives one that never reports,
 * right-only puts the sound on the right channel alone, restart stops and starts again, ended
 * lets the microphone go away, error:<name> lets the browser refuse the microphone with that
 * error (NotAllowedError, NotFoundError, NotReadableError).
 */
import {readFileSync, writeFileSync} from 'node:fs';
import {pathToFileURL} from 'node:url';
import {join} from 'node:path';

const args = Object.fromEntries(process.argv.slice(2).map(a => a.replace(/^--/, '').split('=')));
if (!args.playwright) {
    console.error('Give the folder in which Playwright is installed: --playwright=<folder> (see README.md)');
    process.exit(2);
}
const {chromium, firefox, webkit} = await import(pathToFileURL(join(args.playwright, 'node_modules/playwright/index.mjs')));
const base = args.base || 'http://localhost:8080';
const which = args.browser || 'chromium';
const pageName = args.page || 'tuner';
const algorithm = args.algorithm || 'MPM';
const scenario = args.scenario || 'listen';
const seconds = parseFloat(args.seconds || '0');
const wav = readFileSync(args.wav);
const truth = readFileSync(args.csv, 'utf8').trim().split('\n').slice(1).map(l => l.split(',')).map(p => ({t: +p[0], f: +p[1], s: p[2]}));
const total = truth[truth.length - 1].t + 0.6;

const browser = await {chromium, firefox, webkit}[which].launch(which === 'chromium'
    ? {args: ['--autoplay-policy=no-user-gesture-required']}
    : which === 'firefox' ? {firefoxUserPrefs: {'media.autoplay.default': 0, 'media.autoplay.blocking_policy': 0}} : {});
const context = await browser.newContext({locale: args.locale || 'en-US'});
const page = await context.newPage();
const logs = [];
page.on('console', m => logs.push(m.type() + ': ' + m.text()));
page.on('pageerror', e => logs.push('PAGEERROR: ' + e.message));
await page.route('**/__test/mic.wav', route => route.fulfill({body: wav, contentType: 'audio/wav'}));

await page.addInitScript(({scenario}) => {
    window.__made = [];
    window.__streams = [];
    const Context = window.AudioContext || window.webkitAudioContext;
    if (scenario === 'page-way') {
        window.AudioWorkletNode = undefined;
    }
    if (window.AudioWorkletNode) {
        const Real = window.AudioWorkletNode;
        window.AudioWorkletNode = function (...a) { window.__made.push('thread'); return new Real(...a); };
        window.AudioWorkletNode.prototype = Real.prototype;
    }
    const realScript = Context.prototype.createScriptProcessor;
    Context.prototype.createScriptProcessor = function (...a) { window.__made.push('page'); return realScript.apply(this, a); };
    if (scenario === 'mute-thread') {
        // An audio thread that loads but never reports.
        const realAdd = AudioWorklet.prototype.addModule;
        AudioWorklet.prototype.addModule = function () {
            const code = "registerProcessor('pitch-processor', class extends AudioWorkletProcessor { process() { return true; } });";
            return realAdd.call(this, URL.createObjectURL(new Blob([code], {type: 'text/javascript'})));
        };
    }
    // On the prototype: an override on the object itself can get lost in WebKit.
    MediaDevices.prototype.getUserMedia = async constraints => {
        window.__constraints = constraints;
        if (window.__micError) {
            throw new DOMException('test', window.__micError);
        }
        const ctx = window.__micContext || new Context();
        // At once, while the click still counts.
        const awake = ctx.state === 'running' ? Promise.resolve() : ctx.resume();
        if (!window.__micBuffer) {
            const data = await (await fetch('/__test/mic.wav')).arrayBuffer();
            window.__micBuffer = await new Promise((res, rej) => ctx.decodeAudioData(data, res, rej));
        }
        const buffer = window.__micBuffer;
        const source = ctx.createBufferSource();
        source.buffer = buffer;
        const out = ctx.createMediaStreamDestination();
        if (scenario === 'right-only') {
            const merger = ctx.createChannelMerger(2);
            source.connect(merger, 0, 1);
            out.channelCount = 2;
            merger.connect(out);
        } else {
            source.connect(out);
        }
        await awake;
        const t0 = ctx.currentTime + 0.05;
        source.start(t0);
        window.__clock = () => ctx.currentTime - t0;
        window.__micContext = ctx;
        window.__streams.push(out.stream);
        return out.stream;
    };
}, {scenario});

await page.goto(`${base}/${pageName}.html`, {waitUntil: 'load'});

// The harp that holds most notes of the recording.
if (pageName === 'letsbend') {
    const A0 = 440, N = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
    const wanted = truth.filter(r => r.s === 'V').map(r => { const n = Math.round(69 + 12 * Math.log2(r.f / A0)); return N[((n % 12) + 12) % 12] + (Math.floor(n / 12) - 1); });
    const keys = await page.evaluate(() => [...document.getElementById('supportedKeys').options].map(o => o.value).filter(Boolean));
    const choose = async key => {
        await page.evaluate(async key => {
            const v = id => document.getElementById(id).value;
            await fetch('/selection/send', {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({
                selectedKey: key, selectedTune: v('supportedTunes'), selectedConcertPitch: '440', selectedConfidence: '0.7',
                selectedAlgorithm: v('supportedAlgorithms'), expertMode: false})});
        }, key);
        await page.reload({waitUntil: 'load'});
        return new Set(await page.evaluate(() => [...document.querySelectorAll('.grid-cell:not(.channel) span')].map(s => s.textContent.trim()).filter(Boolean)));
    };
    let bestKey = args.key, bestCover = -1;
    if (!bestKey) {
        for (const key of keys) {
            const grid = await choose(key);
            const cover = wanted.filter(n => grid.has(n)).length / wanted.length;
            if (cover > bestCover) { bestCover = cover; bestKey = key; }
        }
    }
    await choose(bestKey);
    logs.length = 0;
    globalThis.chosen = bestKey + (bestCover >= 0 ? ' covers ' + (100 * bestCover).toFixed(0) + ' %' : '');
}

// Settings, without the change events that would reload the page.
await page.evaluate(({algorithm}) => {
    document.getElementById('supportedConcertPitches').value = '440';
    document.getElementById('supportedAlgorithms').value = algorithm;
    document.getElementById('supportedConfidences').value = '0.7';
}, {algorithm});

const shown = () => page.evaluate(pageName => {
    if (pageName === 'tuner') {
        return document.getElementById('note-name').textContent.trim();
    }
    for (const cell of document.querySelectorAll('.grid-cell:not(.expanded)')) {
        const line = cell.querySelector('.line');
        if (line && line.style.visibility === 'visible') {
            return cell.querySelector('span').textContent.trim();
        }
    }
    return '';
}, pageName);

const state = () => page.evaluate(() => ({
    notice: document.getElementById('result').textContent.trim(),
    start: document.getElementById('start').disabled,
    stop: document.getElementById('stop').disabled,
    made: window.__made,
    constraints: window.__constraints,
    tracks: window.__streams.map(s => s.getTracks().map(t => t.readyState).join()).join('|'),
}));

const report = {browser: which, page: pageName, algorithm, scenario};

if (scenario.startsWith('error:')) {
    await page.evaluate(name => { window.__micError = name; }, scenario.slice(6));
    await page.click('#start');
    await page.waitForTimeout(500);
    Object.assign(report, await state());
} else {
    if (pageName === 'letsbend') {
        report.grid = await page.evaluate(() => [...document.querySelectorAll('.grid-cell:not(.channel) span')].map(s => s.textContent.trim()).filter(Boolean));
        report.range = await page.evaluate(() => [document.getElementById('harmonicaMinFrequency').value, document.getElementById('harmonicaMaxFrequency').value].map(parseFloat));
    }
    // Sample what the page shows, on the clock of the fake microphone.
    await page.evaluate(pageName => {
        window.__seen = [];
        const read = () => {
            if (pageName === 'tuner') {
                return document.getElementById('note-name').textContent.trim() + ' ' + document.getElementById('cents-value').textContent.trim();
            }
            for (const cell of document.querySelectorAll('.grid-cell:not(.expanded)')) {
                const line = cell.querySelector('.line');
                if (line && line.style.visibility === 'visible') {
                    return cell.querySelector('span').textContent.trim() + ' ' + line.style.top;
                }
            }
            return '';
        };
        window.__sampler = setInterval(() => { if (window.__clock) { window.__seen.push([window.__clock(), read()]); } }, 10);
    }, pageName);
    await page.click('#start');
    const run = seconds || total;
    await page.waitForTimeout(run * 1000 + 800);
    report.during = await state();
    await page.evaluate(() => { window.__stopAt = window.__seen.length; });
    if (scenario === 'ended') {
        await page.evaluate(() => window.__streams[0].getTracks()[0].dispatchEvent(new Event('ended')));
        await page.waitForTimeout(300);
        report.afterEnded = await state();
    }
    if (scenario !== 'ended') {
        await page.click('#stop');
    }
    await page.waitForTimeout(400);
    report.afterStop = await state();
    report.shownAfterStop = await shown();
    if (scenario === 'restart') {
        await page.evaluate(() => { window.__seen2 = window.__seen.length; });
        await page.click('#start');
        await page.waitForTimeout(4000);
        report.restart = await state();
        report.restartSamples = await page.evaluate(() => window.__seen.slice(window.__seen2).filter(s => s[1] && !s[1].startsWith('--')).length);
        await page.click('#stop');
    }
    const seen = await page.evaluate(() => { clearInterval(window.__sampler); return window.__seen.slice(0, window.__stopAt); });
    report.samples = seen.length;

    // Compare with the reference.
    const A = 440;
    const NAMES = ['C', 'C#', 'D', 'D#', 'E', 'F', 'F#', 'G', 'G#', 'A', 'A#', 'B'];
    const midi = f => 69 + 12 * Math.log2(f / A);
    const freqOf = name => { const m = /^([A-G]#?)(-?\d+)$/.exec(name); return m ? A * Math.pow(2, (NAMES.indexOf(m[1]) + 12 * (+m[2] + 1) - 69) / 12) : NaN; };
    const nameOf = f => { const n = Math.round(midi(f)); return NAMES[((n % 12) + 12) % 12] + (Math.floor(n / 12) - 1); };
    const hop = truth[1].t - truth[0].t;
    const at = t => {
        let lo = 0, hi = truth.length - 1;
        while (lo < hi) { const mid = (lo + hi) >> 1; if (truth[mid].t < t) { lo = mid + 1; } else { hi = mid; } }
        return lo > 0 && t - truth[lo - 1].t < truth[lo].t - t ? truth[lo - 1] : truth[lo];
    };
    // What is expected at a time: a note (steady around it), silence, or nothing we can say.
    const expected = t => {
        if (t < truth[0].t - 0.3 || t > truth[truth.length - 1].t + 0.3) { return {kind: 'silence'}; }
        const centre = at(t);
        let steady = centre.s === 'V' && Math.abs(centre.t - t) < hop, silent = true;
        for (let d = -0.15; d <= 0.15; d += hop) {
            const row = at(t + d);
            const inside = Math.abs(row.t - (t + d)) < hop;
            const voiced = inside && row.s === 'V';
            const unknown = inside && row.s !== 'V' && row.s !== 'U';
            if (voiced || unknown) { silent = false; }
            if (Math.abs(d) <= 0.045 && (!voiced || Math.abs(1200 * Math.log2(row.f / centre.f)) > 60)) { steady = false; }
        }
        return steady ? {kind: 'note', f: centre.f} : silent ? {kind: 'silence'} : {kind: 'unsure'};
    };
    const grid = report.grid ? new Set(report.grid) : null;
    const range = report.range;
    const score = lag => {
        const c = {note: 0, right: 0, none: 0, wrong: 0, silence: 0, lit: 0, off: 0, offLit: 0};
        for (const [t, text] of seen) {
            const name = text.split(' ')[0];
            const lit = name && name !== '--';
            const e = expected(t - lag);
            if (e.kind === 'silence') { c.silence++; if (lit && pageName !== 'tuner') { c.lit++; } continue; }
            if (e.kind !== 'note') { continue; }
            if (grid && (!grid.has(nameOf(e.f)) || e.f < range[0] * 0.97 || e.f > range[1] * 1.03)) { c.off++; if (lit) { c.offLit++; } continue; }
            c.note++;
            if (!lit) { c.none++; } else if (Math.abs(1200 * Math.log2(e.f / freqOf(name))) <= 60) { c.right++; } else { c.wrong++; }
        }
        return c;
    };
    let best = null;
    for (let lag = 0; lag <= 0.5; lag += 0.01) {
        const c = score(lag);
        if (!best || c.right > best.c.right) { best = {lag, c}; }
    }
    const pct = (a, b) => b ? (100 * a / b).toFixed(1) + ' %' : '-';
    const c = best.c;
    report.lagMs = Math.round(best.lag * 1000);
    report.score = {samplesOnNotes: c.note, right: pct(c.right, c.note), none: pct(c.none, c.note), wrong: pct(c.wrong, c.note),
        litInSilence: pct(c.lit, c.silence), offHarp: c.off, offHarpLit: pct(c.offLit, c.off)};
    // Short gaps inside a held note: the flicker a player would see.
    let gaps = 0, changes = 0, prev = '', gapStart = null, before = '';
    for (const [t, text] of seen) {
        const name = text.split(' ')[0];
        if (name !== prev) {
            changes++;
            if (!name) { gapStart = t; before = prev; }
            else if (gapStart !== null && t - gapStart < 0.12 && name === before) { gaps++; }
            if (name) { gapStart = null; }
        }
        prev = name;
    }
    report.changes = changes;
    report.shortGaps = gaps;
    if (args.dump) { writeFileSync(args.dump, JSON.stringify(seen)); }
}
report.logs = logs.filter(l => !/^(log|info): (minFrequency|maxFrequency|Updated|Adjusting|Applied)/.test(l)).slice(-8);
if (args.brief) {
    const d = report.during || report;
    console.log([which, pageName, algorithm, scenario, globalThis.chosen || ''].join(' ') + ' | way ' + (d.made || []).join('+') + ' | lag ' + report.lagMs + ' ms | ' + JSON.stringify(report.score || {}) + ' | changes ' + report.changes + ' shortGaps ' + report.shortGaps
        + ' | afterStop: shown "' + report.shownAfterStop + '" tracks ' + (report.afterStop || {}).tracks + ' notice "' + (d.notice || '') + '"' + (report.logs.length ? ' | LOGS ' + report.logs.join(' ;; ') : ''));
} else {
    console.log(JSON.stringify(report, null, 1));
}
await browser.close();
