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

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Measures pitch detectors against recordings of harmonicas.
 *
 * <p>The recordings are not part of the repository. {@code tools/pitch-corpus/prepare.py} makes a
 * folder of them: every piece in seven keys, each with a file that says what is played when (a note
 * and its pitch, nothing, or "unsure"). How that reference is made and what it is worth is
 * described there. Here every piece is cut into frames as the desktop app cuts the microphone
 * signal, each detector is asked for the pitch of every frame, and the answers are counted:
 *
 * <ul>
 *   <li>where a note is played: how often the detector finds it, how often it names another note
 *       (more than 50 cents off), and how often that other note is an octave or another harmonic of
 *       the right one;
 *   <li>where nothing is played: how often it hears a note all the same;
 *   <li>how long a call takes.
 * </ul>
 *
 * <p>Frames the reference is unsure of (chords, the edges of notes) are left out.
 */
public final class RecordingBenchmark {

  /** A detector that may remember what it heard before. */
  public interface Detector {
    String name();

    /** A new piece begins: forget the last one. The harp sounds between the two frequencies. */
    void start(double minFrequency, double maxFrequency, int sampleRate);

    /** What the microphone delivered since the last call: more than the frame that follows. */
    default void hear(double[] samples, int from, int to) {
      // Most detectors look at the frame only.
    }

    /** The pitch of the frame in Hz, or a value of zero or less if it holds no note. */
    double detect(double[] frame);
  }

  static final int SAMPLE_RATE = 44100;

  /** The desktop app reads 4410 samples, moves on by half of them, and looks at the last 2048. */
  static final int HOP = 2205;

  static final int FRAME = 2048;

  /** The reference says what is played every 256 samples. */
  static final int LABEL_HOP = 256;

  /** Within a frame the reference may move by this much and still count as one note. */
  private static final double STEADY_CENTS = 60.0;

  private static final double GROSS_CENTS = 50.0;

  /**
   * If set, every frame in which a detector misses a note or names another is noted here: detector,
   * piece, key, second, the reference's pitch and the detector's.
   */
  static List<String> mistakes;

  /** Which range the detectors are given for a piece: "wide", "lowest" or "highest". */
  static String range = System.getProperty("recordings.range", "wide");

  private RecordingBenchmark() {}

  /** One piece in one key. */
  @SuppressWarnings("ArrayRecordComponent")
  record Piece(String name, int shift, double[] samples, double[] pitch, char[] state) {

    /** The lowest and highest frequency of a harp that could play the piece. */
    double[] range() {
      double low = Double.MAX_VALUE;
      double high = 0;
      for (int i = 0; i < pitch.length; i++) {
        if (state[i] == 'V') {
          low = Math.min(low, pitch[i]);
          high = Math.max(high, pitch[i]);
        }
      }
      if (high == 0) {
        return new double[] {80, 4000};
      }
      double half = Math.pow(2, 50 / 1200.0);
      switch (range) {
        case "lowest":
          // As the app sets it for a harp whose lowest note is the lowest of the piece: from 50
          // cents below that note to 50 cents above the note three octaves higher.
          return new double[] {low / half, Math.max(high, low * 8) * half};
        case "highest":
          // As the app sets it for a harp whose highest note is the highest of the piece.
          return new double[] {Math.min(low, high / 8) / half, high * half};
        default:
          // Wider than any harp: three octaves and more, and room below the lowest note.
          double min = low * 0.85;
          return new double[] {min, Math.max(high * 1.15, min * 9)};
      }
    }
  }

  /** What a frame holds according to the reference: a pitch, 0 for nothing, NaN for unsure. */
  static double truth(Piece piece, int start) {
    int first = (int) Math.ceil(start / (double) LABEL_HOP);
    int last = Math.min(piece.pitch.length - 1, (start + FRAME) / LABEL_HOP);
    if (first > last) {
      return Double.NaN;
    }
    boolean isNote = piece.state[first] == 'V';
    double low = Double.MAX_VALUE;
    double high = 0;
    double[] values = new double[last - first + 1];
    for (int i = first; i <= last; i++) {
      char state = piece.state[i];
      if (state == 'X' || (state == 'V') != isNote) {
        return Double.NaN;
      }
      values[i - first] = piece.pitch[i];
      low = Math.min(low, piece.pitch[i]);
      high = Math.max(high, piece.pitch[i]);
    }
    if (!isNote) {
      return 0;
    }
    if (cents(high, low) > STEADY_CENTS) {
      return Double.NaN;
    }
    Arrays.sort(values);
    return values[values.length / 2];
  }

