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
 * Listens in the audio thread: hands the sound of the microphone to a PitchListener and sends
 * what it finds for every frame to the page.
 *
 * The audio thread has its own copies of the detectors, so the page tells it the algorithm and
 * the range of the harp through the options.
 */
class PitchProcessor extends AudioWorkletProcessor {

    /**
     * @param {Object} options
     * @param {Object} options.processorOptions sampleRate, algorithm, minFrequency, maxFrequency
     */
    constructor(options) {
        super();
        this.listener = new PitchListener(
            options.processorOptions, result => this.port.postMessage(result));
    }

    process(inputs) {
        const channel = inputs[0][0];
        if (channel) {
            this.listener.push(channel);
        }
        return true;
    }
}

registerProcessor('pitch-processor', PitchProcessor);

export default PitchProcessor;
