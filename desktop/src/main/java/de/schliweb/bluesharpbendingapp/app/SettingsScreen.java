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
package de.schliweb.bluesharpbendingapp.app;

import de.schliweb.bluesharpbendingapp.controller.HarpSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.NoteSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.harmonica.NoteLookup;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.view.HarpSettingsView;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;
import de.schliweb.bluesharpbendingapp.view.NoteSettingsView;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;

/**
 * The settings: the harp and its notes, the microphone and how notes are detected, and what sets
 * everything back. Below the microphone is what it hears at the moment, to see that it hears.
 */
final class SettingsScreen implements HarpSettingsView, MicrophoneSettingsView, NoteSettingsView {

  final ScrollPane root;

  private final HarpSettingsViewHandler harp;
  private final MicrophoneSettingsViewHandler microphone;
  private final NoteSettingsViewHandler note;

  private final Choice keys;
  private final Choice tunes;
  private final Choice pitches;
  private final Choice notations;
  private final Choice microphones;
  private final Choice algorithms;
  private final Choice confidences;
  private final Choice chordConfidences;
  private final Choice chordEngines;
  private final CheckBox showChord = new CheckBox();
  private final Label heard = new Label("–");
  private final Label level = new Label("–");
  private final Button reset = Ui.quiet(Texts.get("settings.reset.button"));
  private boolean isShowing;

  private volatile double frequency;
  private volatile double volume;
  private final AtomicBoolean isSignalPending = new AtomicBoolean();

  SettingsScreen(
      HarpSettingsViewHandler harp,
      MicrophoneSettingsViewHandler microphone,
      NoteSettingsViewHandler note) {
    this.harp = harp;
    this.microphone = microphone;
    this.note = note;

    keys = new Choice("settings-key", harp::handleKeySelection);
    tunes = new Choice("settings-tune", harp::handleTuneSelection);
    pitches = new Choice("settings-pitch", note::handleConcertPitchSelection);
    notations = new Choice("settings-notation", note::handleNotationSelection);
    showChord.setId("settings-show-chord");
    showChord
        .selectedProperty()
        .addListener(
            (property, before, now) -> {
              if (!isShowing) {
                harp.handleShowChordSelection(now ? 1 : 0);
              }
            });

    microphones = new Choice("settings-microphone", microphone::handleMicrophoneSelection);
    algorithms = new Choice("settings-algorithm", microphone::handleAlgorithmSelection);
    confidences = new Choice("settings-confidence", microphone::handleConfidenceSelection);
    chordConfidences =
        new Choice("settings-chord-confidence", microphone::handleChordConfidenceSelection);
    chordEngines = new Choice("settings-chord-engine", microphone::handleChordEngineSelection);
    heard.setId("settings-heard");
    heard.getStyleClass().add("value");
    level.setId("settings-level");
    level.getStyleClass().add("value");

    reset.setId("settings-reset");
    reset.setOnAction(event -> resetToDefaults());

    root =
        Ui.page(
            Ui.column(
                Ui.heading(Texts.get("settings.harp.header")),
                Ui.card(
                    Ui.row(Texts.get("settings.harp.key"), keys.view),
                    Ui.row(Texts.get("settings.harp.tuning"), tunes.view),
                    Ui.row(Texts.get("settings.note.concertpitch"), pitches.view),
                    Ui.row(Texts.get("settings.note.notation"), notations.view),
                    Ui.row(Texts.get("settings.harp.showchord"), showChord)),
                Ui.heading(Texts.get("settings.microphone.header")),
                Ui.card(
                    Ui.row(Texts.get("settings.microphone.device"), microphones.view),
                    Ui.row(Texts.get("settings.microphone.algorithm"), algorithms.view),
                    Ui.row(Texts.get("settings.microphone.confidence"), confidences.view),
                    Ui.row(Texts.get("settings.microphone.chordconfidence"), chordConfidences.view),
                    Ui.row(Texts.get("settings.microphone.chordengine"), chordEngines.view),
                    Ui.row(Texts.get("settings.note.current"), heard),
                    Ui.row(Texts.get("settings.note.volume"), level)),
                Ui.card(Ui.row(Texts.get("settings.reset.label"), reset))));
    root.setId("settings");
  }

  private void resetToDefaults() {
    MainModel defaults = new MainModel();
    setSelectedConcertPitch(defaults.getStoredConcertPitchIndex());
    setSelectedNotation(defaults.getStoredNotationIndex());
    setSelectedKey(defaults.getStoredKeyIndex());
    setSelectedTune(defaults.getStoredTuneIndex());
    setSelectedMicrophone(defaults.getStoredMicrophoneIndex());
    setSelectedAlgorithm(defaults.getStoredAlgorithmIndex());
    setSelectedConfidence(defaults.getStoredConfidenceIndex());
    setSelectedChordConfidence(defaults.getStoredChordConfidenceIndex());
    setSelectedChordEngine(defaults.getStoredChordEngineIndex());
    setSelectedShowChord(defaults.getStoredShowChordIndex());
    note.handleConcertPitchSelection(defaults.getStoredConcertPitchIndex());
    note.handleNotationSelection(defaults.getStoredNotationIndex());
    harp.handleKeySelection(defaults.getStoredKeyIndex());
    harp.handleTuneSelection(defaults.getStoredTuneIndex());
    microphone.handleMicrophoneSelection(defaults.getStoredMicrophoneIndex());
    microphone.handleAlgorithmSelection(defaults.getStoredAlgorithmIndex());
    microphone.handleConfidenceSelection(defaults.getStoredConfidenceIndex());
    microphone.handleChordConfidenceSelection(defaults.getStoredChordConfidenceIndex());
    microphone.handleChordEngineSelection(defaults.getStoredChordEngineIndex());
    harp.handleShowChordSelection(defaults.getStoredShowChordIndex());
  }

