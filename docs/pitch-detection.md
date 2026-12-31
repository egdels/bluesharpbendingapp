# Pitch detection of single notes

The app names the note a player sounds and how many cents it lies off. Three detectors can be
chosen in the settings: YIN, MPM (the default) and Hybrid. This page says how MPM works, how the
detectors are measured on recordings, and what was measured.

## The method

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
The Hybrid detector uses it for its middle range.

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

| Detector, threshold | Right | Missed | Wrong | With noise 20 dB below: right | wrong |
|---|---:|---:|---:|---:|---:|
| YIN, 0.95 | 57.6 % | 40.0 % | 2.5 % | 50.5 % | 1.8 % |
| YIN, 0.7 | 59.2 % | 27.6 % | 13.2 % | 57.7 % | 10.9 % |
| MPM before, 0.95 | 56.5 % | 43.3 % | 0.2 % | | |
| MPM before, 0.7 | 61.5 % | 22.9 % | 15.7 % | | |
| MPM, 0.95 | 93.8 % | 6.0 % | 0.2 % | 69.3 % | 0.1 % |
| MPM, 0.7 | 99.4 % | 0.1 % | 0.5 % | 93.1 % | 0.6 % |
| Hybrid, 0.95 | 92.6 % | 7.2 % | 0.3 % | 68.2 % | 0.1 % |
| Hybrid, 0.7 | 98.2 % | 0.9 % | 0.9 % | 91.8 % | 1.0 % |

("MPM before" was measured on three of the seven keys.) Where a detector is right, the median
distance to the reference is 1.4 cents for all of them. Playing the recordings 30 dB quieter
changes nothing.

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
