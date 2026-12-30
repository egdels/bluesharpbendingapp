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
package de.schliweb.bluesharpbendingapp.controller;

import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.model.microphone.AbstractMicrophone;
import de.schliweb.bluesharpbendingapp.model.microphone.Microphone;
import de.schliweb.bluesharpbendingapp.model.microphone.MicrophoneHandler;
import de.schliweb.bluesharpbendingapp.service.ModelStorageService;
import de.schliweb.bluesharpbendingapp.utils.ChordDetectionResult;
import de.schliweb.bluesharpbendingapp.utils.LoggingContext;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;

/**
 * The MicrophoneController class handles all microphone-related functionality. It manages
 * microphone settings, input processing, and updates to the microphone settings view.
 */
public class MicrophoneController implements MicrophoneHandler, MicrophoneSettingsViewHandler {

  private final MainModel model;
  private final ModelStorageService modelStorageService;
  private final MainWindow window;
  private final Microphone microphone;
  private final HarpFrequencyHandler harpFrequencyHandler;
  private final TrainingFrequencyHandler trainingFrequencyHandler;
  private final FrequencySmoother frequencySmoother = new FrequencySmoother();

  /** Whether the microphone was opened through this controller and not closed since. */
  private volatile boolean opened = false;

  /**
   * Constructs a new MicrophoneController with the specified dependencies.
   *
   * @param model The MainModel containing application state
   * @param modelStorageService The service for storing model data
   * @param window The main application window
   * @param microphone The microphone instance to control
   * @param harpFrequencyHandler The handler for harp frequency updates
   * @param trainingFrequencyHandler The handler for training frequency updates
   */
  public MicrophoneController(
      MainModel model,
      ModelStorageService modelStorageService,
      MainWindow window,
      Microphone microphone,
      HarpFrequencyHandler harpFrequencyHandler,
      TrainingFrequencyHandler trainingFrequencyHandler) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logInitializing("MicrophoneController");

    this.model = model;
    this.modelStorageService = modelStorageService;
    this.window = window;
    this.microphone = microphone;
    this.harpFrequencyHandler = harpFrequencyHandler;
    this.trainingFrequencyHandler = trainingFrequencyHandler;

    LoggingUtils.logDebug("Configuring microphone with stored settings");
    microphone.setAlgorithm(model.getStoredAlgorithmIndex());
    microphone.setName(model.getStoredMicrophoneIndex());
    microphone.setConfidence(model.getStoredConfidenceIndex());
    microphone.setChordConfidence(model.getStoredChordConfidenceIndex());

    // Set chord detection enabled based on the "Show Chords" setting
    // If showChordIndex is 1, chord display is enabled
    microphone.setChordDetectionEnabled(model.getSelectedShowChordIndex() == 1);
    LoggingUtils.logDebug(
        "Chord detection "
            + (model.getSelectedShowChordIndex() == 1 ? "enabled" : "disabled")
            + " based on Show Chords setting: "
            + model.getSelectedShowChordIndex());

    applyChordEngine();

    LoggingUtils.logDebug("Registering microphone handler");
    microphone.setMicrophoneHandler(this);

