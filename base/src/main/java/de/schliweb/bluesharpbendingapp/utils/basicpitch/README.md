# Basic Pitch Integration (Phase 0)

Dieses Package ist der Beginn der Java-Integration von **Basic Pitch** in Let's Bend,
gemäß `docs/Integrationskonzept_BasicPitch_LetsBend.md`, **Phase 0 – Java-basierter
A/B-Baseline-Vergleich**.

Leitprinzip: **Basic Pitch liefert nur Multi-Pitch-Kandidaten** („welche Töne klingen“);
die mundharmonikaspezifische Interpretation (Kanäle, Bends, Oktaven, Splits) bleibt
**deterministisch** in Let's Bend.

## Komponenten

| Klasse | Verantwortung | Python-Pendant |
|---|---|---|
| `MultiPitchDetector` | gemeinsame Schnittstelle (neben `ChordDetector`) für die Multi-Pitch-Stufe | – |
| `NoteEvent` | Multi-Pitch-Ereignis (`start`, `end`, `midi`, `amplitude`) | `note_events` |
| `BasicPitchModelRunner` | plattformspezifische Modell-Inferenz (NCNN auf Desktop und Android) | Backend-Wahl |
| `BasicPitchOutput` | rohe Modell-Tensoren `note`/`onset`/`contour` | `model_output` |
| `BasicPitchProvider` | Adapter Tensoren → `NoteEvent`s (als `MultiPitchDetector`) | `evaluate_basic_pitch.predict()` |
| `HarpTone` / `HarpPitchMapper` / `MappingConfig` / `ActiveChannel` / `MappingResult` | Mapping Noten → Harp-Kanäle (key-aware), Plausibilität | `harp_mapping.py` |
| `MultiPitchPostprocessor` / `MultiPitchPostprocessConfig` | Artefaktfilter + zeitliche Glättung | `postprocess.py` |
| `AudioResampler` | Vorverarbeitung auf 22050 Hz Mono (lineare Interpolation, Stereo→Mono) für jeden `BasicPitchModelRunner` | Resampling in `evaluate_basic_pitch.py` |
| `NcnnBasicPitchModelRunner` | `BasicPitchModelRunner` für Desktop und Android über NCNN (`nmp.ncnn.param`/`.bin`, Paket `utils.ncnn`); reproduziert Fensterung/Unwrapping der Referenz-Inferenz | `basic_pitch.inference.run_inference` |
| `ChordDetectorMultiPitchAdapter` | exponiert den bestehenden `ChordDetector` als `MultiPitchDetector` | – |
| `BaselineComparison` | engine-neutraler A/B-Mess-/Scoring-Harness (Tonklassen & Harp-Kanäle: TP/FP/FN, Precision/Recall/F1, Inferenzzeit) | Precision/Recall der pytest-Suiten |

## Status

- ✅ Deterministischer Kern (Mapping, Postprocessing, Note-Event-Extraktion) portiert und
  durch JUnit-Tests abgedeckt (`HarpPitchMapperTest`, `MultiPitchPostprocessorTest`,
  `BasicPitchProviderTest`).
- ✅ A/B-Baseline-Harness (`BaselineComparison`) + `ChordDetectorMultiPitchAdapter`: beide
  Engines laufen über dieselbe Schnittstelle und werden auf Tonklassen- und Harp-Kanal-Ebene
  mit Precision/Recall/F1 bewertet (`BaselineComparisonTest`).
- ✅ `AudioResampler`: deterministisches Resampling auf 22050 Hz Mono (das von jedem
  `BasicPitchModelRunner` benötigte Eingabeformat) inkl. Stereo→Mono-Downmix, durch
  `AudioResamplerTest` abgesichert (Länge, Frequenzerhalt, Edge-Cases).
- ✅ `NcnnBasicPitchModelRunner`: Runner für Desktop **und** Android über **NCNN**
  (`utils.ncnn.NcnnNet`, native Bibliothek `bluesharp_ncnn`, aus dem Submodul `external/ncnn`
  gebaut; siehe `docs/ncnn.md`). Eingabe `in0` (`[1,1,43844]` float, 22050 Hz), Ausgaben
  `out0` = onset, `out1` = note, `out2` = contour; die Fensterung (Front-Pad 3840, Fenster 43844 /
  Hop 36164) und das Unwrapping (15 Overlap-Frames/Seite verwerfen, Trim auf
  `floor(len*86/22050)`) bilden `basic_pitch.inference.run_inference` exakt nach.
  `NcnnBasicPitchModelRunnerTest` prüft Fenster-Konstanten, echte Läufe (C-Dur-Akkord, Einzelton
  bei 22050/44100/48000 Hz, Stille), Unabhängigkeit von der Thread-Zahl und die Nutzung aus
  Threads, die enden.
