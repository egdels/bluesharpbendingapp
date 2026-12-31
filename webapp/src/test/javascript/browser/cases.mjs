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
 * Cases around the microphone of the web app, in a real browser with a made tone as the
 * microphone: a page that is not secure, Stop while the browser still asks, starting again, the
 * cents beside an enlarged note, and the tuner's settings and texts. Prints what the page showed
 * in each case. See README.md in this folder.
 *
 *   node cases.mjs --playwright=<folder> [--base=http://localhost:8080]
 *        [--browser=chromium|firefox|webkit] [--ip=<address of this computer in the network>]
 *
 * With --ip the page is also opened by that address, where it is not secure and must say so.
 */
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
const ip = args.ip;
const browser = await {chromium, firefox, webkit}[which].launch(which === 'chromium' ? {args: ['--autoplay-policy=no-user-gesture-required']} : {});
const out = {browser: which};
const fresh = async (url, init) => { const page = await (await browser.newContext({locale: 'de-DE'})).newPage(); page.on('pageerror', e => (out.errors = out.errors || []).push(e.message)); if (init) { await page.addInitScript(init); } await page.goto(url, {waitUntil: 'load'}); return page; };
const st = page => page.evaluate(() => ({notice: document.getElementById('result').textContent.trim(), start: document.getElementById('start').disabled, stop: document.getElementById('stop').disabled}));
// A tone as the microphone, after a delay.
const tone = () => {
    window.__tracks = [];
    MediaDevices.prototype.getUserMedia = async () => {
        const C = window.AudioContext || window.webkitAudioContext; const ctx = new C(); const awake = ctx.resume();
        await new Promise(r => setTimeout(r, window.__delay || 0)); await awake;
        const osc = ctx.createOscillator(); osc.frequency.value = window.__hz || 440; const gain = ctx.createGain(); gain.gain.value = 0.2;
        const dest = ctx.createMediaStreamDestination(); osc.connect(gain); gain.connect(dest); osc.start();
        window.__osc = osc; window.__tracks.push(...dest.stream.getTracks()); return dest.stream;
    };
};
// 1. Not a secure page.
if (ip) {
    const page = await fresh(`http://${ip}:${new URL(base).port}/letsbend.html`);
    out.insecure = {secure: await page.evaluate(() => window.isSecureContext), ...(await st(page))};
    await page.context().close();
}
// 2. Stop while the browser still asks for the microphone.
{
    const page = await fresh(`${base}/letsbend.html`, tone);
    await page.evaluate(() => { window.__delay = 1500; });
    await page.click('#start'); await page.waitForTimeout(300); await page.click('#stop'); await page.waitForTimeout(2500);
    out.stopWhileAsking = {...(await st(page)), tracks: await page.evaluate(() => window.__tracks.map(t => t.readyState).join()),
        lit: await page.evaluate(() => [...document.querySelectorAll('.line')].filter(l => l.style.visibility === 'visible').length)};
    // and start again right away
    await page.evaluate(() => { window.__delay = 0; });
    await page.click('#start'); await page.waitForTimeout(1500);
    out.thenStart = {...(await st(page)), lit: await page.evaluate(() => [...document.querySelectorAll('.grid-cell:not(.expanded)')].filter(c => c.querySelector('.line') && c.querySelector('.line').style.visibility === 'visible').map(c => c.textContent.trim()))};
    // Enlarge the lit note: the cents beside it.
    await page.evaluate(() => { window.__osc.frequency.value = 440 * Math.pow(2, 20 / 1200); });
    const cell = page.locator('.grid-cell:not(.channel)', {hasText: /^\s*A4\s*$/}).first();
    await cell.click(); await page.waitForTimeout(600);
    out.enlarged = await page.evaluate(() => { const c = document.querySelector('.grid-cell.expanded'); return c ? {text: c.textContent.trim(), cents: c.getAttribute('cents-border-text'), top: c.querySelector('.line').style.top} : null; });
    await page.evaluate(() => { window.__osc.frequency.value = 440 * Math.pow(2, -30 / 1200); }); await page.waitForTimeout(600);
    out.enlargedFlat = await page.evaluate(() => { const c = document.querySelector('.grid-cell.expanded'); return c ? {cents: c.getAttribute('cents-border-text'), top: c.querySelector('.line').style.top} : null; });
    await page.context().close();
}
// 3. The tuner: settings count at once, the texts are in the language of the site.
{
    const page = await fresh(`${base}/tuner.html`, tone);
    const read = () => page.evaluate(() => ['note-name', 'frequency', 'cents-value', 'tuning-status'].map(id => document.getElementById(id).textContent.trim()).join(' | '));
    out.tunerIdle = await read();
    await page.evaluate(() => { window.__hz = 442; });
    await page.selectOption('#supportedConcertPitches', '442');
    await page.click('#start'); await page.waitForTimeout(1500);
    out.tuner442 = await read();
    await page.selectOption('#supportedConcertPitches', '436'); await page.waitForTimeout(600);
    out.tunerAfterPitch436 = await read();
    await page.selectOption('#supportedAlgorithms', 'HYBRID'); await page.waitForTimeout(1800);
    out.tunerAfterAlgorithm = {shown: await read(), ...(await st(page)), tracks: await page.evaluate(() => window.__tracks.map(t => t.readyState).join())};
    await page.click('#stop'); await page.waitForTimeout(300);
    out.tunerStopped = await read();
    await page.context().close();
}
console.log(JSON.stringify(out, null, 1));
await browser.close();
