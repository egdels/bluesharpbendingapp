package de.schliweb.bluesharpbendingapp.model.microphone.android;

/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the “Software”),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */

import android.annotation.SuppressLint;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Process;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import de.schliweb.bluesharpbendingapp.model.harmonica.Harmonica;
import de.schliweb.bluesharpbendingapp.model.microphone.AbstractMicrophone;
import de.schliweb.bluesharpbendingapp.model.microphone.Microphone;
import de.schliweb.bluesharpbendingapp.model.microphone.MicrophoneHandler;
import de.schliweb.bluesharpbendingapp.utils.*;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchChordTracker;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchEngine;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Implementation of the {@link Microphone} interface specific to the Android platform. This class
 * provides functionality for capturing and processing audio data from the device's microphone. It
 * allows real-time audio analysis, including pitch detection and amplitude measurement, using
 * configurable algorithms and threading mechanisms.
 *
 * <p>Main features include: - Audio recording using Android's {@link AudioRecord} API. -
 * Customizable pitch detection algorithm (e.g., YIN, MPM). - Multi-threaded processing with
 * specialized executors for audio data capture and analysis.
 */
public class MicrophoneAndroid extends AbstractMicrophone {

  /**
   * The sample rate used for audio recording and processing.
   *
   * <p>This constant defines the number of audio samples captured per second and is set to 44,100
   * Hz (CD-quality audio). It is a standard sample rate suitable for most audio recording
   * applications, providing high fidelity audio data.
   *
   * <p>The sample rate is used in various audio processing operations, including pitch detection
   * and RMS (Root Mean Square) calculations, to ensure consistent and accurate results.
   */
  private static final int SAMPLE_RATE = 44100;

  /** Basic Pitch analysis window, hop and result lifetime (see {@link MultiPitchChordTracker}). */
  private static final double MULTI_PITCH_WINDOW_SECONDS = 1.0;

  private static final double MULTI_PITCH_HOP_SECONDS = 0.4;
  private static final double MULTI_PITCH_MAX_AGE_SECONDS = 0.6;

  /**
   * The Basic Pitch chord tracker, or {@code null} when the per-buffer ChordDetector is used (the
   * default). Survives closing and reopening the microphone.
   */
  private final AtomicReference<MultiPitchChordTracker> chordTracker = new AtomicReference<>();

  /**
   * The default audio buffer size used for capturing and processing audio data in the microphone
   * system.
   *
   * <p>This value is determined by taking the maximum of a predefined constant size (4096 bytes)
   * and the minimum buffer size required by the {@link AudioRecord#getMinBufferSize(int, int, int)}
   * API, based on the configured sample rate, channel configuration, and encoding format.
   *
   * <p>A sufficiently large buffer size ensures that audio data is captured and processed without
   * underruns and provides reliable real-time performance for audio recording tasks.
   */
  private static final int BUFFER_SIZE =
      Math.max(
          4096,
          AudioRecord.getMinBufferSize(
              SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT));

  /**
   * A volatile instance of {@link MicrophoneHandler} used for handling frequency and amplitude data
   * from the microphone.
   *
   * <p>This variable allows communication between the processed audio data and an external handler
   * or observer. It is used to pass detected pitch (frequency) and RMS (Root Mean Square) values of
   * audio data to be managed or displayed as needed. When a valid {@link MicrophoneHandler} is set,
   * it ensures that real-time audio processing results are effectively utilized by the associated
   * handler.
   *
   * <p>Since this field is defined as volatile, it maintains thread safety and ensures visibility
   * of updates across the different threads involved in audio recording and processing.
   */
  private volatile MicrophoneHandler microphoneHandler;

  /**
   * Length of the audio the ChordDetector analyses: 0.1 s, as on the desktop. One microphone frame
   * (about 1024 samples) is too short to tell the notes of a chord apart - in the synthetic
   * benchmark ({@code :base:pitchBenchmark}) it found 12 to 44 % of the chord notes, with this
   * window 80 to 100 %.
   */
  private static final int CHORD_WINDOW_SAMPLES = SAMPLE_RATE / 10;

