# The web app in a real browser

The tests one folder up need Node only and test the detectors. The two scripts here test what
comes before and after them: the page opens the microphone, listens in the audio thread and
shows a note. They drive Chromium, Firefox and WebKit (the engine of Safari) with
[Playwright](https://playwright.dev) and give the page a microphone of their own, so no real
microphone and no permission is needed.

They are not part of the build. Playwright and its browsers are not part of the repository;
install them in a folder of your own:

```
mkdir <folder> && cd <folder>
npm init -y && npm install playwright
npx playwright install chromium-headless-shell firefox webkit
```

Start the website (`./gradlew :webapp:bootRun`) and then:

```
node webapp/src/test/javascript/browser/recording.mjs --playwright=<folder> \
     --wav=<recording>.wav --csv=<recording>.csv --browser=webkit --page=letsbend --brief=1
node webapp/src/test/javascript/browser/cases.mjs --playwright=<folder> --browser=firefox
```

`recording.mjs` plays a recording of a harmonica as the microphone, reads every 10 ms which note
the page shows, and counts against the reference pitches of the recording: the right note, no
note, a wrong note, and a note shown where nothing sounds. For the harp page it chooses the key
that holds most notes of the recording. Its scenarios take the audio thread away, let the
microphone fail or go away, and so on; the head of the file lists them.

`cases.mjs` uses a made tone and prints what the page showed in a handful of cases: a page that
is not secure, Stop while the browser still asks for the microphone, starting again, the cents
beside an enlarged note, the tuner's settings and texts.

What they cannot show: a real microphone, and Safari itself. WebKit here is Safari's engine
without Safari around it.
