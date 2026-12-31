# Pitch detection of single notes

The app names the note a player sounds and how many cents it lies off. Three detectors can be
chosen in the settings: YIN, MPM (the default) and Hybrid. This page says how they work, how they
are measured on recordings, and what was measured.

## MPM

`McLeodPitchDetector` (module `base`, package `utils`) is the McLeod pitch method. For every shift
it asks how much a frame looks like itself (a value from -1 to 1). A note of period T looks like
itself at T, 2T, 3T; a harmonica reed sounds strong overtones, so the frame also looks a good deal
like itself at T/2 and T/3. The rule that tells them apart:

> Of all peaks, take the first that reaches 95 % of the highest one.

Details that matter:

- The values for all shifts come from two Fourier transforms (the products of a frame with itself
  are the transform of its power spectrum), not from a loop over every shift. One thread, about
  85 µs for a frame of 2048 samples.
- The height of a peak is taken between the samples. A high note has a period of twenty samples;
  the sample next to the top of its peak lies well below the top, and comparing sample values
  makes the rule err.
- The period is measured at the last return of the peak within the frame and divided by the
  count: the same uncertainty of the place is then a smaller one of the pitch.
- The clarity of a frame, the height of the chosen peak, is returned as confidence. The
  confidence threshold of the settings is applied to it by the microphone classes.

`MPMPitchDetector` is the entry the app uses; it adds the frequency range set for the harmonica.

## YIN

`YinMethod` lays the first half of a frame over the frame at every shift and adds up the squared
differences; divided by their mean up to that shift, the sum is near 0 at the period of a note.
The paper takes the first dip below a fixed threshold. No fixed threshold tells the dips of a
reed's overtones from the dip of a quiet or breathy note: the best one leaves 3 % of the frames
with a wrong note. The rule used here is the one of MPM, turned over:

> Of all dips, take the first that comes within 0.05 of the lowest one.

Like MPM it is computed with Fourier transforms on one thread, takes its dips between the samples
and measures the period at its last return. It is a little slower (125 µs a frame) and names a
note less often where there is none.

## Hybrid

`HybridPitchDetector` asks both and names a note only if they name the same one; the pitch is the
one MPM measures. The two mostly err in the same frames, but not always, so together they leave
the fewest wrong notes, for twice the work (200 µs a frame).

An earlier hybrid chose between YIN, MPM and a Fourier transform by the energy in two bands; the
pages about its thresholds are kept as a record.

## Measuring on recordings

Synthetic tones (`./gradlew :base:pitchBenchmark`) do not show how a detector deals with real
reeds: on them all detectors are right. Recordings do.

The recordings are not part of the repository. `tools/pitch-corpus/prepare.py` makes a corpus
from a folder of recordings:

```
python tools/pitch-corpus/prepare.py RECORDINGS_FOLDER CORPUS_FOLDER
```

It needs Python with numpy, scipy, librosa and soundfile, and ffmpeg. For every recording it

1. writes seven versions in seven keys, by playing the recording faster or slower (this moves
   every frequency by exactly the same factor and adds nothing to the sound);
2. follows the pitch of every version with an offline method (pYIN, which sees the whole piece);
3. keeps as reference only what the versions agree on (within 30 cents, in at least five of
   them) and what is a single note by its spectrum; chords and unsure places are marked and
   not counted.

The reference is computed, not written by hand. It is strict about what it counts, so the frames
it does count are clear single notes.

The benchmark cuts each version into the frames the desktop app cuts, asks every detector and
compares with the reference:

```
./gradlew :base:recordingBenchmark -Precordings=CORPUS_FOLDER
```

`-Pquick` takes three keys and no added noise, `-Pdetectors=REGEX` only the detectors whose name
matches, `-Pmistakes=FILE` writes every wrong frame to a file. The report is
`base/build/reports/recording-benchmark/report.md`. "Right" means within 50 cents of the
reference, "missed" that no note was named, "wrong" that another note was named.

## What was measured

78 recordings of harmonicas in seven keys each, 546 files. Share of the frames with a clear single
note, with the confidence threshold of the settings applied as the app does:

| Detector, threshold | Right | Missed | Wrong | Heard a note where there is none | With noise 20 dB below: right | wrong |
|---|---:|---:|---:|---:|---:|---:|
| YIN before, 0.95 | 57.6 % | 40.0 % | 2.5 % | 0.1 % | 50.5 % | 1.8 % |
| YIN before, 0.7 | 59.2 % | 27.6 % | 13.2 % | 0.7 % | 57.7 % | 10.9 % |
| MPM before, 0.95 | 56.5 % | 43.3 % | 0.2 % | 2.7 % | | |
| MPM before, 0.7 | 61.5 % | 22.9 % | 15.7 % | 6.8 % | | |
| YIN, 0.95 | 93.7 % | 6.0 % | 0.3 % | 0.1 % | 69.2 % | 0.2 % |
| YIN, 0.7 | 99.4 % | 0.1 % | 0.6 % | 1.1 % | 92.8 % | 0.8 % |
| MPM, 0.95 | 93.8 % | 6.0 % | 0.2 % | 2.0 % | 69.3 % | 0.1 % |
| MPM, 0.7 | 99.4 % | 0.1 % | 0.5 % | 5.4 % | 93.1 % | 0.6 % |
| Hybrid, 0.95 | 94.2 % | 5.6 % | 0.3 % | 0.5 % | 70.6 % | 0.1 % |
| Hybrid, 0.7 | 99.3 % | 0.3 % | 0.4 % | 1.6 % | 93.1 % | 0.5 % |