  /** The last {@link #CHORD_WINDOW_SAMPLES} samples; used by the analysis thread only. */
  private final double[] chordHistory = new double[CHORD_WINDOW_SAMPLES];

  /**
   * Level (RMS, full scale = 1) below which a frame is treated as silence. In room noise the pitch
   * detectors now and then report a tone around 2 kHz with high confidence, which lit up the cells
   * of holes 8 to 10 while nobody played. On the test device these frames were below 0.008, a
   * harmonica played at the phone is at 0.02 to 0.3.
   */
  static final double NOISE_GATE_RMS = 0.01;

  /** Frames waiting for analysis; beyond this the oldest frame is dropped. */
  private static final int MAX_QUEUED_FRAMES = 8;

  /** How often capture is set up again after it failed, before giving up until the next open. */
  private static final int MAX_CAPTURE_RESTARTS = 3;

  private static final long CAPTURE_RESTART_DELAY_MS = 500;

  /** Guards {@link #executor} and {@link #processingExecutor}. */
  private final Object lifecycleLock = new Object();

  /** Runs the capture loop; null while the microphone is closed. */
  private ExecutorService executor;

  /** Runs the analysis of the captured frames; null while the microphone is closed. */
  private ExecutorService processingExecutor;

  /**
   * Starts capturing and analysing audio: one thread reads from the {@link AudioRecord} and queues
   * the frames, another one analyses them and passes the result to the handler.
   *
   * <p>A capture that is still running is stopped first, so calling this twice never leaves a
   * second recording behind.
   */
  @Override
  public void open() {
    synchronized (lifecycleLock) {
      closeLocked();

      // Bounded: if analysis falls behind, old frames are dropped instead of the display lagging
      // further and further behind the player.
      BlockingQueue<float[]> audioDataQueue = new ArrayBlockingQueue<>(MAX_QUEUED_FRAMES);

      executor = Executors.newSingleThreadExecutor(r -> new Thread(r, "mic-capture"));
      processingExecutor = Executors.newSingleThreadExecutor(r -> new Thread(r, "mic-analysis"));

      executor.execute(() -> captureLoop(audioDataQueue));
      processingExecutor.execute(() -> processingLoop(audioDataQueue));
    }
  }