  static double cents(double a, double b) {
    return 1200.0 * Math.log(a / b) / Math.log(2);
  }

  /** The counts of one detector over a set of frames. */
  static final class Stats {
    int notes;
    int found;
    int gross;
    int harmonic;
    int below;
    int silent;
    int falseNotes;
    long nanos;
    int calls;
    final List<Double> errors = new ArrayList<>();

    void add(double truth, double detected, long took) {
      nanos += took;
      calls++;
      if (truth == 0) {
        silent++;
        if (detected > 0) {
          falseNotes++;
        }
        return;
      }
      notes++;
      if (detected <= 0) {
        return;
      }
      found++;
      double off = Math.abs(cents(detected, truth));
      if (off > GROSS_CENTS) {
        gross++;
        if (isHarmonic(detected, truth)) {
          harmonic++;
          if (detected < truth) {
            below++;
          }
        }
      } else {
        errors.add(off);
      }
    }

    void add(Stats other) {
      notes += other.notes;
      found += other.found;
      gross += other.gross;
      harmonic += other.harmonic;
      below += other.below;
      silent += other.silent;
      falseNotes += other.falseNotes;
      nanos += other.nanos;
      calls += other.calls;
      errors.addAll(other.errors);
    }

    /** Frames with a note in which the detector names that note, in percent. */
    double right() {
      return notes == 0 ? 0 : 100.0 * (found - gross) / notes;
    }

    double missed() {
      return notes == 0 ? 0 : 100.0 * (notes - found) / notes;
    }

    double wrong() {
      return notes == 0 ? 0 : 100.0 * gross / notes;
    }

    double harmonicShare() {
      return notes == 0 ? 0 : 100.0 * harmonic / notes;
    }

    /** Frames in which the detector names a note an octave or more below the right one. */
    double belowShare() {
      return notes == 0 ? 0 : 100.0 * below / notes;
    }

    double falseShare() {
      return silent == 0 ? 0 : 100.0 * falseNotes / silent;
    }

    double percentile(double p) {
      if (errors.isEmpty()) {
        return 0;
      }
      double[] sorted = errors.stream().mapToDouble(Double::doubleValue).sorted().toArray();
      return sorted[(int) Math.min(sorted.length - 1, Math.floor(p * sorted.length))];
    }

    double micros() {
      return calls == 0 ? 0 : nanos / 1000.0 / calls;
    }
  }

  /** Whether one frequency is a whole multiple of the other, within 50 cents. */
  static boolean isHarmonic(double detected, double truth) {
    double ratio = detected > truth ? detected / truth : truth / detected;
    long whole = Math.round(ratio);
    return whole >= 2 && whole <= 8 && Math.abs(cents(ratio, (double) whole)) <= GROSS_CENTS;
  }

  /** The prepared recordings of a folder: the files, not yet read. */
  static List<Path> files(Path folder) throws IOException {
    try (Stream<Path> all = Files.list(folder)) {
      return all.filter(
              p -> {
                String name = p.getFileName().toString();
                return name.endsWith(".wav")
                    && name.contains("__")
                    && Files.exists(
                        p.resolveSibling(name.substring(0, name.length() - 4) + ".csv"));
              })
          .sorted()
          .toList();
    }
  }

  static Piece load(Path wav) throws IOException {
    String file = wav.getFileName().toString();
    String stem = file.substring(0, file.length() - 4);
    int cut = stem.lastIndexOf("__");
    List<String> lines =
        Files.readAllLines(wav.resolveSibling(stem + ".csv"), StandardCharsets.UTF_8);
    double[] pitch = new double[lines.size() - 1];
    char[] state = new char[lines.size() - 1];
    for (int i = 1; i < lines.size(); i++) {
      String[] parts = lines.get(i).split(",", -1);
      pitch[i - 1] = Double.parseDouble(parts[1]);
      state[i - 1] = parts[2].charAt(0);
    }
    return new Piece(
        stem.substring(0, cut), Integer.parseInt(stem.substring(cut + 2)), read(wav), pitch, state);
  }

