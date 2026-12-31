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
package de.schliweb.bluesharpbendingapp.model.microphone.desktop;

import de.schliweb.bluesharpbendingapp.model.harmonica.Harmonica;
import de.schliweb.bluesharpbendingapp.model.microphone.AbstractMicrophone;
import de.schliweb.bluesharpbendingapp.model.microphone.AudioSignalFilter;
import de.schliweb.bluesharpbendingapp.model.microphone.MicrophoneHandler;
import de.schliweb.bluesharpbendingapp.utils.*;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchChordTracker;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.MultiPitchEngine;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import javax.sound.sampled.*;
import javax.sound.sampled.Mixer.Info;

/**
 * The {@code MicrophoneDesktop} class implements the {@code Microphone} interface and represents a
 * desktop-specific microphone system for audio data recording and processing. It provides
 * functionalities to handle audio input, manage audio format configurations, perform
 * algorithm-based pitch detection, and delegate processed data to a handler.
 *
 * <p>This class interacts with audio hardware and uses multi-threading for efficient data
 * processing. It also allows selecting different microphones and algorithms, ensuring flexibility
 * in audio applications.
 */
public class MicrophoneDesktop extends AbstractMicrophone {

  /**
   * Represents the audio sample rate used by the application. The sample rate determines the number
   * of audio samples captured or processed per second. A higher sample rate results in better audio
   * fidelity but requires more processing power and storage. In this case, the sample rate is set
   * to 48,000 samples per second, which is a common rate for high-quality audio.
   */
  private static final int SAMPLE_RATE = 44100;

  /**
   * Represents the number of bits used per audio sample in the audio processing system. This value
   * defines the resolution of the audio samples, impacting the audio quality and dynamic range. A
   * higher value generally represents better audio quality.
   */
  private static final int BITS_PER_SAMPLE = 16;

  /**
   * Represents the number of bytes used to store a single audio sample. This value is calculated by
   * dividing the number of bits per sample (BITS_PER_SAMPLE) by 8. It is commonly used in audio
   * processing to determine the size of buffers and manage sample-related computations.
   */
  private static final int BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8;

  /**
   * Dynamically calculated buffer size for audio processing. Ensures a minimum buffer duration of
   * 0.1 seconds based on the sample rate and bytes per sample, or falls back to 8192 bytes if it
   * meets minimum requirements.
   */
  protected static final int BUFFER_SIZE =
      Math.max(
          ((int) (SAMPLE_RATE * 0.1)) * BYTES_PER_SAMPLE, // For 0.1 seconds
          8192 // Fallback value
          );

  /**
   * A reusable buffer for storing normalized audio sample data. The array is sized proportionally
   * to the audio buffer size and the number of bytes per sample, ensuring efficient reuse during
   * audio processing tasks. This reduces the overhead of creating new buffers for each audio
   * operation.
   */
  private final double[] reusableAudioData = new double[BUFFER_SIZE / BYTES_PER_SAMPLE];

  /**
   * Number of most recent samples of each frame used for single-note detection (about 46 ms). The
   * pitch benchmark (:base:pitchBenchmark) shows this window measures vibrato about four times and
   * YIN bends about three times more precisely than the full 0.1 s frame, while still holding two
   * periods of the lowest harp note (LLE, 82 Hz). 1024 samples already miss the lowest notes.
   */
  static final int PITCH_WINDOW_SAMPLES = 2048;

  /**
   * Audio signal filter providing high-pass filtering, noise gate, and noise reduction for the
   * desktop microphone. This compensates for the lack of automatic audio preprocessing (AGC, noise
   * suppression) that Android provides via its AudioSource.MIC API.
   */
  private final AudioSignalFilter audioSignalFilter = new AudioSignalFilter();

  /**
   * Represents a thread-safe queue for storing audio data captured from the microphone. This queue
   * is used to manage audio data buffers in a producer-consumer pattern, where audio data is
   * produced (captured) by the microphone and consumed (processed) by a separate thread.
   *
   * <p>The implementation uses a {@code BlockingQueue} to ensure thread safety and to provide
   * blocking operations for adding or retrieving audio data. This helps in synchronizing the data
   * flow between audio capturing and processing components of the application.
   */
  protected BlockingQueue<byte[]> audioDataQueue;