  /**
   * Reads audio until the thread is interrupted. If the {@link AudioRecord} cannot be set up or
   * reports an error (for example after the audio server restarted), capture is set up again a few
   * times before giving up; it used to end silently until the app was paused and resumed.
   */
  private void captureLoop(BlockingQueue<float[]> audioDataQueue) {
    Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
    final float[] buffer = new float[BUFFER_SIZE / 4];
    int failures = 0;

    while (!Thread.currentThread().isInterrupted()) {
      AudioRecord audioRecord = createAudioRecord();
      try {
        if (audioRecord == null) {
          failures++;
        } else {
          audioRecord.startRecording();
          if (audioRecord.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
            LoggingUtils.logError("AudioRecord did not start recording");
            failures++;
          } else {
            while (!Thread.currentThread().isInterrupted()) {
              int samplesRead =
                  audioRecord.read(buffer, 0, buffer.length, AudioRecord.READ_BLOCKING);
              if (samplesRead > 0) {
                failures = 0;
                float[] dataCopy = new float[samplesRead];
                System.arraycopy(buffer, 0, dataCopy, 0, samplesRead);
                while (!audioDataQueue.offer(dataCopy)) {
                  audioDataQueue.poll(); // drop the oldest frame
                }
                feedChordTracker(dataCopy);
              } else if (samplesRead < 0) {
                LoggingUtils.logError("AudioRecord read error", String.valueOf(samplesRead));
                failures++;
                break;
              }
            }
          }
        }
      } catch (RuntimeException e) {
        LoggingUtils.logError("Audio capture failed", e);
        failures++;
      } finally {
        release(audioRecord);
      }

      if (Thread.currentThread().isInterrupted()) {
        break;
      }
      if (failures > MAX_CAPTURE_RESTARTS) {
        LoggingUtils.logError("Audio capture given up after repeated failures");
        break;
      }
      try {
        Thread.sleep(CAPTURE_RESTART_DELAY_MS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    LoggingUtils.logOperationCompleted("Audio recording thread");
  }

  /** Creates an initialized {@link AudioRecord}, or returns null if that is not possible. */
  @SuppressLint("MissingPermission")
  @Nullable
  private AudioRecord createAudioRecord() {
    AudioRecord audioRecord = null;
    try {
      // Twice the read size, so a delayed read does not immediately overrun the recorder.
      audioRecord =
          new AudioRecord(
              MediaRecorder.AudioSource.MIC,
              SAMPLE_RATE,
              AudioFormat.CHANNEL_IN_MONO,
              AudioFormat.ENCODING_PCM_FLOAT,
              BUFFER_SIZE * 2);
      if (audioRecord.getState() == AudioRecord.STATE_INITIALIZED) {
        return audioRecord;
      }
      LoggingUtils.logError("Failed to initialize AudioRecord");
    } catch (RuntimeException e) {
      LoggingUtils.logError("Failed to create AudioRecord", e);
    }
    release(audioRecord);
    return null;
  }

  private static void release(@Nullable AudioRecord audioRecord) {
    if (audioRecord == null) {
      return;
    }
    try {
      if (audioRecord.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) {
        audioRecord.stop();
      }
    } catch (RuntimeException e) {
      LoggingUtils.logError("Failed to stop AudioRecord", e);
    }
    audioRecord.release();
  }

  /**
   * Analyses the queued frames until the thread is interrupted. An exception from a detector or
   * from the handler is logged and the next frame is processed: uncaught, it ended the thread and
   * with it the whole app.
   */
  private void processingLoop(BlockingQueue<float[]> audioDataQueue) {
    Arrays.fill(chordHistory, 0); // no audio from before the microphone was closed
    while (!Thread.currentThread().isInterrupted()) {
      try {
        float[] audioFrame = audioDataQueue.take();
        processAudioData(audioFrame, audioFrame.length);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } catch (RuntimeException e) {
        LoggingUtils.logError("Audio frame could not be processed", e);
      }
    }
  }

  /**
   * Appends the frame to the history and returns the last {@link #CHORD_WINDOW_SAMPLES} samples,
   * oldest first. Until enough audio has arrived, the start of the window is silence.
   */
  private double[] chordWindow(double[] frame) {
    int n = Math.min(frame.length, CHORD_WINDOW_SAMPLES);
    System.arraycopy(chordHistory, n, chordHistory, 0, CHORD_WINDOW_SAMPLES - n);
    System.arraycopy(frame, frame.length - n, chordHistory, CHORD_WINDOW_SAMPLES - n, n);
    return chordHistory.clone();
  }

  /**
   * Stops capturing and analysing audio. The loops are interrupted; the capture thread stops and
   * releases its {@link AudioRecord} when it ends.
   */
  @Override
  public void close() {
    synchronized (lifecycleLock) {
      closeLocked();
    }
  }

  private void closeLocked() {
    // shutdownNow() interrupts the recording and processing loops. shutdown() alone let them run
    // on: every close()/open() (e.g. on each algorithm or confidence selection) left another
    // AudioRecord recording, and all of them kept feeding the handler and the chord tracker.
    if (executor != null) {
      executor.shutdownNow();
      executor = null;
    }
    if (processingExecutor != null) {
      processingExecutor.shutdownNow();
      processingExecutor = null;
    }
  }

  /**
   * Returns an array of supported microphone device names.
   *
   * <p>In the Android implementation, this method returns an empty array as microphone selection is
   * typically handled by the Android system rather than the application. The default microphone is
   * used for audio capture.
   *
   * <p>This method is primarily implemented to satisfy the interface contract defined in the {@link
   * Microphone} interface.
   *
   * @return an empty array of strings, as microphone selection is not supported in the Android
   *     implementation
   */
  @Override
  @NonNull
  public String[] getSupportedMicrophones() {
    return new String[0];
  }

  /**
   * Sets the handler for microphone data processing.
   *
   * <p>This method assigns a {@link MicrophoneHandler} instance that will receive and process the
   * audio data captured by the microphone. The handler is responsible for managing the detected
   * pitch (frequency) and amplitude (RMS) values.
   *
   * <p>The handler is stored as a volatile field to ensure thread safety and visibility across
   * different threads involved in audio processing.
   *
   * @param microphoneHandler the handler instance that will receive microphone data, or null to
   *     remove the current handler
   */
  @Override
  public void setMicrophoneHandler(@Nullable MicrophoneHandler microphoneHandler) {
    this.microphoneHandler = microphoneHandler;
  }

  /**
   * Returns the name of the currently selected microphone device.
   *
   * <p>In the Android implementation, this method returns an empty string as microphone selection
   * is typically handled by the Android system rather than the application. The default microphone
   * is used for audio capture.
   *
   * <p>This method is primarily implemented to satisfy the interface contract defined in the {@link
   * Microphone} interface.
   *
   * @return an empty string, as microphone naming is not supported in the Android implementation
   */
  @Override
  @NonNull
  public String getName() {
    return "";
  }

  /**
   * Sets the microphone device by index.
   *
   * <p>In the Android implementation, this method has no effect as microphone selection is
   * typically handled by the Android system rather than the application. The default microphone is
   * used for audio capture regardless of the provided index.
   *
   * <p>This method is primarily implemented to satisfy the interface contract defined in the {@link
   * Microphone} interface.
   *
   * @param microphoneIndex the index of the microphone to select (ignored in Android
   *     implementation)
   */
  @Override
  public void setName(int microphoneIndex) {
    // Not needed on Android
  }

  /** Applies chord engine changes off the caller's thread, one after the other. */
  private final ExecutorService chordEngineLoader =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "chord-engine-loader");
            t.setDaemon(true);
            return t;
          });

