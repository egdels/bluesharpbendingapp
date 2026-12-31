# Bluesharp Pitch Detection

[![npm version](https://img.shields.io/npm/v/bluesharp-pitch-detection.svg)](https://www.npmjs.com/package/bluesharp-pitch-detection)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](https://opensource.org/licenses/MIT)

High-accuracy pitch detection algorithms for musical applications, with a focus on harmonica and other musical instruments.

## Features

- Three pitch detectors, the ones of the Let's Bend apps:
  - **MPM**: the McLeod Pitch Method, the fastest
  - **YIN**: as sure, and names fewer notes while a note fades
  - **Hybrid**: asks both and names a note only when they agree
- Follows a bend between two notes to the cent
- Frames a stream of samples for you (`PitchListener`), also in the audio thread (`PitchProcessor`)
- Note utilities for frequency-to-note conversion
- Chord detection (experimental)
- No dependencies; runs in browsers and in Node

## How well it works

Measured on recordings of harmonicas, frames of 4096 samples at 44.1 kHz, a note counted when
the confidence is at least 0.7:

| Detector | right note | no note | wrong note | time per frame |
|---|---|---|---|---|
| MPM | 99.68 % | 0.02 % | 0.30 % | 0.25 ms |
| YIN | 99.64 % | 0.05 % | 0.31 % | 0.37 ms |
| Hybrid | 99.61 % | 0.14 % | 0.25 % | 0.61 ms |

How this was measured is written in
[docs/pitch-detection.md](https://github.com/egdels/bluesharpbendingapp/blob/master/docs/pitch-detection.md).

## Changed in this version

The detectors are new: the methods of the apps, written again in JavaScript. What you call stays
the same (`detectPitch`, `setMinFrequency`, `setMaxFrequency`), with these exceptions:

- `FFTDetector` is gone. Use `MPMPitchDetector`.
- `HybridPitchDetector` no longer has `setFrequencyRangeLow`, `setFrequencyRangeHigh`,
  `setThresholdLowFrequencyEnergy` and `setThresholdHighFrequencyEnergy`. It has nothing to tune.
- `PitchProcessor` reports about 45 times a second instead of five times, and reports frames
  without a note too (a pitch of -1).

## Installation

```bash
npm install bluesharp-pitch-detection
```

## Basic Usage

```javascript
import { MPMPitchDetector } from 'bluesharp-pitch-detection';

// Configure the detector (optional)
MPMPitchDetector.setMinFrequency(80);  // Set minimum frequency in Hz
MPMPitchDetector.setMaxFrequency(1000); // Set maximum frequency in Hz

// Detect pitch from audio data
function processMicrophoneData(audioData, sampleRate) {
  const result = MPMPitchDetector.detectPitch(audioData, sampleRate);

  if (result.pitch !== MPMPitchDetector.NO_DETECTED_PITCH) {
    console.log(`Detected pitch: ${result.pitch.toFixed(2)} Hz`);
    console.log(`Confidence: ${(result.confidence * 100).toFixed(2)}%`);
  } else {
    console.log('No pitch detected');
  }
}
```

## Module Structure

The package provides several modules that can be imported separately:

```javascript
// Import everything
import * as PitchDetection from 'bluesharp-pitch-detection';

// Import specific modules
import { MPMPitchDetector, YINPitchDetector, HybridPitchDetector, PitchListener } from 'bluesharp-pitch-detection/pitch-detectors';
import { NoteUtils, NoteLookup } from 'bluesharp-pitch-detection/utils';
import { ChordDetector, ChordDetectionResult } from 'bluesharp-pitch-detection/chord-detection';
```

## API Documentation

### Pitch Detectors

All three are called the same way. `detectPitch` takes a `Float32Array` of samples and the sample
rate and gives `{ pitch, confidence }`: the pitch in Hz, or -1 (`NO_DETECTED_PITCH`) when the
frame holds no note, and a confidence between 0 and 1. Show a note only when the confidence is
high enough; the apps use 0.7.

Give them frames of 2048 samples or more at 44.1 or 48 kHz. Frames of 4096 samples name fewer
wrong notes. A narrow frequency range, that of your instrument, makes them surer.

#### MPMPitchDetector

The McLeod Pitch Method. The fastest of the three, and the default of the apps.

```javascript
import { MPMPitchDetector } from 'bluesharp-pitch-detection/pitch-detectors';

// Configure frequency range
MPMPitchDetector.setMinFrequency(80);   // Default: 80 Hz
MPMPitchDetector.setMaxFrequency(4835); // Default: 4835 Hz

// Detect pitch
const result = MPMPitchDetector.detectPitch(audioData, sampleRate);
// result = { pitch: 440.0, confidence: 0.99 }
```

#### YINPitchDetector

The YIN method. As sure as MPM; it names fewer notes while a note fades.

```javascript
import { YINPitchDetector } from 'bluesharp-pitch-detection/pitch-detectors';

YINPitchDetector.setMinFrequency(80);
YINPitchDetector.setMaxFrequency(4835);

const result = YINPitchDetector.detectPitch(audioData, sampleRate);
```

#### HybridPitchDetector

Asks MPM and YIN and names a note only when both find the same one (within 50 cents). The fewest
wrong notes, twice the work. Its range is handed on to both, so setting it changes
`MPMPitchDetector` and `YINPitchDetector` as well.

```javascript
import { HybridPitchDetector } from 'bluesharp-pitch-detection/pitch-detectors';

HybridPitchDetector.setMinFrequency(80);
HybridPitchDetector.setMaxFrequency(4835);

const result = HybridPitchDetector.detectPitch(audioData, sampleRate);
```

#### PitchListener

Cuts a stream of samples into overlapping frames of about 90 ms and asks a detector for each, a
new frame every quarter of that. Push whatever the microphone delivers, in pieces of any size.

```javascript
import { PitchListener } from 'bluesharp-pitch-detection/pitch-detectors';

const listener = new PitchListener({
  sampleRate: audioContext.sampleRate,
  algorithm: 'MPM',          // 'MPM', 'YIN' or 'HYBRID'
  minFrequency: 250,         // optional: the range of the instrument
  maxFrequency: 2200
}, ({ pitch, confidence }) => {
  if (pitch > 0 && confidence >= 0.7) {
    console.log(`${pitch.toFixed(1)} Hz`);
  }
});

listener.push(samples); // a Float32Array, again and again
```

A frame quieter than `PitchListener.GATE` (an RMS of 0.001) is reported as no note.

#### McLeodMethod and YinMethod

The two methods as objects with their own settings, if the detectors above do not fit.
`detect(frame, sampleRate, minFrequency, maxFrequency)` gives `{ pitch, clarity }`.

```javascript
import { McLeodMethod } from 'bluesharp-pitch-detection/pitch-detectors';

const method = new McLeodMethod();
method.minClarity = 0.5; // below this, no note
const { pitch, clarity } = method.detect(audioData, sampleRate, 80, 2000);
```

### Utilities

#### NoteUtils

Utilities for working with musical notes and frequencies.

```javascript
import { NoteUtils } from 'bluesharp-pitch-detection/utils';

// Calculate cents between two frequencies
const cents = NoteUtils.getCents(440, 466.16); // ~100 cents (a semitone)

// Add cents to a frequency
const newFreq = NoteUtils.addCentsToFrequency(50, 440); // 50 cents higher than A4

// Round a value to a specific decimal precision
const roundedValue = NoteUtils.round(123.4567); // 123.456
```

#### NoteLookup

Lookup table for note frequencies and names.

```javascript
import { NoteLookup } from 'bluesharp-pitch-detection/utils';

// Get note name from frequency
const noteName = NoteLookup.getNoteName(440); // "A4"

// Get frequency from note name
const frequency = NoteLookup.getFrequency("A4"); // 440
```

### Chord Detection

#### ChordDetector

Detects chords from frequency data.

```javascript
import { ChordDetector } from 'bluesharp-pitch-detection/chord-detection';

// Detect chord from audio data
const result = ChordDetector.detectChord(audioData, sampleRate);

// Get detected pitches
if (result.hasPitches()) {
  console.log(`Detected ${result.getPitchCount()} pitches`);
  console.log(`First pitch: ${result.getPitch(0)} Hz`);
  console.log(`Confidence: ${result.confidence}`);
}
```

#### ChordDetectionResult

Represents the result of chord detection.

```javascript
import { ChordDetectionResult } from 'bluesharp-pitch-detection/chord-detection';

// Create a chord detection result with an array of pitches and a confidence value
const pitches = [261.63, 329.63, 392.00]; // C, E, G (C major chord)
const confidence = 0.95;
const result = new ChordDetectionResult(pitches, confidence);

// Alternative: use the static factory method
const result2 = ChordDetectionResult.of(pitches, confidence);

// Convert from a single pitch detection result
const pitchResult = { pitch: 440, confidence: 0.9 };
const chordResult = ChordDetectionResult.fromPitchDetectionResult(pitchResult);
```

### Audio Worklet

#### PitchProcessor

An AudioWorklet processor that runs a `PitchListener` in the audio thread and posts
`{ pitch, confidence }` for every frame, about 45 times a second.

The browser has to load the file itself, so give `addModule` the address at which your server
serves it. The file imports its neighbours by relative paths: serve the whole folder.

```javascript
const audioContext = new AudioContext();
await audioContext.audioWorklet.addModule(
  '/node_modules/bluesharp-pitch-detection/webapp/src/main/resources/static/scripts/PitchProcessor.js');

const pitchNode = new AudioWorkletNode(audioContext, 'pitch-processor', {
  processorOptions: {
    sampleRate: audioContext.sampleRate,
    algorithm: 'MPM',      // 'MPM', 'YIN' or 'HYBRID'
    minFrequency: 250,     // optional
    maxFrequency: 2200
  }
});
pitchNode.port.onmessage = (event) => {
  const { pitch, confidence } = event.data;
  if (pitch > 0 && confidence >= 0.7) {
    console.log(`Detected pitch: ${pitch} Hz`);
  }
};

// Ask for the microphone without the browser's help for speech, which harms music.
// Not in Safari: there, use { audio: true }. Without its echo cancellation Safari can hand
// over the sound played too fast, and every note is heard too high.
const stream = await navigator.mediaDevices.getUserMedia({
  audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false }
});
audioContext.createMediaStreamSource(stream).connect(pitchNode);
```

## License

MIT © Christian Kierdorf