  /**
   * The {@code processingExecutor} is an {@link ExecutorService} instance responsible for managing
   * and executing asynchronous tasks related to audio data processing within the {@code
   * MicrophoneDesktop} class.
   *
   * <p>This executor handles audio processing workloads off the main thread, ensuring that
   * computationally heavy operations, such as audio format conversions and pitch detection, do not
   * block the application's primary flow. Tasks submitted to this executor may include processing
   * raw audio buffers, converting audio data, and performing algorithmic analysis like pitch
   * detection.
   *
   * <p>Proper lifecycle management of this executor is critical. It should be shut down during the
   * cleanup process to prevent resource leaks or lingering background tasks.
   */
  protected ExecutorService processingExecutor;

  /**
   * The {@code ExecutorService} instance used to manage and execute asynchronous tasks in a
   * multi-threaded environment. This service provides a flexible mechanism for handling concurrent
   * operations, allowing the scheduling, execution, and monitoring of runnable and callable tasks.
   * It facilitates efficient thread pool management and improves responsiveness in the
   * application's audio processing and related activities.
   */
  protected ExecutorService executorService;

  /**
   * Represents the current assigned handler for the microphone operations. The microphone handler
   * processes audio data, including receiving pitch (frequency) and volume information. This
   * variable is marked as `volatile` to ensure thread-safe access and updates, as it may be
   * modified or accessed by multiple threads during audio processing.
   *
   * <p>Used for delegating audio processing results (e.g., frequency and volume calculations) to
   * the handler implementation for further handling or display in the application.
   */
  private final AtomicReference<MicrophoneHandler> microphoneHandler = new AtomicReference<>();

  /** The line currently recording, closed by {@link #close()} to end a blocked read. */
  private volatile TargetDataLine activeLine;

  /** Basic Pitch analysis window, hop and result lifetime (see {@link MultiPitchChordTracker}). */
  private static final double MULTI_PITCH_WINDOW_SECONDS = 1.0;

  private static final double MULTI_PITCH_HOP_SECONDS = 0.4;
  private static final double MULTI_PITCH_MAX_AGE_SECONDS = 0.6;

  /**
   * The Basic Pitch chord tracker, or {@code null} when the established per-buffer ChordDetector is
   * used (the default). Survives closing and reopening the microphone.
   */
  private final AtomicReference<MultiPitchChordTracker> chordTracker = new AtomicReference<>();