  private volatile int requestedChordEngine = 0;
  private volatile Harmonica requestedHarmonica;

  /**
   * Selects the chord engine. Basic Pitch is loaded in the background and only while chords are
   * shown: loading reads the model and creates the ONNX session, which used to happen on the main
   * thread during app start, and also when the chord display was off.
   */
  @Override
  public void setChordEngine(int engineIndex, @NonNull Harmonica harmonica) {
    requestedChordEngine = engineIndex;
    requestedHarmonica = harmonica;
    chordEngineLoader.execute(this::applyChordEngine);
  }

  @Override
  public void setChordDetectionEnabled(boolean enabled) {
    super.setChordDetectionEnabled(enabled);
    chordEngineLoader.execute(this::applyChordEngine);
  }

  private void applyChordEngine() {
    LoggingContext.setComponent("MicrophoneAndroid");
    try {
      Harmonica harmonica = requestedHarmonica;
      if (requestedChordEngine != 1 || !isChordDetectionEnabled() || harmonica == null) {
        replaceChordTracker(null);
        return;
      }
      MultiPitchChordTracker current = chordTracker.get();
      if (current != null) {
        // Same engine, new key/tuning: keep the loaded ONNX session.
        current.setHarmonica(harmonica);
        return;
      }
      MultiPitchEngine engine = MultiPitchEngine.createBasicPitch(harmonica);
      if (engine.selectedEngine() != MultiPitchEngine.Engine.BASIC_PITCH) {
        engine.close();
        LoggingUtils.logWarning(
            "Basic Pitch unavailable", "keeping the per-buffer ChordDetector for chord detection");
        replaceChordTracker(null);
        return;
      }
      replaceChordTracker(
          new MultiPitchChordTracker(
              engine,
              SAMPLE_RATE,
              MULTI_PITCH_WINDOW_SECONDS,
              MULTI_PITCH_HOP_SECONDS,
              MULTI_PITCH_MAX_AGE_SECONDS));
      LoggingUtils.logDebug("Basic Pitch chord detection enabled");
    } catch (RuntimeException e) {
      LoggingUtils.logError("Chord engine could not be applied", e);
    }
  }

