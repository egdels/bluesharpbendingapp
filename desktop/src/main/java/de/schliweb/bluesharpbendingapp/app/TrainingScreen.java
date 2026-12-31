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

import de.schliweb.bluesharpbendingapp.controller.TrainingContainer;
import de.schliweb.bluesharpbendingapp.controller.TrainingViewHandler;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import de.schliweb.bluesharpbendingapp.view.TrainingView;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The training: the note to play, large; below it how far the training is and how far the note that
 * sounds is from its pitch; then which scale is trained and how precisely, and the button that
 * starts and stops.
 */
final class TrainingScreen implements TrainingView {

  final ScrollPane root;

  private final TrainingViewHandler handler;
  private final NoteView note = new NoteView(24, 110, false);
  private final Choice trainings;
  private final Choice precisions;
  private final ProgressBar progress = new ProgressBar(0);
  private final Label percent = Ui.text("", true);
  private final Label cents = new Label();
  private final Button startStop = Ui.filled(Texts.get("training.control.start"));
  private boolean isRunning;

  private final HarpViewNoteElement element =
      new HarpViewNoteElement() {
        @Override
        public void update(double distance) {
          note.update(distance);
          Ui.onFx(() -> cents.setText(written(distance)));
        }

        @Override
        public void clear() {
          note.clear();
          Ui.onFx(() -> cents.setText(""));
        }

        @Override
        public void highlightAsChord() {
          note.highlightAsChord();
        }
      };

  TrainingScreen(TrainingViewHandler handler) {
    this.handler = handler;
    note.setId("training-note");
    note.setNote("", NoteView.Kind.SOFT);
    note.setMinHeight(240);
    note.setPrefHeight(240);
    note.setMaxWidth(Double.MAX_VALUE);

    Label progressLabel = Ui.text(Texts.get("training.progress"), true);
    percent.setId("training-percent");
    Region air = new Region();
    HBox.setHgrow(air, Priority.ALWAYS);
    // How far the note that sounds is from its pitch: beside the progress, where the line that
    // moves through the note cannot cover it.
    cents.setId("training-cents");
    cents.getStyleClass().add("cents");
    HBox progressLine = new HBox(8, progressLabel, percent, air, cents);
    progressLine.setAlignment(Pos.BASELINE_LEFT);
    progress.setId("training-progress");
    progress.setMaxWidth(Double.MAX_VALUE);
    progress.setAccessibleText(Texts.get("training.progress"));
    VBox progressPart = new VBox(6, progressLine, progress);

    trainings = new Choice("training-scale", handler::handleTrainingSelection);
    precisions = new Choice("training-precision", handler::handlePrecisionSelection);
    VBox settings =
        Ui.card(
            Ui.row(Texts.get("training.settings.scale"), trainings.view),
            Ui.row(Texts.get("training.settings.precision"), precisions.view));

    startStop.setId("training-start");
    startStop.setOnAction(event -> startOrStop());

    root = Ui.page(Ui.column(note, progressPart, settings, startStop));
    root.setId("training");
  }

  private void startOrStop() {
    if (isRunning) {
      handler.handleTrainingStop();
      showRunning(false);
    } else {
      handler.handleTrainingStart();
    }
  }

  /** Called when the screen is left: a training that runs ends, it has no screen any more. */
  void leave() {
    if (isRunning) {
      handler.handleTrainingStop();
      showRunning(false);
    }
  }

  /** How a distance from the pitch is written. */
  static String written(double distance) {
    return String.format(Locale.ROOT, "%+d ct", Math.round(distance));
  }

  /** Makes the names of the trainings readable: "BLUES_SCALE" becomes "Blues Scale". */
  static String[] readable(String[] names) {
    if (names == null) {
      return new String[0];
    }
    String[] readable = new String[names.length];
    for (int i = 0; i < names.length; i++) {
      StringBuilder text = new StringBuilder();
      for (String word : names[i].split("_", -1)) {
        if (word.isEmpty()) {
          continue;
        }
        if (text.length() > 0) {
          text.append(' ');
        }
        text.append(word.substring(0, 1).toUpperCase(Locale.ROOT))
            .append(word.substring(1).toLowerCase(Locale.ROOT));
      }
      readable[i] = text.toString();
    }
    return readable;
  }

  private void showRunning(boolean running) {
    isRunning = running;
    startStop.setText(Texts.get(running ? "training.control.stop" : "training.control.start"));
  }

  // ---- For tests

  Button startStop() {
    return startStop;
  }

  boolean isRunning() {
    return isRunning;
  }

  NoteView note() {
    return note;
  }

  String cents() {
    return cents.getText();
  }

  String percent() {
    return percent.getText();
  }

  Choice trainings() {
    return trainings;
  }

  // ---- What the controller shows

  @Override
  public void setTrainings(String[] trainings) {
    Ui.onFx(() -> this.trainings.offer(readable(trainings)));
  }

  @Override
  public void setPrecisions(String[] precisions) {
    Ui.onFx(() -> this.precisions.offer(precisions));
  }

  @Override
  public void setSelectedTraining(int selectedTrainingIndex) {
    Ui.onFx(() -> trainings.choose(selectedTrainingIndex));
  }

  @Override
  public void setSelectedPrecision(int selectedPrecisionIndex) {
    Ui.onFx(() -> precisions.choose(selectedPrecisionIndex));
  }

  @Override
  public HarpViewNoteElement getActualHarpViewElement() {
    return element;
  }

  @Override
  public void initTrainingContainer(TrainingContainer trainingContainer) {
    Ui.onFx(
        () -> {
          int value = trainingContainer.getProgress();
          progress.setProgress(value / 100.0);
          percent.setText(String.format(Locale.getDefault(), "%d %%", value));
          String name = trainingContainer.getActualNoteName();
          note.setNote(name != null ? name : "", NoteView.Kind.SOFT);
          element.clear();
          showRunning(trainingContainer.isRunning());
        });
  }

  @Override
  public void toggleButton() {
    Ui.onFx(() -> showRunning(false));
  }
}
