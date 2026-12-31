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
package de.schliweb.bluesharpbendingapp.benchmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.schliweb.bluesharpbendingapp.benchmark.RecordingBenchmark.Detector;
import de.schliweb.bluesharpbendingapp.benchmark.RecordingBenchmark.Piece;
import de.schliweb.bluesharpbendingapp.model.microphone.AudioSignalFilter;
import de.schliweb.bluesharpbendingapp.utils.McLeodPitchDetector;
import de.schliweb.bluesharpbendingapp.utils.PitchDetector;
import de.schliweb.bluesharpbendingapp.utils.YinMethod;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.BasicPitchOutput;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.NcnnBasicPitchModelRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleBiFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

class RecordingBenchmarkTest {

  @AfterEach
  void restore() {
    PitchDetector.restoreDefaults();
  }

  /** One of the app's detectors, told the range of the harp as the app tells it. */
  /** A detector as the microphone classes ask it, with the confidence threshold applied. */
  static Detector app(String algorithm, double sure) {
    return classic(
        algorithm,
        (f, sr) ->
            sure(
                "MPM".equals(algorithm)
                    ? PitchDetector.detectPitchMPM(f, sr)
                    : "YIN".equals(algorithm)
                        ? PitchDetector.detectPitchYIN(f, sr)
                        : PitchDetector.detectPitchHybrid(f, sr),
                sure));
  }

