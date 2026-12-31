# Tests of the web app's pitch detection

The web app finds the pitch with the same methods as the apps, written again in JavaScript
(`webapp/src/main/resources/static/scripts`): `McLeodMethod.js`, `YinMethod.js` and `Fft.js` follow
the Java classes of the shared code line by line; `MPMPitchDetector.js`, `YINPitchDetector.js` and
`HybridPitchDetector.js` are what the pages call; `PitchListener.js` cuts the microphone's sound
into frames. See [docs/pitch-detection.md](../../../../docs/pitch-detection.md).

The files here need Node and nothing else. The folder [browser](browser) holds tests that drive real
browsers; they need more and are described there.

## `detectors.test.mjs`

Tests on made tones: the notes of a harp from low to high, strong overtones, a bend, silence,
noise, the range of the harp, and the framing.

```
./gradlew :webapp:jsTest
node --test webapp/src/test/javascript/detectors.test.mjs
```

The task is not part of `check`, so that the build does not need Node.

## `package.test.mjs`

Tests of the npm package (`package.json` and `npm/src` at the top of the repository), which hands
out these scripts: that everything it names is there and a detector asked through it finds a
note. It runs with the task above.

## `recordings.mjs`

Measures the detectors on recordings of harmonicas and counts as the recording benchmark of the
Java code does, so that the numbers can be laid side by side. The recordings are not part of the
repository; `tools/pitch-corpus/prepare.py` makes the folder.

```
node webapp/src/test/javascript/recordings.mjs <corpus> [--frame=4096] [--hop=2205]
     [--confidence=0.7] [--keys=REGEX] [--scripts=<folder of detectors>]
```

`--scripts` measures another set of detector files, an older state for example.