  private static double[] read(Path wav) throws IOException {
    try (InputStream in = new BufferedInputStream(Files.newInputStream(wav));
        AudioInputStream audio = AudioSystem.getAudioInputStream(in)) {
      AudioFormat format = audio.getFormat();
      if (format.getChannels() != 1
          || format.getSampleSizeInBits() != 16
          || Math.round(format.getSampleRate()) != SAMPLE_RATE
          || format.isBigEndian()) {
        throw new IOException("Not 16 bit, one channel, 44100 Hz: " + wav);
      }
      byte[] bytes = audio.readAllBytes();
      double[] samples = new double[bytes.length / 2];
      for (int i = 0; i < samples.length; i++) {
        samples[i] = ((bytes[2 * i + 1] << 8) | (bytes[2 * i] & 0xff)) / 32768.0;
      }
      return samples;
    } catch (UnsupportedAudioFileException e) {
      throw new IOException(wav.toString(), e);
    }
  }

  /**
   * How a piece reaches the detector: as recorded, quieter, or with noise under it.
   *
   * @param gain what every sample is multiplied with
   * @param noiseDb the level of the noise below the level of the piece's notes, in dB; 0 for none
   */
  record Condition(String name, double gain, double noiseDb) {

    double[] apply(Piece piece) {
      double[] in = piece.samples();
      if (gain == 1.0 && noiseDb == 0) {
        return in;
      }
      double noise = noiseDb == 0 ? 0 : noteLevel(piece) * Math.pow(10, -noiseDb / 20.0);
      // The same noise every run. It falls towards high frequencies as room and breath noise do.
      java.util.Random random = new java.util.Random(piece.name().hashCode() * 31L + piece.shift());
      double[] out = new double[in.length];
      double low = 0;
      for (int i = 0; i < in.length; i++) {
        double white = random.nextGaussian();
        low += 0.05 * (white - low);
        // Half of the power below about 350 Hz, half spread evenly.
        out[i] = gain * (in[i] + noise * (0.7071 * white + 0.7071 * low * 6.2));
      }
      return out;
    }

    /** The level (RMS) of the piece where notes are played. */
    private static double noteLevel(Piece piece) {
      double sum = 0;
      long count = 0;
      double[] in = piece.samples();
      for (int label = 0; label < piece.state().length; label++) {
        if (piece.state()[label] != 'V') {
          continue;
        }
        int from = label * LABEL_HOP;
        for (int i = from; i < Math.min(in.length, from + LABEL_HOP); i++) {
          sum += in[i] * in[i];
          count++;
        }
      }
      return count == 0 ? 0 : Math.sqrt(sum / count);
    }
  }

  static List<Condition> conditions() {
    return List.of(
        new Condition("As recorded", 1.0, 0),
        new Condition("Quiet (-30 dB)", Math.pow(10, -30 / 20.0), 0),
        new Condition("Noise 20 dB below the notes", 1.0, 20),
        new Condition("Noise 10 dB below the notes", 1.0, 10));
  }

  /** Per condition, per detector, per piece name (all keys together). */
  static Map<String, Map<String, Map<String, Stats>>> run(
      List<Path> files, List<Detector> detectors, List<Condition> conditions) throws IOException {
    Map<String, Map<String, Map<String, Stats>>> results = new LinkedHashMap<>();
    for (Condition condition : conditions) {
      Map<String, Map<String, Stats>> perDetector = new LinkedHashMap<>();
      results.put(condition.name(), perDetector);
      for (Detector detector : detectors) {
        perDetector.put(detector.name(), new java.util.TreeMap<>());
      }
    }
    boolean isWarm = false;
    // One piece at a time: all of them together do not fit into memory.
    for (Path file : files) {
      Piece piece = load(file);
      if (!isWarm) {
        // Once through a piece for nothing, so that nothing is measured while Java warms up.
        for (Detector detector : detectors) {
          measure(piece, piece.samples(), detector, new Stats());
        }
        isWarm = true;
      }
      for (Condition condition : conditions) {
        double[] samples = condition.apply(piece);
        for (Detector detector : detectors) {
          Stats stats =
              results
                  .get(condition.name())
                  .get(detector.name())
                  .computeIfAbsent(piece.name(), name -> new Stats());
          measure(piece, samples, detector, stats);
        }
      }
    }
    return results;
  }