  // ---- For tests

  Choice keys() {
    return keys;
  }

  Choice tunes() {
    return tunes;
  }

  Choice algorithms() {
    return algorithms;
  }

  Choice chordEngines() {
    return chordEngines;
  }

  Choice microphones() {
    return microphones;
  }

  CheckBox showChord() {
    return showChord;
  }

  Button reset() {
    return reset;
  }

  String heard() {
    return heard.getText();
  }

  // ---- The harp

  @Override
  public void setKeys(String[] keys) {
    Ui.onFx(() -> this.keys.offer(HarpNames.keys(keys)));
  }

  @Override
  public void setSelectedKey(int selectedKeyIndex) {
    Ui.onFx(() -> keys.choose(selectedKeyIndex));
  }

  @Override
  public void setTunes(String[] tunes) {
    Ui.onFx(() -> this.tunes.offer(HarpNames.tunings(tunes)));
  }

  @Override
  public void setSelectedTune(int selectedTuneIndex) {
    Ui.onFx(() -> tunes.choose(selectedTuneIndex));
  }

  @Override
  public void setSelectedShowChord(int selectedShowChordIndex) {
    Ui.onFx(
        () -> {
          isShowing = true;
          try {
            showChord.setSelected(selectedShowChordIndex > 0);
          } finally {
            isShowing = false;
          }
        });
  }

  @Override
  public void setConcertPitches(String[] pitches) {
    Ui.onFx(() -> this.pitches.offer(pitches));
  }

  @Override
  public void setSelectedConcertPitch(int selectedConcertPitchIndex) {
    Ui.onFx(() -> pitches.choose(selectedConcertPitchIndex));
  }

  @Override
  public void setNotations(String[] notations) {
    Ui.onFx(() -> this.notations.offer(notations));
  }

  @Override
  public void setSelectedNotation(int selectedNotationIndex) {
    Ui.onFx(() -> notations.choose(selectedNotationIndex));
  }

  // ---- The microphone and the detection

  @Override
  public void setMicrophones(String[] microphones) {
    Ui.onFx(() -> this.microphones.offer(microphones));
  }

  @Override
  public void setSelectedMicrophone(int selectedMicrophoneIndex) {
    Ui.onFx(() -> microphones.choose(selectedMicrophoneIndex));
  }

  @Override
  public void setAlgorithms(String[] algorithms) {
    Ui.onFx(() -> this.algorithms.offer(algorithms));
  }

  @Override
  public void setSelectedAlgorithm(int selectedAlgorithmIndex) {
    Ui.onFx(() -> algorithms.choose(selectedAlgorithmIndex));
  }

  @Override
  public void setConfidences(String[] confidences) {
    Ui.onFx(() -> this.confidences.offer(confidences));
  }

  @Override
  public void setSelectedConfidence(int confidenceIndex) {
    Ui.onFx(() -> confidences.choose(confidenceIndex));
  }

  @Override
  public void setChordConfidences(String[] chordConfidences) {
    Ui.onFx(() -> this.chordConfidences.offer(chordConfidences));
  }

  @Override
  public void setSelectedChordConfidence(int chordConfidenceIndex) {
    Ui.onFx(() -> chordConfidences.choose(chordConfidenceIndex));
  }

  @Override
  public void setChordEngines(String[] chordEngines) {
    Ui.onFx(() -> this.chordEngines.offer(chordEngines));
  }

  @Override
  public void setSelectedChordEngine(int chordEngineIndex) {
    Ui.onFx(() -> chordEngines.choose(chordEngineIndex));
  }

  // What the microphone hears comes many times a second from the thread that listens: it is
  // written once for all that came since the last time.

  @Override
  public void setFrequency(double frequency) {
    this.frequency = frequency;
    showSignalSoon();
  }

  @Override
  public void setVolume(double volume) {
    this.volume = volume;
    showSignalSoon();
  }

  private void showSignalSoon() {
    if (isSignalPending.compareAndSet(false, true)) {
      Ui.onFx(
          () -> {
            isSignalPending.set(false);
            double hertz = frequency;
            String name = hertz > 0 ? NoteLookup.getNoteName(hertz) : null;
            heard.setText(
                hertz > 0
                    ? String.format(
                        Locale.getDefault(), "%s%.2f Hz", name != null ? name + " · " : "", hertz)
                    : "–");
            level.setText(String.format(Locale.getDefault(), "%.2f", volume));
          });
    }
  }
}