  private void replaceChordTracker(MultiPitchChordTracker tracker) {
    MultiPitchChordTracker previous = chordTracker.getAndSet(tracker);
    if (previous != null) {
      previous.close();
    }
  }

  /**
   * Feeds a captured buffer to the Basic Pitch tracker, if active. Called from the recording
   * thread, so the tracker sees the raw signal in order; silence is fed too, so a result ages out
   * when playing stops.
   */
  private void feedChordTracker(float[] frame) {
    MultiPitchChordTracker tracker = isChordDetectionEnabled() ? chordTracker.get() : null;
    if (tracker == null) {
      return;
    }
    double[] data = new double[frame.length];
    for (int i = 0; i < frame.length; i++) {
      data[i] = frame[i];
    }
    tracker.accept(data, data.length);
  }

  /**
   * Processes the raw audio data from the microphone buffer to detect pitch and calculate RMS.
   *
   * <p>This method takes a buffer of raw audio data and the number of bytes read from the buffer,
   * converts it to a double array, and then uses a pitch detection algorithm to estimate the
   * fundamental frequency (pitch) and confidence level of the detected pitch. It also calculates
   * the Root Mean Square (RMS) of the audio data.
   *
   * <p>The specific pitch detection algorithm used (YIN or MPM) is determined by the result of
   * {@link #getAlgorithm()}.
   *
   * <p>If the confidence level is below a threshold specified by {@link #confidence}, the detected
   * pitch is discarded (set to -1).
   *
   * <p>Finally, if a {@link #microphoneHandler} is set, it will be called with the detected pitch
   * and the calculated RMS.
   *
   * @param buffer The raw audio data buffer.
   * @param bytesRead The number of bytes read from the buffer.
   */
  private void processAudioData(float[] buffer, int bytesRead) {
    double[] audioData = new double[bytesRead];
    for (int i = 0; i < bytesRead; i++) {
      audioData[i] = buffer[i];
    }
    double conf = 0;
    double pitch = -1;
    PitchDetector.PitchDetectionResult result;
    ChordDetectionResult chordResult;

    double rms = PitchDetector.calcRMS(audioData);
    boolean silent = rms < NOISE_GATE_RMS;

    // Only perform chord detection if it's enabled
    MultiPitchChordTracker tracker = isChordDetectionEnabled() ? chordTracker.get() : null;
    if (tracker != null) {
      // Latest Basic Pitch result (already thresholded by its post-processor).
      chordResult = tracker.latest();
    } else if (isChordDetectionEnabled()) {
      // The window is always updated, so it holds the audio in order.
      double[] window = chordWindow(audioData);
      chordResult =
          silent
              ? new ChordDetectionResult(List.of(), 0.0)
              : PitchDetector.detectChord(window, SAMPLE_RATE);
    } else {
      // Create an empty chord detection result when chord detection is disabled
      chordResult = new ChordDetectionResult(List.of(), 0.0);
    }
    // Use the utility class for pitch detection, passing the SAMPLE_RATE as a parameter
    if (silent) {
      // Noise gate: no pitch from a frame that is practically silent.
      pitch = -1;
    } else if ("YIN".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchYIN(audioData, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    } else if ("MPM".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchMPM(audioData, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    } else if ("HYBRID".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchHybrid(audioData, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    }

    if (conf < confidence) pitch = -1;

    // Apply the chord confidence threshold to the ChordDetector's result
    if (tracker == null && chordResult.confidence() < chordConfidence)
      chordResult = new ChordDetectionResult(List.of(), 0.0);

    if (microphoneHandler != null) {
      microphoneHandler.handle(pitch, rms, chordResult); // frequency, RMS
    }
  }
}