("MPM before" was measured on three of the seven keys. The earlier hybrid was close to the MPM of
its time.) "Heard a note where there is none" counts the frames the reference holds to be without
a note; most of them are notes dying away. Where a detector is right, the median distance to the
reference is 1.4 cents for all of them. Playing the recordings 30 dB quieter changes nothing.

Why the detectors were wrong before: MPM took the first peak above 0.5, and YIN accepts a dip
below 0.4 to 0.5. A reed's octave or twelfth passes both. With a high threshold the app then
showed nothing for four frames in ten; with a low one, the overtone.

The share of the highest peak a peak must reach, on the recordings as recorded:

| Share | Wrong | of these a note below |
|---|---:|---:|
| 0.90 | 2.30 % | 0.00 % |
| 0.93 | 1.01 % | 0.00 % |
| 0.95 | 0.46 % | 0.03 % |
| 0.96 | 0.32 % | 0.08 % |
| 0.97 | 0.34 % | 0.20 % |
| 0.98 | 0.62 % | 0.49 % |

0.96 is a little better on the recordings, 0.95 on the synthetic tones with a weak fundamental
and with added noise; 0.95 is used.

The confidence threshold, for MPM:

| Threshold | Right | Missed | Wrong | Noise 20 dB below: right | Noise 10 dB below: right |
|---|---:|---:|---:|---:|---:|
| 0.95 | 93.8 % | 6.0 % | 0.2 % | 69.3 % | 6.5 % |
| 0.90 | 97.0 % | 2.5 % | 0.5 % | 82.2 % | 29.4 % |
| 0.85 | 98.4 % | 1.2 % | 0.5 % | 87.1 % | 50.6 % |
| 0.80 | 99.1 % | 0.4 % | 0.5 % | 90.0 % | 60.1 % |
| 0.75 | 99.4 % | 0.2 % | 0.5 % | 91.8 % | 66.2 % |
| 0.70 | 99.4 % | 0.1 % | 0.5 % | 93.1 % | 70.8 % |

From 0.9 down the wrong notes stay the same and only fewer notes are missed, the more so with
noise in the room. The default of the settings is therefore 0.7. Breath noise alone is not named
a note at any threshold (synthetic benchmark).

What is left wrong are mostly the first 150 ms of a note, where the overtones sound before the
fundamental.

## What the apps do before they ask a detector

The tables above give the detectors the plain frames. The benchmark also holds the two chains as
the microphone classes run them ("Desktop ..." and "Android ..." detectors), and `-Prange=lowest`
or `-Prange=highest` gives the detectors the frequency range the app sets for a harp whose lowest
or highest note is that of the piece. With MPM at a threshold of 0.7, on three keys:

| Chain | Right | Missed | Wrong |
|---|---:|---:|---:|
| Plain frames | 99.5 % | 0.1 % | 0.5 % |
| Desktop: 16 bit, high-pass, gate 0.001, last 2048 samples | 99.3 % | 0.2 % | 0.5 % |
| Android: frames of 1024, 1768 or 3536 samples, gate 0.01 | 92.4 % to 92.8 % | 7 % | 0.5 % |
| Android with a gate of 0.001 | 99.2 % | 0.3 % | 0.5 % |

The range of a harp instead of the wider one of the tables changes nothing (99.3 % either way).

- The desktop chain costs nothing. Its gate does count: played 30 dB quieter, 14 % of the notes
  fall below it.
- The desktop had a third step, a noise reduction that took a learnt level away from every
  sample. It lost notes in every case: 98.7 % right if it learnt in a pause, 86.0 % if the player
  was playing while it learnt; with noise 20 dB below the notes 90.6 % and 78.5 % against 93.3 %
  without it. It was removed.
- On Android the length of a frame is the phone's buffer. It hardly matters for the note; frames
  of 1024 samples measure the cents less exactly (95 % within 6.3 cents instead of 4.8).
- Android's gate of 0.01 takes 7 % of the notes of these recordings, one of 0.001 takes 0.3 %.
  That is a number of the recordings, not of phones: measured on a phone, a harmonica played at
  it arrives at 0.02 to 0.3 and the noise of a room below 0.008, in which a tone around 2 kHz was
  found now and then. The gate was set between the two and is kept.

## The web app

The web app has the same three methods, written again in JavaScript after the Java classes
(`webapp/src/main/resources/static/scripts`: `McLeodMethod.js`, `YinMethod.js`, `Fft.js`). It used
to have older ones of its own. Measured with `webapp/src/test/javascript/recordings.mjs`, which
counts as the benchmark above, on three keys of every piece at a confidence of 0.7:

| Detectors | Frame | right | missed | wrong | false notes | per call |
|---|---|---|---|---|---|---|
| before: MPM | 8192 | 63.7 % | 21.6 % | 14.7 % | 6.2 % | 1.7 ms |
| before: YIN | 8192 | 61.0 % | 27.1 % | 11.9 % | 0.0 % | 16.9 ms |
| before: Hybrid | 8192 | 61.7 % | 21.0 % | 17.3 % | 6.2 % | 2.7 ms |
| now: MPM | 2048 | 99.49 % | 0.08 % | 0.43 % | 6.00 % | 0.11 ms |
| now: YIN | 2048 | 99.37 % | 0.11 % | 0.52 % | 1.29 % | 0.17 ms |
| now: Hybrid | 2048 | 99.37 % | 0.25 % | 0.39 % | 1.75 % | 0.27 ms |
| now: MPM | 4096 | 99.68 % | 0.02 % | 0.30 % | 3.70 % | 0.25 ms |
| now: YIN | 4096 | 99.64 % | 0.05 % | 0.31 % | 0.44 % | 0.37 ms |
| now: Hybrid | 4096 | 99.61 % | 0.14 % | 0.25 % | 0.89 % | 0.61 ms |

At 2048 samples the numbers are those of the Java classes, as they should be. The web app looks
at frames of 4096 samples (8192 above 48 kHz), which name fewer wrong and fewer false notes, and
starts a new frame every quarter of that: about 45 times a second. It used to wait for 8192
samples before it looked at all, five times a second.

What the page does around the detectors (`Microphone.js`, `PitchListener.js`,
`PitchProcessor.js`):

- It asks the browser for the microphone without echo cancellation, noise suppression and
  automatic gain. These are made for speech and take a held note for noise.
  Not so in Safari and on iPhone and iPad: there it takes the microphone as the browser gives
  it. Without its echo cancellation, Safari was seen to hand the page the sound played too fast
  for seconds at a time when the microphone and the loudspeaker are two devices. A held C4 was
  measured at 276 Hz for ten seconds and then, without a gap, at 261 Hz.
- It opens the audio at the moment Start is pressed, which some browsers require, and mixes all
  channels of the microphone into one.
- A frame quieter than an RMS of 0.001 holds no note, as in the desktop app.
- The detectors run in the audio thread, which has its own copies of them: the page hands the
  algorithm and the range of the harp over when it starts the thread. (The range used to be set
  on the page's copies only and never reached the thread.) Where the thread cannot be had, or
  loads and stays silent, the page listens itself, with the same framing.
- The harp page lets a lit note go out only after three frames without one (about 70 ms), so
  that a single frame that missed does not make it flicker.
- When it cannot listen it says why, in the language of the site: the page is not secure, the
  microphone was not allowed, there is none, it is in use, it went away.

### In a browser

`webapp/src/test/javascript/browser/recording.mjs` lets a recording be the microphone of the page
in Chromium, Firefox and WebKit (the engine of Safari) and reads every 10 ms which note the page
shows. On twelve short recordings joined with pauses, a minute in all, at a confidence of 0.7:

| Page | Browser | right note | no note | wrong note | shown in a pause |
|---|---|---|---|---|---|
| Harp | Chromium, Firefox, WebKit | 99.9 % | 0.0 % | 0.1 % | 0.0 % |
| Tuner | Chromium, Firefox, WebKit | 99.9 % | – | 0.1 % | – |

The same with YIN and Hybrid, and where the page listens itself. The line of the harp page lay a
median of 1.5 cents from the reference. The display follows the sound by about 0.1 s.

- Three switches in the address of the page help to look into a wrong pitch: `?trace` writes
  what is heard into the browser's console, `?listen=page` keeps the audio thread out, and
  `?mic=plain` or `?mic=music` asks for the microphone with or without the browser's help for
  speech. This is how the fault in Safari above was found.
- Not measured: a real microphone, and Safari itself. What a browser and a device do to the
  signal before the page gets it differs; the test hands the page a clean signal.

## Basic Pitch as a guide

The idea: the Basic Pitch model hears the last second and says which notes sound; the detector
takes, of the periods the frame could have, the one the model speaks for, and measures the cents
there (`McLeodPitchDetector.detect` with a `Hint`; "Guided" in the benchmark).

| | Wrong | Time per frame |
|---|---:|---:|
| Detector alone | 0.47 % | 0.1 ms |
| Model asked for every frame | 0.07 % | 22 ms |
| Model asked while a note begins (three frames) | 0.32 % | 7.5 ms on average |
| Model asked every fourth frame, its answer used for the next ones | 0.5 % to 0.6 % | 5.4 ms |

The model does remove most of what is left, but only if it runs for every frame, which costs two
hundred times the detector. Asked less often its answer comes too late for the beginning of a
note, where the mistakes are. It is therefore not used for single notes.