- ✅ **Umstieg von ONNX Runtime auf NCNN (Dezember 2026):** Das Modell wurde dafür in PyTorch
  mit den Gewichten des Originals neu aufgebaut und mit pnnx konvertiert
  (`tools/basic-pitch/export_ncnn.py`, Ergebnis bitgenau reproduzierbar). Abweichung zum
  Original höchstens 1,2e-3 auf Werten zwischen 0 und 1; im Phase-0-Benchmark
  (`:base:pitchBenchmark`) sind alle Basic-Pitch-Zeilen identisch. Es gibt keine
  plattformabhängige Maven-Abhängigkeit mehr; die native Bibliothek wird für jede Plattform aus
  denselben Quellen gebaut.
- ✅ **A/B-Lauf mit dem echten Modell:** `BaselineComparisonTest.abComparisonWithRealModel`
  treibt denselben `BaselineComparison`-Harness mit dem **realen** `NcnnBasicPitchModelRunner`
  (statt Test-Double) gegen den `ChordDetector` auf identischem C-Dur-Audio; das echte Modell
  erkennt die Tonklassen `{C, E, G}` (F1 ≥ 0.9).
- ✅ **Modell-Bundling:** Das Modell (`nmp.ncnn.param` ~10 KB, `nmp.ncnn.bin` ~710 KB) wird als
  Classpath-Ressource im `base`-Modul unter `base/src/main/resources/basic_pitch/` mitgeliefert
  (Konstante `NcnnBasicPitchModelRunner.BUNDLED_MODEL_RESOURCE = "/basic_pitch/nmp"`). Geladen
  wird es über `NcnnBasicPitchModelRunner.fromBundledModel()` (Verfügbarkeit via
  `isBundledModelAvailable()`); Desktop- und Android-Modul erhalten die Ressource transitiv über
  `base`.
- ✅ **Größerer A/B-Messlauf:** `BaselineReportTest` vergleicht beide Engines auf einem
  erweiterten Ground-Truth-Set (5 synthetische Fälle + reale `unbenannt2/3/4.wav`) unter
  identischer Fensterung (2 s/1 s) und identischem Filter (MIDI 48..96) und gibt eine
  Markdown-Tabelle (P/R/F1, Inferenzzeit, ~RAM) aus. Befund: synthetisch beide F1 = 1.00; auf
  der groben Tonklassen-Union höhere Precision beim `ChordDetector` (mittlerer F1 0.94 vs. 0.85),
  beide echtzeitfähig. Vollständige Tabelle + Interpretation: `docs/Phase0_AB_Baseline_Ergebnisse.md`.
  **Go-Entscheidung: Hybrid/optional**, Default `ChordDetector`. Damit ist **Phase 0 abgeschlossen.**
- ✅ Android nutzt denselben Runner; die Bibliothek baut `android/app/ncnn.gradle` für alle vier ABIs.

### Phase-0-Befund (synthetischer C-Dur-Akkord)

- Beide Engines erkennen die Tonklassen `{C, E, G}` perfekt (F1 = 1.00).
- Auf Kanal-Ebene war die ursprünglich greedy/eingabereihenfolge-sensitive Konfliktauflösung
  problematisch: G4 ist mehrdeutig (`3B` ≡ `2D`); je nach Reihenfolge konnte G4 auf `2D` landen
  und dadurch E4=`2B` (gleicher Kanal Blow/Draw-Konflikt) verdrängen.
- **Gelöst:** Die Zuweisung erfolgt nun **global** (`HarpPitchMapper.assignChannels`): unter allen
  konfliktfreien Belegungen wird diejenige mit den **meisten erkannten Tönen** gewählt
  (Tiebreaks: geringste Cents-Abweichung, dann Kandidatenpräferenz Blow/ungebogen). Dadurch wird
  der C-Dur-**Blow**-Akkord vollständig als `1B,2B,3B` und der **Draw**-Akkord als `1D,2D,3D`
  erkannt — beide ohne dass das mehrdeutige G4 einen Partnerton verdrängt
  (`BaselineComparisonTest.chordDetectorMapsCMajorToBlowTriad`, F1 = 1.00).

Die `HALF_TONES_*`-Tabellen sind 1:1 aus
`model/harmonica/RichterHarmonica.java` übernommen (Basis C4 = MIDI 60). Der `baseMidi`
des `HarpPitchMapper` ist konfigurierbar, sodass die Harp-Tonart später eingebunden
werden kann.