  @Override
  public void setChordEngine(int engineIndex, Harmonica harmonica) {
    LoggingContext.setComponent("MicrophoneDesktop");
    if (engineIndex != 1) {
      replaceChordTracker(null);
      return;
    }
    MultiPitchChordTracker current = chordTracker.get();
    if (current != null) {
      // Same engine, new key/tuning: keep the loaded model.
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
  }

  /**
   * Feeds a captured frame to the Basic Pitch tracker, if active. Called from the capture thread
   * with full frames only: the 50 % overlap frames of the pitch path would feed every sample twice
   * and out of order. The tracker gets the raw signal (no high-pass or noise reduction), which is
   * what Basic Pitch was trained on. Silence is fed as well, so a result ages out when playing
   * stops.
   */
  private void feedChordTracker(byte[] frame, int bytesRead) {
    MultiPitchChordTracker tracker = isChordDetectionEnabled() ? chordTracker.get() : null;
    if (tracker == null) {
      return;
    }
    int samples = bytesRead / BYTES_PER_SAMPLE;
    double[] data = new double[samples];
    for (int i = 0; i < samples; i++) {
      data[i] = (frame[2 * i] << 8 | (frame[2 * i + 1] & 0xFF)) / 32768.0;
    }
    tracker.accept(data, samples);
  }

  private void replaceChordTracker(MultiPitchChordTracker tracker) {
    MultiPitchChordTracker previous = chordTracker.getAndSet(tracker);
    if (previous != null) {
      previous.close();
    }
  }

  /**
   * The name of the microphone instance. This variable represents the user-friendly identifier for
   * the currently selected microphone device. It is used for display purposes and to differentiate
   * between multiple microphone configurations or options.
   */
  private String name;

  /**
   * Retrieves the audio format configuration used by the application. The audio format is specified
   * with a sample rate, bit depth, channel count, and endianness, which are required for capturing
   * or processing audio data.
   *
   * @return an {@code AudioFormat} instance representing the format configuration with predefined
   *     SAMPLE_RATE, BITS_PER_SAMPLE, 1 channel, signed audio, and big-endian byte order.
   */
  public static AudioFormat getAudioFormat() {
    return new AudioFormat(SAMPLE_RATE, BITS_PER_SAMPLE, 1, true, true);
  }

  /**
   * Closes the resources utilized by the microphone implementation. This method ensures proper
   * cleanup by shutting down any executors used for audio processing or related tasks. It is
   * recommended to invoke this method when the microphone is no longer needed to prevent resource
   * leaks.
   */
  @Override
  public void close() {
    // shutdownNow() interrupts the recording and processing loops. shutdown() alone let them run
    // on: every close()/open() (e.g. on each algorithm or confidence selection) left another line
    // recording, and all of them kept feeding the handler and the chord tracker.
    if (executorService != null) {
      executorService.shutdownNow();
    }
    // An interrupt does not wake a blocked TargetDataLine.read(); stopping and closing the line
    // does, so the recording thread really ends.
    TargetDataLine line = activeLine;
    activeLine = null;
    if (line != null) {
      line.stop();
      line.close();
    }
    if (processingExecutor != null) {
      processingExecutor.shutdownNow();
    }
  }

  /**
   * Sets the microphone handler that will receive and process audio data. The handler is
   * responsible for handling frequency and volume information detected by the microphone. This
   * method uses an AtomicReference to ensure thread-safe updates to the handler reference.
   *
   * @param microphoneHandler the handler implementation that will process audio data
   */
  @Override
  public void setMicrophoneHandler(MicrophoneHandler microphoneHandler) {
    this.microphoneHandler.set(microphoneHandler);
  }

  /**
   * Retrieves the name of the currently selected microphone. This name is a user-friendly
   * identifier that represents the audio input device currently in use by the application.
   *
   * @return the name of the currently selected microphone, or null if no microphone is selected
   */
  @Override
  public String getName() {
    return name;
  }

  /**
   * Sets the name of the microphone based on the provided index. This method retrieves the name of
   * the microphone at the specified index from the list of supported microphones and assigns it to
   * the current instance. If the index is out of bounds, an error is logged.
   *
   * @param microphoneIndex the index of the microphone in the list of supported microphones
   */
  @Override
  public void setName(int microphoneIndex) {
    try {
      name = getSupportedMicrophones()[microphoneIndex];
    } catch (ArrayIndexOutOfBoundsException exception) {
      LoggingContext.setComponent("MicrophoneDesktop");
      LoggingUtils.logError("Error setting microphone name", exception);
    }
  }

  /**
   * Retrieves an array of names for all supported microphones available on the system. This method
   * scans the audio system for available mixers that support the required audio format and can be
   * used as input devices. It tests each mixer by attempting to open and close a target data line,
   * ensuring that the microphone is actually available for use.
   *
   * @return an array of strings containing the names of all supported microphones
   */
  @Override
  public String[] getSupportedMicrophones() {
    Info[] mixerInfos = AudioSystem.getMixerInfo();
    ArrayList<String> microphones = new ArrayList<>();
    DataLine.Info dataLineInfo = new DataLine.Info(TargetDataLine.class, getAudioFormat());
    for (Info mixerInfo : mixerInfos) {
      Mixer mixer = AudioSystem.getMixer(mixerInfo);
      if (mixer.isLineSupported(dataLineInfo)) {
        LoggingContext.setComponent("MicrophoneDesktop");
        LoggingUtils.logDebug("Mixer.getLineInfo()", mixer.getLineInfo().toString());
        if (opens(mixer, dataLineInfo)) {
          microphones.add(mixer.getMixerInfo().getName());
        }
      }
    }
    return microphones.toArray(String[]::new);
  }

  /** How long a device may take to open, in milliseconds, before it counts as not usable. */
  static final long PATIENCE = 1500;

  /** The trials that have not come back, by the name of the device. */
  private final Map<String, java.util.concurrent.Future<Boolean>> trials =
      new java.util.concurrent.ConcurrentHashMap<>();

  /**
   * Tells whether a line of the device opens. A device can take for ever to open (a sound card
   * whose other end does not answer), and this is asked from the interface, so the trial runs in a
   * thread of its own and is waited for only so long. A trial that has not come back is not made
   * again.
   */
  private boolean opens(Mixer mixer, DataLine.Info dataLineInfo) {
    String device = mixer.getMixerInfo().getName();
    java.util.concurrent.Future<Boolean> trial = trials.get(device);
    if (trial == null) {
      java.util.concurrent.FutureTask<Boolean> task =
          new java.util.concurrent.FutureTask<>(() -> open(mixer, dataLineInfo));
      Thread thread = new Thread(task, "MicrophoneTrial");
      thread.setDaemon(true);
      thread.start();
      trial = task;
      trials.put(device, trial);
    }
    try {
      boolean opens = trial.get(PATIENCE, java.util.concurrent.TimeUnit.MILLISECONDS);
      trials.remove(device);
      return opens;
    } catch (java.util.concurrent.TimeoutException e) {
      LoggingContext.setComponent("MicrophoneDesktop");
      LoggingUtils.logError("Microphone does not open in time", device);
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    } catch (java.util.concurrent.ExecutionException e) {
      trials.remove(device);
      LoggingContext.setComponent("MicrophoneDesktop");
      LoggingUtils.logError("No supported microphone", String.valueOf(e.getCause()));
      return false;
    }
  }

  /** Opens and closes a line of the device; overridden in tests. */
  boolean open(Mixer mixer, DataLine.Info dataLineInfo) {
    try {
      TargetDataLine targetDataLine = (TargetDataLine) mixer.getLine(dataLineInfo);
      targetDataLine.open();
      targetDataLine.close();
      return true;
    } catch (LineUnavailableException e) {
      LoggingContext.setComponent("MicrophoneDesktop");
      LoggingUtils.logError("No supported microphone", e.getMessage());
      return false;
    }
  }

  /**
   * Retrieves a TargetDataLine instance corresponding to the specified mixer name. This method
   * iterates through available mixers, checking if they support the required audio format
   * configuration. If a mixer with the specified name is found and is compatible, its
   * TargetDataLine is obtained.
   *
   * @param name the name of the mixer for which the TargetDataLine is to be retrieved
   * @return a TargetDataLine instance if a matching mixer is found, or null if no such mixer is
   *     available
   */
  private TargetDataLine getTargetDataLine(String name) {
    TargetDataLine targetDataLine = null;
    Info[] mixerInfos = AudioSystem.getMixerInfo();
    DataLine.Info dataLineInfo = new DataLine.Info(TargetDataLine.class, getAudioFormat());

    for (Info mixerInfo : mixerInfos) {
      Mixer mixer = AudioSystem.getMixer(mixerInfo);
      if (mixer.isLineSupported(dataLineInfo) && mixer.getMixerInfo().getName().equals(name)) {
        try {
          targetDataLine = (TargetDataLine) mixer.getLine(dataLineInfo);
        } catch (LineUnavailableException e) {
          LoggingContext.setComponent("MicrophoneDesktop");
          LoggingUtils.logError("Error getting target data line", e);
        }
      }
    }
    if (targetDataLine == null) {
      LoggingContext.setComponent("MicrophoneDesktop");
      LoggingUtils.logError("No matching mixer found for name", name);
    }
    return targetDataLine;
  }

  /**
   * Opens and initializes the microphone for capturing and processing audio data. This method sets
   * up necessary resources, including thread pools and queues, to enable efficient audio data
   * acquisition and processing.
   *
   * <p>Specifically, this method performs the following: - Initializes a {@link BlockingQueue} for
   * audio data buffering. - Configures and starts a separate thread for capturing audio data from a
   * {@link TargetDataLine}. - Sets up a configurable thread pool for processing audio data. -
   * Ensures each thread operates independently and does not block JVM shutdown.
   *
   * <p>Key functionalities: 1. Captures audio data in chunks from the system microphone using the
   * specified audio format configuration. 2. Buffers audio data into a thread-safe {@code
   * BlockingQueue} for concurrent access. 3. Uses parallel threads to process audio frames by
   * analyzing and extracting properties like pitch and RMS (Root Mean Square).
   *
   * <p>Note: - This method ensures that resources are properly handled in multi-threaded
   * environments by utilizing daemon threads and interrupt handling mechanisms. - It is recommended
   * to invoke {@link #close()} to release resources when the microphone is no longer required.
   *
   * <p>Exceptions: - Handles {@link LineUnavailableException} if the target microphone is not
   * available or cannot be accessed. - Properly logs any errors or interruptions of the threads for
   * debugging purposes.
   *
   * <p>Logging: - Logs errors related to opening the microphone or interruptions during processing.
   * - Logs informational messages about thread interruptions when processing threads stop.
   */
  @Override
  public void open() {
    audioSignalFilter.reset();
    initializeExecutors();

    startAudioProcessingThread();

    startAudioRecordingThread();
  }

  /**
   * Initializes the executors used for audio data processing. This includes: - A thread-safe
   * blocking queue to store audio data. - A processing executor with a fixed thread pool size
   * determined by the number of available processors. - A single-threaded executor service for
   * audio processing with a custom thread configuration.
   *
   * <p>The single-threaded executor creates threads with the following custom settings: - The
   * thread is named "AudioProcessingThread". - The thread is set as a daemon to prevent it from
   * blocking the JVM shutdown.
   */
  private void initializeExecutors() {
    audioDataQueue = new LinkedBlockingQueue<>();
    processingExecutor = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors());

    executorService =
        Executors.newSingleThreadExecutor(
            r -> {
              Thread thread = new Thread(r, "AudioProcessingThread");
              thread.setDaemon(true); // Prevents the thread from blocking JVM shutdown
              return thread;
            });
  }