  private static void measure(Piece piece, double[] samples, Detector detector, Stats stats) {
    double[] range = piece.range();
    detector.start(range[0], range[1], SAMPLE_RATE);
    double[] frame = new double[FRAME];
    // The first frame ends where the app's first read ends.
    for (int end = 2 * HOP; end <= samples.length; end += HOP) {
      int start = end - FRAME;
      detector.hear(samples, end == 2 * HOP ? 0 : end - HOP, end);
      System.arraycopy(samples, start, frame, 0, FRAME);
      // Every frame is given to the detector, also those that are not counted: a detector that
      // remembers must hear the piece without gaps.
      long before = System.nanoTime();
      double detected = detector.detect(frame);
      long took = System.nanoTime() - before;
      double truth = truth(piece, start);
      if (!Double.isNaN(truth)) {
        stats.add(truth, detected, took);
        if (mistakes != null
            && truth > 0
            && (detected <= 0 || Math.abs(cents(detected, truth)) > GROSS_CENTS)) {
          mistakes.add(
              String.format(
                  Locale.ROOT,
                  "%s\t%s\t%+d\t%.3f\t%.2f\t%.2f",
                  detector.name(),
                  piece.name(),
                  piece.shift(),
                  start / (double) SAMPLE_RATE,
                  truth,
                  detected));
        }
      }
    }
  }

  static String markdown(Map<String, Map<String, Map<String, Stats>>> all) {
    StringBuilder out = new StringBuilder();
    for (var condition : all.entrySet()) {
      out.append("## ").append(condition.getKey()).append("\n\n");
      out.append(
          "| Detector | Frames with a note | Right note | Missed | Wrong note | of these a harmonic"
              + " | of these below | Median \\|cents\\| | P95 \\|cents\\| | Frames without | Heard a note |"
              + " µs/call |\n");
      out.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
      for (var detector : condition.getValue().entrySet()) {
        Stats sum = new Stats();
        detector.getValue().values().forEach(sum::add);
        out.append(row(detector.getKey(), sum));
      }
      out.append('\n');
    }
    Map<String, Map<String, Stats>> results = all.values().iterator().next();
    out.append("## Right note as recorded, per piece (all keys), in percent\n\n");
    out.append("| Piece | Frames |");
    results.keySet().forEach(name -> out.append(' ').append(name).append(" |"));
    out.append("\n|---|---:|");
    results.keySet().forEach(name -> out.append("---:|"));
    out.append('\n');
    Map<String, Stats> first = results.values().iterator().next();
    for (String piece : first.keySet()) {
      if (first.get(piece).notes == 0) {
        continue;
      }
      out.append("| ").append(piece).append(" | ").append(first.get(piece).notes).append(" |");
      for (Map<String, Stats> perPiece : results.values()) {
        out.append(String.format(Locale.ROOT, " %.1f |", perPiece.get(piece).right()));
      }
      out.append('\n');
    }
    return out.toString();
  }

  private static String row(String name, Stats s) {
    return String.format(
        Locale.ROOT,
        "| %s | %d | %.2f %% | %.2f %% | %.2f %% | %.2f %% | %.2f %% | %.2f | %.2f | %d | %.2f %% |"
            + " %.0f |%n",
        name,
        s.notes,
        s.right(),
        s.missed(),
        s.wrong(),
        s.harmonicShare(),
        s.belowShare(),
        s.percentile(0.5),
        s.percentile(0.95),
        s.silent,
        s.falseShare(),
        s.micros());
  }
}