    LoggingUtils.logInitialized("MicrophoneController");
  }

  /** Opens the microphone for audio input. */
  public void open() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Microphone opening");
    opened = true;
    microphone.open();
    LoggingUtils.logOperationCompleted("Microphone opening");
  }

  /** Closes the microphone to release resources. */
  public void close() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Microphone closing");
    opened = false;
    microphone.close();
    LoggingUtils.logOperationCompleted("Microphone closing");
  }

  @Override
  public void handleAlgorithmSelection(int algorithmIndex) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logUserAction("Algorithm selection", "algorithmIndex=" + algorithmIndex);

    LoggingUtils.logDebug("Updating stored algorithm index in the model");
    this.model.setStoredAlgorithmIndex(algorithmIndex);
    this.model.setSelectedAlgorithmIndex(algorithmIndex);

    // Restart only a running microphone: a selection made while it is closed (app in the
    // background, no permission) must not start recording.
    boolean wasOpen = opened;
    if (wasOpen) {
      LoggingUtils.logDebug("Closing the current microphone");
      microphone.close();
    }

    LoggingUtils.logDebug("Setting new algorithm index on the microphone");
    microphone.setAlgorithm(algorithmIndex);

    if (wasOpen) {
      LoggingUtils.logDebug("Opening the microphone with the new algorithm");
      microphone.open();
    }

    LoggingUtils.logDebug("Storing updated model");
    long startTime = System.currentTimeMillis();
    modelStorageService.storeModel(model);
    long duration = System.currentTimeMillis() - startTime;
    LoggingUtils.logPerformance("Model storage", duration);

    LoggingUtils.logOperationCompleted("Algorithm selection handling");
  }

  @Override
  public void handleMicrophoneSelection(int microphoneIndex) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logUserAction("Microphone selection", "microphoneIndex=" + microphoneIndex);

    LoggingUtils.logDebug("Updating stored microphone index in the model");
    this.model.setStoredMicrophoneIndex(microphoneIndex);
    this.model.setSelectedMicrophoneIndex(microphoneIndex);

    boolean wasOpen = opened;
    if (wasOpen) {
      LoggingUtils.logDebug("Closing the current microphone");
      microphone.close();
    }

    LoggingUtils.logDebug("Setting new microphone index");
    microphone.setName(microphoneIndex);

    if (wasOpen) {
      LoggingUtils.logDebug("Opening the microphone with the new configuration");
      microphone.open();
    }

    LoggingUtils.logDebug("Storing updated model");
    long startTime = System.currentTimeMillis();
    modelStorageService.storeModel(model);
    long duration = System.currentTimeMillis() - startTime;
    LoggingUtils.logPerformance("Model storage", duration);

    LoggingUtils.logOperationCompleted("Microphone selection handling");
  }

  @Override
  public void handle(double frequency, double volume, ChordDetectionResult chordResult) {
    LoggingContext.setComponent("MicrophoneController");

    // Apply frequency smoothing to reduce display flickering
    double smoothedFrequency = frequencySmoother.smooth(frequency);

    // Only update views when there is a valid signal to reduce noise during silence
    if (smoothedFrequency > 0) {
      updateMicrophoneSettingsViewVolume(volume);
      updateMicrophoneSettingsViewFrequency(smoothedFrequency);
      harpFrequencyHandler.updateHarpView(smoothedFrequency, chordResult);
      trainingFrequencyHandler.updateTrainingView(smoothedFrequency);
    } else {
      updateMicrophoneSettingsViewVolume(volume);
      // A chord can be detected without a single-note pitch: for polyphonic sound the single-note
      // detectors often report none (low confidence). Pass the chord on anyway, otherwise it is
      // dropped - with the Basic Pitch engine, chords were hardly ever shown.
      if (chordResult != null && chordResult.hasPitches()) {
        harpFrequencyHandler.updateHarpView(smoothedFrequency, chordResult);
      }
    }
  }

  @Override
  public void initAlgorithmList() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Algorithm list initialization");

    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();

      LoggingUtils.logDebug("Setting algorithms in the microphone settings view");
      microphoneSettingsView.setAlgorithms(AbstractMicrophone.getSupportedAlgorithms());

      LoggingUtils.logDebug("Setting the selected algorithm in the microphone settings view");
      microphoneSettingsView.setSelectedAlgorithm(model.getSelectedAlgorithmIndex());

      LoggingUtils.logOperationCompleted("Algorithm list initialization");
    } else {
      LoggingUtils.logWarning(
          "Algorithm list initialization skipped", "Microphone settings view is not active");
    }
  }

  @Override
  public void initMicrophoneList() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Microphone list initialization");

    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();

      LoggingUtils.logDebug("Setting microphone list in the microphone settings view");
      microphoneSettingsView.setMicrophones(microphone.getSupportedMicrophones());

      LoggingUtils.logDebug("Setting the selected microphone in the microphone settings view");
      microphoneSettingsView.setSelectedMicrophone(model.getSelectedMicrophoneIndex());

      LoggingUtils.logOperationCompleted("Microphone list initialization");
    } else {
      LoggingUtils.logWarning(
          "Microphone list initialization skipped", "Microphone settings view is not active");
    }
  }

  @Override
  public void initConfidenceList() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Confidence list initialization");

    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();

      LoggingUtils.logDebug("Setting confidence list in the microphone settings view");
      microphoneSettingsView.setConfidences(AbstractMicrophone.getSupportedConfidences());

      LoggingUtils.logDebug("Setting the selected confidence in the microphone settings view");
      microphoneSettingsView.setSelectedConfidence(model.getSelectedConfidenceIndex());

      LoggingUtils.logOperationCompleted("Confidence list initialization");
    } else {
      LoggingUtils.logWarning(
          "Confidence list initialization skipped", "Microphone settings view is not active");
    }
  }

  @Override
  public void initChordConfidenceList() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Chord confidence list initialization");

    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();

      LoggingUtils.logDebug("Setting chord confidence list in the microphone settings view");
      microphoneSettingsView.setChordConfidences(AbstractMicrophone.getSupportedChordConfidences());

      LoggingUtils.logDebug(
          "Setting the selected chord confidence in the microphone settings view");
      microphoneSettingsView.setSelectedChordConfidence(model.getSelectedChordConfidenceIndex());

      LoggingUtils.logOperationCompleted("Chord confidence list initialization");
    } else {
      LoggingUtils.logWarning(
          "Chord confidence list initialization skipped", "Microphone settings view is not active");
    }
  }

  @Override
  public void handleConfidenceSelection(int confidenceIndex) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logUserAction("Confidence selection", "confidenceIndex=" + confidenceIndex);

    LoggingUtils.logDebug("Updating stored confidence index in the model");
    this.model.setStoredConfidenceIndex(confidenceIndex);
    this.model.setSelectedConfidenceIndex(confidenceIndex);

    if (microphone != null) {
      LoggingUtils.logDebug(
          "Setting confidence index on the microphone", "confidenceIndex=" + confidenceIndex);
      microphone.setConfidence(confidenceIndex);
      LoggingUtils.logOperationCompleted("Confidence selection handling");
    } else {
      LoggingUtils.logWarning("Cannot set confidence index", "Microphone object is null");
    }

    LoggingUtils.logDebug("Storing updated model");
    long startTime = System.currentTimeMillis();
    modelStorageService.storeModel(model);
    long duration = System.currentTimeMillis() - startTime;
    LoggingUtils.logPerformance("Model storage", duration);
  }

  @Override
  public void initChordEngineList() {
    LoggingContext.setComponent("MicrophoneController");
    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();
      microphoneSettingsView.setChordEngines(AbstractMicrophone.getSupportedChordEngines());
      microphoneSettingsView.setSelectedChordEngine(model.getSelectedChordEngineIndex());
      LoggingUtils.logOperationCompleted("Chord engine list initialization");
    } else {
      LoggingUtils.logWarning(
          "Chord engine list initialization skipped", "Microphone settings view is not active");
    }
  }

  @Override
  public void handleChordEngineSelection(int chordEngineIndex) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logUserAction("Chord engine selection", "chordEngineIndex=" + chordEngineIndex);
    this.model.setStoredChordEngineIndex(chordEngineIndex);
    this.model.setSelectedChordEngineIndex(chordEngineIndex);
    applyChordEngine();
    modelStorageService.storeModel(model);
    LoggingUtils.logOperationCompleted("Chord engine selection handling");
  }

  /**
   * Re-applies the chord engine for the currently selected harmonica. Must be called whenever the
   * harp key, tuning or concert pitch changes, so Basic Pitch maps its notes to the right harp.
   */
  public void updateChordEngineHarmonica() {
    applyChordEngine();
  }

  /** Passes the stored chord engine and the current harmonica to the microphone. */
  private void applyChordEngine() {
    try {
      microphone.setChordEngine(
          model.getStoredChordEngineIndex(),
          AbstractHarmonica.create(model.getStoredKeyIndex(), model.getStoredTuneIndex()));
    } catch (RuntimeException e) {
      LoggingUtils.logError("Could not apply chord engine", e);
    }
  }

  @Override
  public void handleChordConfidenceSelection(int chordConfidenceIndex) {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logUserAction(
        "Chord confidence selection", "chordConfidenceIndex=" + chordConfidenceIndex);

    LoggingUtils.logDebug("Updating stored chord confidence index in the model");
    this.model.setStoredChordConfidenceIndex(chordConfidenceIndex);
    this.model.setSelectedChordConfidenceIndex(chordConfidenceIndex);

    if (microphone != null) {
      LoggingUtils.logDebug(
          "Setting chord confidence index on the microphone",
          "chordConfidenceIndex=" + chordConfidenceIndex);
      microphone.setChordConfidence(chordConfidenceIndex);
      LoggingUtils.logOperationCompleted("Chord confidence selection handling");
    } else {
      LoggingUtils.logWarning("Cannot set chord confidence index", "Microphone object is null");
    }

    LoggingUtils.logDebug("Storing updated model");
    long startTime = System.currentTimeMillis();
    modelStorageService.storeModel(model);
    long duration = System.currentTimeMillis() - startTime;
    LoggingUtils.logPerformance("Model storage", duration);
  }

  /**
   * Updates the microphone settings view with the specified frequency.
   *
   * @param frequency the frequency value to update in the microphone settings view
   */
  private void updateMicrophoneSettingsViewFrequency(double frequency) {
    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();
      // Called on the audio thread: the UI thread may have left the settings view meanwhile.
      if (microphoneSettingsView != null) {
        microphoneSettingsView.setFrequency(frequency);
      }
    }
  }

  /**
   * Updates the microphone settings view with the specified volume level.
   *
   * @param volume the volume level to update in the microphone settings view
   */
  private void updateMicrophoneSettingsViewVolume(double volume) {
    if (window.isMicrophoneSettingsViewActive()) {
      MicrophoneSettingsView microphoneSettingsView = window.getMicrophoneSettingsView();
      if (microphoneSettingsView != null) {
        microphoneSettingsView.setVolume(volume);
      }
    }
  }

  /**
   * Updates the microphone's chord detection setting based on the model's "Show Chords" setting.
   * This method should be called whenever the "Show Chords" setting is changed.
   */
  public void updateChordDetectionSetting() {
    LoggingContext.setComponent("MicrophoneController");
    LoggingUtils.logOperationStarted("Updating chord detection setting");

    boolean enableChordDetection = model.getSelectedShowChordIndex() == 1;
    microphone.setChordDetectionEnabled(enableChordDetection);

    LoggingUtils.logDebug(
        "Chord detection "
            + (enableChordDetection ? "enabled" : "disabled")
            + " based on Show Chords setting: "
            + model.getSelectedShowChordIndex());

    LoggingUtils.logOperationCompleted("Chord detection setting update");
  }
}