  /**
   * Initializes and starts a dedicated thread for audio data processing. This thread continuously
   * takes audio frames from the audio data queue and processes them until it is interrupted. The
   * audio processing logic involves retrieving the audio data from the queue and invoking the
   * processAudioData method. If the thread is interrupted, it properly handles the interruption and
   * exits gracefully.
   */
  private void startAudioProcessingThread() {
    processingExecutor.execute(
        () -> {
          while (!Thread.currentThread().isInterrupted()) {
            try {
              byte[] audioFrame = audioDataQueue.take();
              processAudioData(audioFrame, audioFrame.length);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              LoggingContext.setComponent("MicrophoneDesktop");
              LoggingUtils.logDebug("Processing thread interrupted");
            }
          }
        });
  }

  /**
   * Starts a thread to handle audio recording using a {@link TargetDataLine} and continuously reads
   * audio data into a buffer. The audio data is then queued for further processing. This method
   * leverages an {@link ExecutorService} to execute the recording logic in a separate thread.
   *
   * <p>The method opens the audio line, starts audio capture, and reads data into a buffer until
   * the thread is interrupted. Captured audio data is copied into a new byte array and offered to a
   * concurrent queue for further processing.
   *
   * <p>If the audio line is unavailable or cannot be opened, an error is logged.
   *
   * <p>Preconditions: - The {@link #getTargetDataLine(String)} method should provide a valid {@link
   * TargetDataLine} instance or return null. - Thread interruptions during execution will close the
   * audio line gracefully.
   *
   * <p>Exceptions: - Handles {@link LineUnavailableException} if the audio line cannot be opened
   * and logs the error.
   *
   * <p>Thread-safety: - This method utilizes a threading model via an {@link ExecutorService} for
   * asynchronous execution.
   */
  private void startAudioRecordingThread() {
    executorService.execute(
        () -> {
          try {
            TargetDataLine line = getTargetDataLine(name);
            if (line != null) {
              line.open(getAudioFormat());
              line.start();
              activeLine = line;

              byte[] buffer = new byte[BUFFER_SIZE];
              byte[] overlapBuffer = new byte[BUFFER_SIZE];
              int overlapSize = BUFFER_SIZE / 2;
              boolean hasOverlap = false;

              // Also stop when the line was closed by close(): a blocked read() swallows the
              // interrupt (Java Sound catches the InterruptedException and clears the flag).
              while (!Thread.currentThread().isInterrupted() && line.isOpen()) {
                int bytesRead = line.read(buffer, 0, BUFFER_SIZE);
                if (bytesRead > 0) {
                  byte[] dataCopy = new byte[bytesRead];
                  System.arraycopy(buffer, 0, dataCopy, 0, bytesRead);

                  // A frame that overlaps the last one and this one by half, for a result every
                  // twentieth of a second. It ends before this frame ends, so it goes first: the
                  // results have to come in the order of the sound.
                  if (hasOverlap && bytesRead >= overlapSize) {
                    byte[] overlapFrame = new byte[BUFFER_SIZE];
                    System.arraycopy(overlapBuffer, overlapSize, overlapFrame, 0, overlapSize);
                    System.arraycopy(
                        buffer, 0, overlapFrame, overlapSize, Math.min(overlapSize, bytesRead));
                    audioDataQueue.offer(overlapFrame);
                  }
                  audioDataQueue.offer(dataCopy);
                  feedChordTracker(dataCopy, bytesRead);

                  System.arraycopy(buffer, 0, overlapBuffer, 0, bytesRead);
                  hasOverlap = true;
                }
              }
              line.close();
            }
          } catch (LineUnavailableException e) {
            LoggingContext.setComponent("MicrophoneDesktop");
            LoggingUtils.logError("Error opening microphone", e);
          }
        });
  }

