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

import de.schliweb.bluesharpbendingapp.controller.NoteContainer;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.PlayingTechniqueClassifier;
import de.schliweb.bluesharpbendingapp.view.HarpView;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * The harp: ten channels side by side. In the middle row are their numbers, above it the blown
 * notes with their bends and overblows, below it the drawn notes with their bends and overdraws.
 * The note that sounds shows how far it is from its pitch. A click on a note shows it large, a
 * click on the large one takes it away.
 */
final class HarpScreen implements HarpView {

  private static final int CHANNELS = 10;
  private static final int LOWEST_NOTE = -3;
  private static final int HIGHEST_NOTE = 4;

  final StackPane root = new StackPane();

  private final NoteView[][] notes = new NoteView[CHANNELS][HIGHEST_NOTE - LOWEST_NOTE + 1];
  private final Label info = new Label();
  private final NoteView large = new NoteView(28, 120, true);
  private NoteView enlarged;
  private String keyInfo = "";
  private String technique = "";

  HarpScreen() {
    root.setId("harp");
    info.setId("harp-info");
    info.getStyleClass().add("harp-info");

    GridPane grid = new GridPane();
    grid.getStyleClass().add("harp-grid");
    for (int channel = 0; channel < CHANNELS; channel++) {
      ColumnConstraints column = new ColumnConstraints();
      column.setPercentWidth(100.0 / CHANNELS);
      grid.getColumnConstraints().add(column);
    }
    int rows = HIGHEST_NOTE - LOWEST_NOTE + 2;
    // From the highest row to the lowest: blow bends and overblows, the blown note, the channel,
    // the drawn note, draw bends and overdraws.
    for (int row = 0; row < rows; row++) {
      int note = LOWEST_NOTE + row;
      boolean isNumbers = note == 1;
      int noteOfRow = note > 1 ? note - 1 : note;
      RowConstraints constraints = new RowConstraints();
      // The numbers need less room than the notes.
      constraints.setPercentHeight(isNumbers ? 100.0 / (rows * 2 - 1) : 200.0 / (rows * 2 - 1));
      grid.getRowConstraints().add(constraints);
      for (int channel = 1; channel <= CHANNELS; channel++) {
        if (isNumbers) {
          Label number = new Label(String.valueOf(channel));
          number.getStyleClass().add("channel");
          GridPane.setHalignment(number, HPos.CENTER);
          GridPane.setValignment(number, VPos.CENTER);
          grid.add(number, channel - 1, row);
          continue;
        }
        NoteView cell = new NoteView(12, 22, false);
        cell.setId("note-" + channel + "-" + noteOfRow);
        cell.setVisible(false);
        cell.setOnMouseClicked(
            event -> {
              event.consume();
              enlarge(cell);
            });
        cell.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        notes[channel - 1][noteOfRow - LOWEST_NOTE] = cell;
        grid.add(cell, channel - 1, row);
      }
    }
    VBox.setVgrow(grid, Priority.ALWAYS);
    VBox column = new VBox(info, grid);
    column.getStyleClass().add("harp");
    column.setOnMouseClicked(event -> shrink());

    large.setId("note-large");
    large.getStyleClass().add("large");
    large.setVisible(false);
    large.setOnMouseClicked(
        event -> {
          event.consume();
          shrink();
        });
    DoubleBinding size =
        Bindings.createDoubleBinding(
            () -> Math.max(120, Math.min(340, Math.min(root.getWidth(), root.getHeight()) * 0.5)),
            root.widthProperty(),
            root.heightProperty());
    large.minWidthProperty().bind(size);
    large.maxWidthProperty().bind(size);
    large.minHeightProperty().bind(size);
    large.maxHeightProperty().bind(size);
    root.getChildren().addAll(column, large);
  }

  /** The field of a note; null if the harp has no such field. */
  NoteView note(int channel, int note) {
    if (channel < 1 || channel > CHANNELS || note < LOWEST_NOTE || note > HIGHEST_NOTE) {
      return null;
    }
    return notes[channel - 1][note - LOWEST_NOTE];
  }

  /** The note that is shown large; null if none is. For tests. */
  NoteView enlarged() {
    return enlarged;
  }

  /** The large field; for tests. */
  NoteView large() {
    return large;
  }

  /** What the line above the harp says; for tests. */
  String infoLine() {
    return info.getText();
  }

  // ---- The notes

  @Override
  public HarpViewNoteElement getHarpViewElement(int channel, int note) {
    return note(channel, note);
  }

  @Override
  public void initNotes(NoteContainer[] noteContainers) {
    Ui.onFx(
        () -> {
          shrink();
          for (NoteView[] ofChannel : notes) {
            for (NoteView cell : ofChannel) {
              cell.clear();
              cell.setVisible(false);
            }
          }
          for (NoteContainer container : noteContainers) {
            NoteView cell = note(container.getChannel(), container.getNote());
            if (cell == null) {
              continue;
            }
            NoteView.Kind kind;
            if (container.isOverblow() || container.isOverdraw()) {
              kind = NoteView.Kind.OVER;
            } else if (container.getNote() < 0) {
              kind = NoteView.Kind.BLOW_BEND;
            } else if (container.getNote() > 1) {
              kind = NoteView.Kind.DRAW_BEND;
            } else {
              kind = NoteView.Kind.PLAIN;
            }
            cell.setNote(container.getNoteName(), kind);
            cell.setVisible(true);
          }
        });
  }

  /** Shows a note large, as a click on it does. */
  void enlarge(NoteView cell) {
    if (enlarged == cell) {
      shrink();
      return;
    }
    if (enlarged != null) {
      enlarged.showIn(null);
    }
    enlarged = cell;
    cell.showIn(large);
    large.setVisible(true);
  }

  /** Takes the large note away. */
  void shrink() {
    if (enlarged != null) {
      enlarged.showIn(null);
      enlarged = null;
    }
    large.setVisible(false);
  }

  // ---- The line above the harp

  @Override
  public void updateTuningKeyInfo(String keyName, String tuningName) {
    Ui.onFx(
        () -> {
          keyInfo = Texts.get("harp.info", HarpNames.key(keyName), HarpNames.tuning(tuningName));
          showInfo();
        });
  }

  @Override
  public void updatePlayingTechnique(PlayingTechniqueClassifier.Classification classification) {
    Ui.onFx(
        () -> {
          technique = describe(classification);
          showInfo();
        });
  }

  /** Says a playing technique in words; empty for a single note. */
  static String describe(PlayingTechniqueClassifier.Classification classification) {
    String name;
    switch (classification.technique()) {
      case INTERVAL -> name = "harp.technique.interval";
      case OCTAVE -> name = "harp.technique.octave";
      case SPLIT -> name = "harp.technique.split";
      case CHORD -> name = "harp.technique.chord";
      default -> {
        return "";
      }
    }
    StringBuilder text = new StringBuilder(Texts.get(name));
    if (!classification.labels().isEmpty()) {
      text.append(' ').append(String.join(" ", classification.labels()));
    }
    if (classification.tongueBlocked()) {
      text.append(" (").append(Texts.get("harp.technique.tongueblock")).append(')');
    }
    return text.toString();
  }

  private void showInfo() {
    info.setText(technique.isEmpty() ? keyInfo : keyInfo + " · " + technique);
  }
}
