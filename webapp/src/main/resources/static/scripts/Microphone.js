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


import PitchListener from './PitchListener.js';

/**
 * Opens the microphone and reports the pitch of what it hears, frame by frame, until it is
 * stopped. Both pages of the web app listen through this class.
 *
 * It asks for the microphone as music needs it, listens in the audio thread where the browser
 * can do that and on the page where it cannot, and says in one word why it could not start:
 *
 *   insecure     the page was not loaded over https, so the browser offers no microphone
 *   unsupported  the browser cannot listen at all
 *   denied       the microphone was not allowed
 *   none         there is no microphone
 *   blocked      there is a microphone, but the browser does not get at it: the operating
 *                system may not let this browser use it
 *   busy         the microphone could not be read, another program may hold it
 *   failed       anything else
 *   ended        (while listening) the microphone went away, it was unplugged for example
 */
class Microphone {

    /** How long the audio thread may stay silent before the page listens itself, in ms. */
    static PATIENCE = 1500;

    /** The word for why this browser cannot listen, or null if it can. */
    static obstacle() {
        if (window.isSecureContext === false) {
            return 'insecure';
        }
        const hasMicrophone = !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
        const hasAudio = !!(window.AudioContext || window.webkitAudioContext);
        return hasMicrophone && hasAudio ? null : 'unsupported';
    }

    /** The word for an error of getUserMedia. */
    static reason(error) {
        switch (error && error.name) {
            case 'NotAllowedError':
            case 'PermissionDeniedError':
            case 'SecurityError':
                return 'denied';
            case 'NotFoundError':
            case 'DevicesNotFoundError':
            case 'OverconstrainedError':
                return 'none';
            case 'NotReadableError':
            case 'TrackStartError':
            case 'AbortError':
                return 'busy';
            default:
                return 'failed';
        }
    }

    #options;
    #onResult;
    #onEnd;
    #run = 0;
    #stream = null;
    #context = null;
    #source = null;
    #node = null;
    #watch = null;
    #wake = null;
    #onPage = false;

