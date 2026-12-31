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

import android.app.Activity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.AndroidSettingsHandler;
import de.schliweb.bluesharpbendingapp.controller.HarpSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.NoteSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.view.AndroidSettingsView;
import de.schliweb.bluesharpbendingapp.view.HarpSettingsView;
import de.schliweb.bluesharpbendingapp.view.MicrophoneSettingsView;
import de.schliweb.bluesharpbendingapp.view.NoteSettingsView;
import java.util.function.IntConsumer;

/** The settings: of the harp, of the detection and of the app, and a way back to the defaults. */
final class SettingsScreen
    implements HarpSettingsView, MicrophoneSettingsView, NoteSettingsView, AndroidSettingsView {

  final ScrollView root;

  private final HarpSettingsViewHandler harp;
  private final MicrophoneSettingsViewHandler microphone;
  private final NoteSettingsViewHandler note;
  private final AndroidSettingsHandler app;

  private final Choice keys;
  private final Choice tunes;
  private final Choice pitches;
  private final Choice notations;
  private final Choice algorithms;
  private final Choice confidences;
  private final Choice chordConfidences;
  private final Choice chordEngines;
  private final Switch showChord;
  private final Switch keepScreenOn;
  private final Button reset;

  /** Set while the app itself moves a switch, so that this is not taken for the user's wish. */
  private boolean isShowing;

  SettingsScreen(
      Activity activity,
      HarpSettingsViewHandler harp,
      MicrophoneSettingsViewHandler microphone,
      NoteSettingsViewHandler note,
      AndroidSettingsHandler app) {
    this.harp = harp;
    this.microphone = microphone;
    this.note = note;
    this.app = app;
    LinearLayout column = Ui.column(activity);

    column.addView(Ui.heading(activity, activity.getString(R.string.settings_harp_header)));
    LinearLayout harpCard = Ui.card(activity);
    keys = new Choice(activity, harp::handleKeySelection);
    tunes = new Choice(activity, harp::handleTuneSelection);
    pitches = new Choice(activity, note::handleConcertPitchSelection);
    notations = new Choice(activity, note::handleNotationSelection);
    showChord = toggle(activity, harp::handleShowChordSelection);
    harpCard.addView(Ui.row(activity, activity.getString(R.string.settings_key_label), keys.view));
    harpCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_tune_label), tunes.view));
    harpCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_pitches_label), pitches.view));
    harpCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_notation_label), notations.view));
    harpCard.addView(
        Ui.row(activity, activity.getString(R.string.show_chord_experimental), showChord));
    column.addView(harpCard, Ui.wide(activity, 8));

    column.addView(
        Ui.heading(activity, activity.getString(R.string.settings_microphone_header)),
        Ui.wide(activity, 20));
    LinearLayout microphoneCard = Ui.card(activity);
    algorithms = new Choice(activity, microphone::handleAlgorithmSelection);
    confidences = new Choice(activity, microphone::handleConfidenceSelection);
    chordConfidences = new Choice(activity, microphone::handleChordConfidenceSelection);
    chordEngines = new Choice(activity, microphone::handleChordEngineSelection);
    microphoneCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_algo_label), algorithms.view));
    microphoneCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_conf_label), confidences.view));
    microphoneCard.addView(
        Ui.row(
            activity,
            activity.getString(R.string.settings_chord_conf_label),
            chordConfidences.view));
    microphoneCard.addView(
        Ui.row(
            activity, activity.getString(R.string.settings_chord_engine_label), chordEngines.view));
    column.addView(microphoneCard, Ui.wide(activity, 8));

    column.addView(
        Ui.heading(activity, activity.getString(R.string.settings_app_header)),
        Ui.wide(activity, 20));
    LinearLayout appCard = Ui.card(activity);
    keepScreenOn = toggle(activity, app::handleLockScreenSelection);
    appCard.addView(
        Ui.row(activity, activity.getString(R.string.settings_screenlock_label), keepScreenOn));
    reset = Ui.quiet(activity, activity.getString(R.string.settings_reset_button));
    reset.setId(View.generateViewId());
    reset.setOnClickListener(v -> resetToDefaults());
    appCard.addView(Ui.row(activity, activity.getString(R.string.settings_reset_label), reset));
    column.addView(appCard, Ui.wide(activity, 8));

    root = Ui.page(column);
  }

  private Switch toggle(Activity activity, IntConsumer onChanged) {
    Switch view = new Switch(activity);
    view.setId(View.generateViewId());
    view.setMinimumHeight(Ui.dp(activity, 48));
    view.setMinimumWidth(Ui.dp(activity, 48));
    view.setOnCheckedChangeListener(
        (button, isChecked) -> {
          if (!isShowing) {
            onChanged.accept(isChecked ? 1 : 0);
          }
        });
    return view;
  }

  private void show(Switch view, boolean isOn) {
    isShowing = true;
    try {
      view.setChecked(isOn);
    } finally {
      isShowing = false;
    }
  }

  /** Shows the defaults and stores them, each through the part of the app it belongs to. */
  private void resetToDefaults() {
    MainModel defaults = new MainModel();
    setSelectedConcertPitch(defaults.getStoredConcertPitchIndex());
    setSelectedNotation(defaults.getStoredNotationIndex());
    setSelectedKey(defaults.getStoredKeyIndex());
    setSelectedTune(defaults.getStoredTuneIndex());
    setSelectedAlgorithm(defaults.getStoredAlgorithmIndex());
    setSelectedConfidence(defaults.getStoredConfidenceIndex());
    setSelectedChordConfidence(defaults.getStoredChordConfidenceIndex());
    setSelectedChordEngine(defaults.getStoredChordEngineIndex());
    setSelectedLockScreen(defaults.getStoredLockScreenIndex());
    setSelectedShowChord(defaults.getStoredShowChordIndex());
    note.handleConcertPitchSelection(defaults.getStoredConcertPitchIndex());
    note.handleNotationSelection(defaults.getStoredNotationIndex());
    harp.handleKeySelection(defaults.getStoredKeyIndex());
    harp.handleTuneSelection(defaults.getStoredTuneIndex());
    microphone.handleAlgorithmSelection(defaults.getStoredAlgorithmIndex());
    microphone.handleConfidenceSelection(defaults.getStoredConfidenceIndex());
    microphone.handleChordConfidenceSelection(defaults.getStoredChordConfidenceIndex());
    microphone.handleChordEngineSelection(defaults.getStoredChordEngineIndex());
    app.handleLockScreenSelection(defaults.getStoredLockScreenIndex());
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

  Switch keepScreenOn() {
    return keepScreenOn;
  }

  Switch showChord() {
    return showChord;
  }

  Button reset() {
    return reset;
  }

  // ---- The harp

  @Override
  public void setKeys(String[] keys) {
    Ui.onMain(() -> this.keys.offer(HarpNames.keys(keys)));
  }

  @Override
  public void setSelectedKey(int selectedKeyIndex) {
    Ui.onMain(() -> keys.choose(selectedKeyIndex));
  }

  @Override
  public void setTunes(String[] tunes) {
    Ui.onMain(() -> this.tunes.offer(HarpNames.tunings(tunes)));
  }

  @Override
  public void setSelectedTune(int selectedTuneIndex) {
    Ui.onMain(() -> tunes.choose(selectedTuneIndex));
  }

  @Override
  public void setSelectedShowChord(int selectedShowChordIndex) {
    Ui.onMain(() -> show(showChord, selectedShowChordIndex > 0));
  }

  @Override
  public void setConcertPitches(String[] pitches) {
    Ui.onMain(() -> this.pitches.offer(pitches));
  }

  @Override
  public void setSelectedConcertPitch(int selectedConcertPitchIndex) {
    Ui.onMain(() -> pitches.choose(selectedConcertPitchIndex));
  }

  @Override
  public void setNotations(String[] notations) {
    Ui.onMain(() -> this.notations.offer(notations));
  }

  @Override
  public void setSelectedNotation(int selectedNotationIndex) {
    Ui.onMain(() -> notations.choose(selectedNotationIndex));
  }

  // ---- The detection

  @Override
  public void setAlgorithms(String[] algorithms) {
    Ui.onMain(() -> this.algorithms.offer(algorithms));
  }

  @Override
  public void setSelectedAlgorithm(int selectedAlgorithmIndex) {
    Ui.onMain(() -> algorithms.choose(selectedAlgorithmIndex));
  }

  @Override
  public void setConfidences(String[] confidences) {
    Ui.onMain(() -> this.confidences.offer(confidences));
  }

  @Override
  public void setSelectedConfidence(int confidenceIndex) {
    Ui.onMain(() -> confidences.choose(confidenceIndex));
  }

  @Override
  public void setChordConfidences(String[] chordConfidences) {
    Ui.onMain(() -> this.chordConfidences.offer(chordConfidences));
  }

  @Override
  public void setSelectedChordConfidence(int chordConfidenceIndex) {
    Ui.onMain(() -> chordConfidences.choose(chordConfidenceIndex));
  }

  @Override
  public void setChordEngines(String[] chordEngines) {
    Ui.onMain(() -> this.chordEngines.offer(chordEngines));
  }

  @Override
  public void setSelectedChordEngine(int chordEngineIndex) {
    Ui.onMain(() -> chordEngines.choose(chordEngineIndex));
  }

  // The system chooses the microphone on Android, and the app shows neither level nor frequency.

  @Override
  public void setMicrophones(String[] microphones) {
    // Not shown on Android.
  }

  @Override
  public void setSelectedMicrophone(int selectedMicrophoneIndex) {
    // Not shown on Android.
  }

  @Override
  public void setFrequency(double frequency) {
    // Not shown on Android.
  }

  @Override
  public void setVolume(double volume) {
    // Not shown on Android.
  }

  // ---- The app

  @Override
  public void setSelectedLockScreen(int selectedLockScreenIndex) {
    Ui.onMain(() -> show(keepScreenOn, selectedLockScreenIndex > 0));
  }
}