  /**
   * Converts raw audio data from bytes into normalized double values in the range [-1.0, 1.0]. The
   * method reads the specified number of bytes and processes them into audio samples, adjusting for
   * the appropriate bit depth and endianness, and stores the resulting samples in a reusable audio
   * data array.
   *
   * @param buffer the byte array containing raw audio data
   * @param bytesRead the number of bytes read from the buffer that need to be converted
   * @return an array of doubles containing the normalized audio data
   */
  private double[] convertToDouble(byte[] buffer, int bytesRead) {
    int samples = bytesRead / BYTES_PER_SAMPLE;
    for (int i = 0; i < samples; i++) {
      reusableAudioData[i] =
          (buffer[2 * i] << 8 | (buffer[2 * i + 1] & 0xFF))
              / 32768.0; // Normalize to range [-1.0, 1.0]
    }
    return reusableAudioData;
  }

  /**
   * Processes the given audio data buffer to detect the pitch and calculate the RMS (Root Mean
   * Square). It uses the selected pitch detection algorithm (YIN, MPM, FFT) and sends the frequency
   * and amplitude data to the microphone handler.
   *
   * @param buffer the audio buffer containing raw audio data
   * @param bytesRead the number of bytes read from the buffer
   */
  protected void processAudioData(byte[] buffer, int bytesRead) {
    double[] audioData = convertToDouble(buffer, bytesRead);

    // Apply high-pass filter to remove low-frequency noise (mains hum, fan noise)
    audioSignalFilter.applyHighPassFilter(audioData);

    // The optional Basic Pitch tracker is fed by the capture thread (see feedChordTracker); here
    // only its latest result is used.
    MultiPitchChordTracker tracker = isChordDetectionEnabled() ? chordTracker.get() : null;

    // Calculate RMS after filtering
    double rms = PitchDetector.calcRMS(audioData);

    // Apply noise gate: skip pitch detection for frames below threshold
    if (audioSignalFilter.isBelowNoiseGate(rms)) {
      if (microphoneHandler.get() != null) {
        microphoneHandler.get().handle(-1, rms, new ChordDetectionResult(List.of(), 0.0));
      }
      return;
    }

    double pitch = -1;
    double conf = 0;
    PitchDetector.PitchDetectionResult result;
    ChordDetectionResult chordResult;

    // Only perform chord detection if it's enabled
    if (tracker != null) {
      // Latest Basic Pitch result (already thresholded by its post-processor).
      chordResult = tracker.latest();
    } else if (isChordDetectionEnabled()) {
      chordResult = PitchDetector.detectChord(audioData, SAMPLE_RATE);
    } else {
      // Create an empty chord detection result when chord detection is disabled
      chordResult = new ChordDetectionResult(List.of(), 0.0);
    }

    // Single-note detection uses only the most recent PITCH_WINDOW_SAMPLES of the frame: a shorter
    // window averages less over pitch changes (vibrato, bends) and is closer to "now". The chord
    // path keeps the full frame, since the ChordDetector needs its frequency resolution.
    int sampleCount = Math.min(bytesRead / BYTES_PER_SAMPLE, audioData.length);
    double[] pitchFrame =
        Arrays.copyOfRange(audioData, Math.max(0, sampleCount - PITCH_WINDOW_SAMPLES), sampleCount);

    // Use the utility class for pitch detection, passing the SAMPLE_RATE as a parameter
    if ("YIN".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchYIN(pitchFrame, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    } else if ("MPM".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchMPM(pitchFrame, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    } else if ("HYBRID".equals(getAlgorithm())) {
      result = PitchDetector.detectPitchHybrid(pitchFrame, SAMPLE_RATE);
      pitch = result.pitch();
      conf = result.confidence();
    }
    if (conf < confidence) pitch = -1;

    // Apply the chord confidence threshold to the ChordDetector's result
    if (tracker == null && chordResult.confidence() < chordConfidence)
      chordResult = new ChordDetectionResult(List.of(), 0.0);

    if (microphoneHandler.get() != null) {
      microphoneHandler.get().handle(pitch, rms, chordResult);
    }
  }
}