    /**
     * @param {Object} options
     * @param {string} options.algorithm YIN, MPM or HYBRID
     * @param {number} [options.minFrequency] the lowest pitch to look for, in Hz
     * @param {number} [options.maxFrequency] the highest pitch to look for, in Hz
     * @param {function({pitch: number, confidence: number})} onResult called for every frame;
     *     a pitch of -1 says that the frame holds no note
     * @param {function(string)} [onEnd] called with a word (see above) when the listening ends
     *     by itself
     */
    constructor(options, onResult, onEnd = () => {}) {
        this.#options = options;
        this.#onEnd = onEnd;
        // Two switches in the address of the page, for looking into a wrong pitch:
        // ?trace writes what is heard into the console, ?listen=page keeps the audio thread out.
        const switches = new URLSearchParams(window.location.search);
        this.#onPage = switches.get('listen') === 'page';
        if (switches.has('trace')) {
            let count = 0;
            const began = performance.now();
            this.#onResult = result => {
                if (count++ % 4 === 0) {
                    console.log('heard ' + ((performance.now() - began) / 1000).toFixed(2) + ' s: '
                        + (result.pitch > 0 ? result.pitch.toFixed(1) + ' Hz, sure ' + result.confidence.toFixed(2) : 'no note'));
                }
                onResult(result);
            };
        } else {
            this.#onResult = onResult;
        }
    }

    /** How the sound reaches the detector: "thread", "page" or null while not listening. */
    way = null;

    /**
     * Starts to listen. Rejects with an Error whose reason is one of the words above.
     * Does nothing more if stop() is called while the browser still asks for the microphone.
     */
    async start() {
        this.stop();
        const run = ++this.#run;
        const obstacle = Microphone.obstacle();
        if (obstacle) {
            throw Microphone.#error(obstacle);
        }
        let stream;
        try {
            stream = await Microphone.#ask();
        } catch (error) {
            if (run !== this.#run) {
                return;
            }
            let reason = Microphone.reason(error);
            if (reason === 'none' && await Microphone.#hasMicrophone()) {
                reason = 'blocked';
            }
            throw Microphone.#error(reason, error);
        }
        if (run !== this.#run) {
            stream.getTracks().forEach(track => track.stop());
            return;
        }
        this.#stream = stream;
        let context;
        try {
            // Made only now, with the microphone open. Opening the microphone can change the rate
            // of the sound hardware, and audio that was made before keeps the old rate in Safari:
            // every note is then heard too high, a C as a C sharp.
            const Context = window.AudioContext || window.webkitAudioContext;
            context = new Context({latencyHint: 'interactive'});
            this.#context = context;
            this.#source = context.createMediaStreamSource(stream);
            if (!await this.#listenInThread(run)) {
                if (run !== this.#run) {
                    return;
                }
                this.#listenOnPage(run);
            }
            if (run !== this.#run) {
                return;
            }
            if (context.state !== 'running') {
                // Not awaited: a browser that wants a tap first would let it wait for ever. The
                // next tap anywhere on the page wakes it then.
                context.resume().catch(() => {});
            }
        } catch (error) {
            if (run !== this.#run) {
                return;
            }
            this.stop();
            throw Microphone.#error('failed', error);
        }
        // For whoever looks into a wrong pitch: the rates and the way the sound takes.
        const first = stream.getAudioTracks()[0];
        const settings = first && first.getSettings ? first.getSettings() : {};
        console.info('Microphone: "' + (first ? first.label : '') + '" at ' + (settings.sampleRate || 'unknown')
            + ' Hz, ' + (settings.channelCount || 'unknown') + ' channel(s); audio at ' + context.sampleRate
            + ' Hz; listening in the ' + this.way + '; echoCancellation ' + settings.echoCancellation
            + ', noiseSuppression ' + settings.noiseSuppression + ', autoGainControl ' + settings.autoGainControl);
        for (const track of stream.getAudioTracks()) {
            track.addEventListener('ended', () => {
                if (run === this.#run) {
                    this.stop();
                    this.#onEnd('ended');
                }
            });
        }
        // A phone call or a hidden tab can put the audio to sleep: wake it when the page is back.
        this.#wake = () => {
            const context = this.#context;
            if (context && context.state !== 'running' && context.state !== 'closed'
                && document.visibilityState === 'visible') {
                context.resume().catch(() => {});
            }
        };
        document.addEventListener('visibilitychange', this.#wake);
        document.addEventListener('pointerdown', this.#wake);
        this.#context.addEventListener('statechange', this.#wake);
    }

    /** Stops listening and lets the microphone go. Nothing is reported after this. */
    stop() {
        this.#run++;
        this.way = null;
        clearTimeout(this.#watch);
        if (this.#wake) {
            document.removeEventListener('visibilitychange', this.#wake);
            document.removeEventListener('pointerdown', this.#wake);
            this.#wake = null;
        }
        this.#dropNode();
        if (this.#source) {
            this.#source.disconnect();
            this.#source = null;
        }
        if (this.#stream) {
            this.#stream.getTracks().forEach(track => track.stop());
            this.#stream = null;
        }
        if (this.#context) {
            this.#context.close().catch(() => {});
            this.#context = null;
        }
    }

    /**
     * Whether to ask for the microphone plainly, as the browser gives it.
     *
     * Safari and every browser on iPhone and iPad (all of them are Apple's WebKit) must be asked
     * so. Without its echo cancellation, Safari was seen to hand the page the microphone's sound
     * played too fast for seconds at a time, when the microphone and the loudspeaker are two
     * devices: a held C was heard as a C sharp, then it snapped back. With it, Safari ties the two
     * devices together itself. A third switch in the address of the page overrules this, for
     * looking into a wrong pitch: ?mic=plain and ?mic=music.
     */
    static #plain() {
        const wish = new URLSearchParams(window.location.search).get('mic');
        if (wish === 'plain' || wish === 'music') {
            return wish === 'plain';
        }
        return (navigator.vendor || '').indexOf('Apple') > -1;
    }

    /** Asks the browser for the microphone as music needs it, and plainly if it will not have that. */
    static async #ask() {
        if (Microphone.#plain()) {
            return await navigator.mediaDevices.getUserMedia({audio: true});
        }
        try {
            return await navigator.mediaDevices.getUserMedia({
                audio: {
                    // The browser's help for speech harms music: it takes a held note for noise.
                    echoCancellation: false,
                    noiseSuppression: false,
                    autoGainControl: false,
                    channelCount: 1
                }
            });
        } catch (error) {
            if (Microphone.reason(error) !== 'none') {
                throw error;
            }
            console.warn('No microphone for these wishes, asking without them:', error);
            return await navigator.mediaDevices.getUserMedia({audio: true});
        }
    }

    /** Whether the browser lists a microphone at all, though it would not open one. */
    static async #hasMicrophone() {
        try {
            const devices = await navigator.mediaDevices.enumerateDevices();
            return devices.some(device => device.kind === 'audioinput');
        } catch (error) {
            return false;
        }
    }

    static #error(reason, cause) {
        const error = new Error('Microphone: ' + reason + (cause ? ' (' + cause.name + ': ' + cause.message + ')' : ''));
        error.reason = reason;
        return error;
    }

    #detectorOptions() {
        return {
            sampleRate: this.#context.sampleRate,
            algorithm: this.#options.algorithm,
            minFrequency: this.#options.minFrequency,
            maxFrequency: this.#options.maxFrequency
        };
    }

    /** Listens in the audio thread. False if this browser cannot. */
    async #listenInThread(run) {
        const context = this.#context;
        if (this.#onPage || !context.audioWorklet || typeof AudioWorkletNode === 'undefined') {
            return false;
        }
        try {
            await context.audioWorklet.addModule(new URL('./PitchProcessor.js', import.meta.url));
            if (run !== this.#run) {
                return true;
            }
            const node = new AudioWorkletNode(context, 'pitch-processor', {
                numberOfInputs: 1,
                numberOfOutputs: 1,
                // One channel, mixed from all the microphone has.
                channelCount: 1,
                channelCountMode: 'explicit',
                channelInterpretation: 'speakers',
                processorOptions: this.#detectorOptions()
            });
            let heard = false;
            node.port.onmessage = event => {
                heard = true;
                if (run === this.#run) {
                    this.#onResult(event.data);
                }
            };
            node.addEventListener('processorerror', () => {
                if (run === this.#run && this.#node === node) {
                    this.#dropNode();
                    this.#listenOnPage(run);
                }
            });
            this.#connect(node);
            this.way = 'thread';
            // An audio thread that loads but never reports: the page listens itself then.
            this.#watch = setTimeout(() => {
                if (run === this.#run && !heard && this.#node === node && context.state === 'running') {
                    this.#dropNode();
                    this.#listenOnPage(run);
                }
            }, Microphone.PATIENCE);
            return true;
        } catch (error) {
            console.warn('The audio thread could not listen, the page does it:', error);
            this.#dropNode();
            return false;
        }
    }

    /** Listens on the page, the older way. */
    #listenOnPage(run) {
        const context = this.#context;
        if (typeof context.createScriptProcessor !== 'function') {
            throw new Error('no way to listen');
        }
        const listener = new PitchListener(this.#detectorOptions(), result => {
            if (run === this.#run) {
                this.#onResult(result);
            }
        });
        // Small pieces, which the listener puts together into overlapping frames.
        const node = context.createScriptProcessor(1024, 1, 1);
        node.onaudioprocess = event => listener.push(event.inputBuffer.getChannelData(0));
        this.#connect(node);
        this.way = 'page';
    }

    #connect(node) {
        this.#node = node;
        this.#source.connect(node);
        // The node gives out silence; some browsers only run what leads to the loudspeaker.
        node.connect(this.#context.destination);
    }

    #dropNode() {
        const node = this.#node;
        if (!node) {
            return;
        }
        if (node.port) {
            node.port.onmessage = null;
        }
        node.onaudioprocess = null;
        try {
            node.disconnect();
        } catch (error) {
            // Already gone.
        }
        this.#node = null;
    }
}

export default Microphone;