  /**
   * What the desktop microphone does before it asks a detector: 16-bit samples in frames of a tenth
   * of a second, every half of that; optionally its high-pass filter; its gate; and the last 2048
   * samples for the detector.
   */
  static Detector desktop(String name, Detector inner, boolean highPass) {
    return new Detector() {
      private final AudioSignalFilter filter = new AudioSignalFilter();
      private final double[] buffer = new double[2 * RecordingBenchmark.HOP];
      private final double[] cut = new double[RecordingBenchmark.FRAME];
      private double[] heard;
      private int end;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        inner.start(minFrequency, maxFrequency, sampleRate);
        filter.reset();
      }

      @Override
      public void hear(double[] samples, int from, int to) {
        heard = samples;
        end = to;
      }

      @Override
      public double detect(double[] frame) {
        int start = end - buffer.length;
        for (int i = 0; i < buffer.length; i++) {
          double sample = start + i >= 0 ? heard[start + i] : 0.0;
          buffer[i] = Math.max(-32768, Math.min(32767, Math.round(sample * 32768.0))) / 32768.0;
        }
        if (highPass) {
          filter.applyHighPassFilter(buffer);
        }
        if (filter.isBelowNoiseGate(PitchDetector.calcRMS(buffer))) {
          return -1;
        }
        System.arraycopy(buffer, buffer.length - cut.length, cut, 0, cut.length);
        return inner.detect(cut);
      }
    };
  }

  /**
   * What the Android microphone does: frames as long as the phone's buffer, each given whole to the
   * detector, and none from a frame quieter than its gate.
   */
  static Detector android(String name, Detector inner, int samples, double gate) {
    return new Detector() {
      private final double[] cut = new double[samples];
      private double[] heard;
      private int end;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        inner.start(minFrequency, maxFrequency, sampleRate);
      }

      @Override
      public void hear(double[] heardSamples, int from, int to) {
        heard = heardSamples;
        end = to;
      }

      @Override
      public double detect(double[] frame) {
        for (int i = 0; i < samples; i++) {
          int at = end - samples + i;
          cut[i] = at >= 0 ? heard[at] : 0.0;
        }
        if (PitchDetector.calcRMS(cut) < gate) {
          return -1;
        }
        return inner.detect(cut);
      }
    };
  }

  private static double sure(PitchDetector.PitchDetectionResult result, double sure) {
    return result.confidence() < sure ? -1 : result.pitch();
  }

  static Detector classic(String name, ToDoubleBiFunction<double[], Integer> function) {
    return new Detector() {
      private int rate;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        PitchDetector.setMinFrequency(minFrequency);
        PitchDetector.setMaxFrequency(maxFrequency);
        rate = sampleRate;
      }

      @Override
      public double detect(double[] frame) {
        return function.applyAsDouble(frame, rate);
      }
    };
  }

  static List<Detector> detectors() {
    List<Detector> detectors = new ArrayList<>();
    detectors.add(classic("YIN", (f, sr) -> PitchDetector.detectPitchYIN(f, sr).pitch()));
    detectors.add(classic("MPM", (f, sr) -> PitchDetector.detectPitchMPM(f, sr).pitch()));
    detectors.add(classic("Hybrid", (f, sr) -> PitchDetector.detectPitchHybrid(f, sr).pitch()));
    for (double margin : new double[] {0.02, 0.03, 0.05, 0.08}) {
      detectors.add(yin("Yin +" + margin, margin, 0.7));
    }
    // The detectors behind what the apps do to the sound before they ask them.
    for (String algorithm : new String[] {"MPM", "Hybrid"}) {
      for (double sure : new double[] {0.95, 0.7}) {
        String tail = " " + algorithm + " sure " + sure;
        detectors.add(desktop("Desktop only cut" + tail, app(algorithm, sure), false));
        detectors.add(desktop("Desktop" + tail, app(algorithm, sure), true));
        for (int samples : new int[] {1024, 1768, 3536}) {
          detectors.add(android("Android " + samples + tail, app(algorithm, sure), samples, 0.01));
        }
        detectors.add(android("Android 1768 gate 0.001" + tail, app(algorithm, sure), 1768, 0.001));
      }
    }
    for (double sure : new double[] {0.9, 0.85, 0.8, 0.75}) {
      detectors.add(
          classic("MPM sure " + sure, (f, sr) -> sure(PitchDetector.detectPitchMPM(f, sr), sure)));
    }
    for (double sure : new double[] {0.95, 0.7}) {
      detectors.add(
          classic("YIN sure " + sure, (f, sr) -> sure(PitchDetector.detectPitchYIN(f, sr), sure)));
      detectors.add(
          classic("MPM sure " + sure, (f, sr) -> sure(PitchDetector.detectPitchMPM(f, sr), sure)));
      detectors.add(
          classic(
              "Hybrid sure " + sure,
              (f, sr) -> sure(PitchDetector.detectPitchHybrid(f, sr), sure)));
      detectors.add(
          mcLeod(
              "McLeod 0.95 sure " + sure,
              new McLeodPitchDetector().peakShare(0.95).minClarity(sure)));
    }
    for (double share : new double[] {0.85, 0.9, 0.93, 0.95, 0.96, 0.97, 0.98}) {
      detectors.add(
          mcLeod("McLeod " + share, new McLeodPitchDetector().peakShare(share).minClarity(0.7)));
    }
    detectors.add(
        mcLeod(
            "McLeod 0.93 clarity 0.5", new McLeodPitchDetector().peakShare(0.93).minClarity(0.5)));
    detectors.add(
        mcLeod(
            "McLeod 0.93 plain",
            new McLeodPitchDetector().peakShare(0.93).minClarity(0.7).measuringOverPeriods(false)));
    if (NcnnBasicPitchModelRunner.isBundledModelAvailable()) {
      detectors.add(guided("Guided 0.95", 0.95));
    }
    return detectors;
  }

  /**
   * The McLeod detector led by Basic Pitch: the model hears the last second and says which notes
   * sound; the detector takes the period that fits one of them and measures it in the frame.
   */
  static Detector guided(String name, double share) {
    McLeodPitchDetector detector = new McLeodPitchDetector().peakShare(share).minClarity(0.7);
    return new Detector() {
      private final double[] second = new double[RecordingBenchmark.SAMPLE_RATE];
      private NcnnBasicPitchModelRunner runner;
      private double min;
      private double max;
      private int rate;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        min = minFrequency;
        max = maxFrequency;
        rate = sampleRate;
        java.util.Arrays.fill(second, 0.0);
        if (runner == null) {
          try {
            runner = NcnnBasicPitchModelRunner.fromBundledModel();
          } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
          }
        }
      }

      @Override
      public void hear(double[] samples, int from, int to) {
        int count = Math.min(to - from, second.length);
        System.arraycopy(second, count, second, 0, second.length - count);
        System.arraycopy(samples, to - count, second, second.length - count, count);
      }

      @Override
      public double detect(double[] frame) {
        return detector
            .detect(frame, rate, min, max, hint(runner.run(second, rate).note()))
            .pitch();
      }

      private McLeodPitchDetector.Hint hint(float[][] notes) {
        // The model's last frames lie at the edge of what it heard; those before are surer.
        int to = notes.length - 2;
        int from = Math.max(0, to - 10);
        return frequency -> {
          int midi = (int) Math.round(69 + 12 * Math.log(frequency / 440.0) / Math.log(2));
          int index = midi - BasicPitchOutput.MIN_MIDI;
          if (index < 0 || index >= BasicPitchOutput.NUM_NOTES || to <= from) {
            return 0;
          }
          double sum = 0;
          for (int f = from; f < to; f++) {
            sum += notes[f][index];
          }
          return sum / (to - from);
        };
      }
    };
  }

  static Detector yin(String name, double margin, double sure) {
    YinMethod method = new YinMethod().margin(margin).maxDip(1 - sure);
    return new Detector() {
      private double min;
      private double max;
      private int rate;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        min = minFrequency;
        max = maxFrequency;
        rate = sampleRate;
      }

      @Override
      public double detect(double[] frame) {
        return method.detect(frame, rate, min, max).pitch();
      }
    };
  }

  static Detector mcLeod(String name, McLeodPitchDetector detector) {
    return new Detector() {
      private double min;
      private double max;
      private int rate;

      @Override
      public String name() {
        return name;
      }

      @Override
      public void start(double minFrequency, double maxFrequency, int sampleRate) {
        min = minFrequency;
        max = maxFrequency;
        rate = sampleRate;
      }

      @Override
      public double detect(double[] frame) {
        return detector.detect(frame, rate, min, max).pitch();
      }
    };
  }

  @Test
  @Tag("recordings")
  void measureTheDetectorsAgainstTheRecordings() throws IOException {
    String folder = System.getProperty("recordings", "");
    assumeTrue(!folder.isEmpty(), "No folder of recordings given (-Precordings=...)");
    List<Path> pieces = RecordingBenchmark.files(Path.of(folder));
    assertFalse(pieces.isEmpty(), "No prepared recordings in " + folder);

    String only = System.getProperty("recordings.detectors", "");
    List<Detector> detectors =
        detectors().stream().filter(d -> only.isEmpty() || d.name().matches(only)).toList();
    boolean isQuick = Boolean.getBoolean("recordings.quick");
    List<RecordingBenchmark.Condition> conditions =
        isQuick ? RecordingBenchmark.conditions().subList(0, 1) : RecordingBenchmark.conditions();
    if (isQuick) {
      // Three of the seven keys.
      pieces =
          pieces.stream()
              .filter(
                  p ->
                      p.toString()
                          .matches(
                              ".*__("
                                  + System.getProperty("recordings.keys", "\\+0|-3|\\+4")
                                  + ")\\.wav"))
              .toList();
    }
    String mistakesFile = System.getProperty("recordings.mistakes", "");
    if (!mistakesFile.isEmpty()) {
      RecordingBenchmark.mistakes = new ArrayList<>();
    }

    String report =
        "# Pitch detection benchmark (recordings)\n\n"
            + pieces.size()
            + " files. Frames of "
            + RecordingBenchmark.FRAME
            + " samples every "
            + RecordingBenchmark.HOP
            + ", as the desktop app cuts them.\n\n"
            + RecordingBenchmark.markdown(RecordingBenchmark.run(pieces, detectors, conditions));
    System.out.println(report);
    if (!mistakesFile.isEmpty()) {
      Files.write(Path.of(mistakesFile), RecordingBenchmark.mistakes, StandardCharsets.UTF_8);
      RecordingBenchmark.mistakes = null;
    }
    String target = System.getProperty("recordingBenchmark.reportDir", "");
    if (!target.isEmpty()) {
      Path directory = Path.of(target);
      Files.createDirectories(directory);
      Files.writeString(directory.resolve("report.md"), report, StandardCharsets.UTF_8);
    }
  }

  @Test
  void aFrameCountsOnlyWhereTheReferenceIsSure() {
    int labels = 40;
    double[] pitch = new double[labels];
    char[] state = new char[labels];
    for (int i = 0; i < labels; i++) {
      pitch[i] = i < 20 ? 440 : 0;
      state[i] = i < 20 ? 'V' : 'U';
    }
    Piece piece = new Piece("test", 0, new double[labels * 256], pitch, state);

    assertEquals(440, RecordingBenchmark.truth(piece, 0), 1e-9);
    assertEquals(0, RecordingBenchmark.truth(piece, 20 * 256), 1e-9);
    // Half note, half nothing: not counted.
    assertTrue(Double.isNaN(RecordingBenchmark.truth(piece, 15 * 256)));

    state[3] = 'X';
    assertTrue(Double.isNaN(RecordingBenchmark.truth(piece, 0)));
    state[3] = 'V';
    // A note that moves by more than 60 cents within the frame is not one pitch.
    pitch[5] = 440 * Math.pow(2, 80 / 1200.0);
    assertTrue(Double.isNaN(RecordingBenchmark.truth(piece, 0)));
  }

  @Test
  void anOctaveOrATwelfthIsAHarmonicAFourthIsNot() {
    assertTrue(RecordingBenchmark.isHarmonic(880, 440));
    assertTrue(RecordingBenchmark.isHarmonic(220, 440));
    assertTrue(RecordingBenchmark.isHarmonic(1320, 440));
    assertFalse(RecordingBenchmark.isHarmonic(587, 440));

    RecordingBenchmark.Stats stats = new RecordingBenchmark.Stats();
    stats.add(440, 441, 1000);
    stats.add(440, 880, 1000);
    stats.add(440, -1, 1000);
    stats.add(0, 300, 1000);
    stats.add(0, -1, 1000);
    assertEquals(3, stats.notes);
    assertEquals(100.0 / 3, stats.right(), 1e-9);
    assertEquals(100.0 / 3, stats.wrong(), 1e-9);
    assertEquals(100.0 / 3, stats.harmonicShare(), 1e-9);
    assertEquals(100.0 / 3, stats.missed(), 1e-9);
    assertEquals(50.0, stats.falseShare(), 1e-9);
  }
}
