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
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.NoteContainer;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.PlayingTechniqueClassifier;
import de.schliweb.bluesharpbendingapp.view.HarpView;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;

/**
 * The harp: ten channels side by side, the blown notes above the channel's number and the drawn
 * ones below, each with its bends, overblows and overdraws. A note that is touched is shown large,
 * with the distance from its pitch.
 */
final class HarpScreen implements HarpView {

  private static final int CHANNELS = 10;
  private static final int LOWEST_NOTE = -3;
  private static final int HIGHEST_NOTE = 4;

  final FrameLayout root;

  private final Activity activity;
  private final NoteView[][] notes = new NoteView[CHANNELS][HIGHEST_NOTE - LOWEST_NOTE + 1];

  /**
   * The rows of notes, from the highest to the lowest; the row of the channels is not among them.
   */
  private final LinearLayout[] rows = new LinearLayout[HIGHEST_NOTE - LOWEST_NOTE + 1];

  /** Whether the screen is low, as a phone that lies on its side. */
  private final boolean flat;

  /** Who shows the line above the harp instead of this screen, or null. */
  private final java.util.function.Consumer<CharSequence> infoElsewhere;

  private final TextView info;
  private final NoteView large;

  private NoteView enlarged;
  private String keyInfo = "";
  private String technique = "";

  /**
   * Builds the screen.
   *
   * @param activity the activity that shows it
   * @param onEmptyTouched what a touch beside the notes does
   */
  HarpScreen(Activity activity, Runnable onEmptyTouched) {
    this(activity, onEmptyTouched, null);
  }

  /**
   * Builds the screen.
   *
   * @param activity the activity that shows it
   * @param onEmptyTouched what a touch beside the notes does
   * @param infoElsewhere on a low screen, who shows the line that otherwise stands above the harp
   *     (the window writes it into its top line, which saves a line of height); null if nobody
   */
  HarpScreen(
      Activity activity,
      Runnable onEmptyTouched,
      java.util.function.Consumer<CharSequence> infoElsewhere) {
    this.activity = activity;
    this.flat = Ui.isFlat(activity);
    this.infoElsewhere = flat ? infoElsewhere : null;
    root = new FrameLayout(activity);

    LinearLayout column = Ui.column(activity);
    int edge = Ui.dp(activity, 6);
    column.setPadding(edge, 0, edge, edge);
    info = Ui.text(activity, "", false);
    info.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    info.setGravity(Gravity.CENTER);
    info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    info.setPadding(0, Ui.dp(activity, 4), 0, Ui.dp(activity, 8));
    column.addView(info, Ui.wide());
    if (this.infoElsewhere != null) {
      info.setVisibility(View.GONE);
      column.setPadding(edge, edge / 2, edge, edge);
    }

    int gap = Ui.dp(activity, 2);
    // From the highest row to the lowest: blow bends and overblows, the blown note, the channel,
    // the drawn note, draw bends and overdraws.
    for (int note = LOWEST_NOTE; note <= HIGHEST_NOTE + 1; note++) {
      boolean isLabels = note == 1;
      int noteOfRow = note > 1 ? note - 1 : note;
      LinearLayout row = new LinearLayout(activity);
      row.setOrientation(LinearLayout.HORIZONTAL);
      if (!isLabels) {
        rows[noteOfRow - LOWEST_NOTE] = row;
      }
      for (int channel = 1; channel <= CHANNELS; channel++) {
        NoteView cell = new NoteView(activity, 16, 14, false);
        if (isLabels) {
          cell.setNote(
              String.valueOf(channel),
              activity.getColor(R.color.screen),
              activity.getColor(R.color.text));
        } else {
          notes[channel - 1][noteOfRow - LOWEST_NOTE] = cell;
          cell.setVisibility(View.INVISIBLE);
          cell.setOnClickListener(v -> enlarge(cell));
        }
        LinearLayout.LayoutParams how =
            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
        how.setMargins(gap, gap, gap, gap);
        row.addView(cell, how);
      }
      column.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
    }
    column.setOnClickListener(v -> onEmptyTouched.run());
    root.addView(column, match());

    large = new NoteView(activity, 24, 72, true);
    large.setVisibility(View.GONE);
    large.setElevation(Ui.dp(activity, 6));
    large.setOnClickListener(v -> shrink());
    int size = Ui.dp(activity, 220);
    root.addView(large, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
  }

  private static FrameLayout.LayoutParams match() {
    return new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
  }

  /** Whether the row of a note takes room; for tests. */
  boolean rowIsShown(int note) {
    return rows[note - LOWEST_NOTE].getVisibility() == View.VISIBLE;
  }

  /** The view of a note, or null if the harp has no such place. */
  NoteView note(int channel, int note) {
    if (channel < 1 || channel > CHANNELS || note < LOWEST_NOTE || note > HIGHEST_NOTE) {
      return null;
    }
    return notes[channel - 1][note - LOWEST_NOTE];
  }

  /** The note that is shown large, or null. */
  NoteView enlarged() {
    return enlarged;
  }

  /** What is written above the harp. */
  CharSequence infoLine() {
    return info.getText();
  }

  // ---- The notes

  @Override
  public HarpViewNoteElement getHarpViewElement(int channel, int note) {
    return note(channel, note);
  }

  @Override
  public void initNotes(NoteContainer[] noteContainers) {
    Ui.onMain(
        () -> {
          shrink();
          for (NoteView[] ofChannel : notes) {
            for (NoteView cell : ofChannel) {
              cell.clear();
              cell.setVisibility(View.INVISIBLE);
            }
          }
          int ink = activity.getColor(R.color.on_note);
          for (NoteContainer container : noteContainers) {
            NoteView cell = note(container.getChannel(), container.getNote());
            if (cell == null) {
              continue;
            }
            int color;
            if (container.isOverblow() || container.isOverdraw()) {
              color = R.color.note_over;
            } else if (container.getNote() < 0) {
              color = R.color.note_blow_bend;
            } else if (container.getNote() > 1) {
              color = R.color.note_draw_bend;
            } else {
              color = R.color.note_plain;
            }
            cell.setNote(container.getNoteName(), activity.getColor(color), ink);
            cell.setVisibility(View.VISIBLE);
          }
          // On a low screen a row no note of this harp stands in takes no height, so that the
          // others are higher.
          for (int row = 0; row < rows.length; row++) {
            boolean used = false;
            for (NoteView[] ofChannel : notes) {
              used |= ofChannel[row].getVisibility() == View.VISIBLE;
            }
            rows[row].setVisibility(flat && !used ? View.GONE : View.VISIBLE);
          }
        });
  }

  private void enlarge(NoteView cell) {
    if (enlarged != null) {
      enlarged.showIn(null);
    }
    enlarged = cell;
    cell.showIn(large);
    large.setVisibility(View.VISIBLE);
  }

  private void shrink() {
    if (enlarged != null) {
      enlarged.showIn(null);
      enlarged = null;
    }
    large.setVisibility(View.GONE);
  }

  // ---- The line above the harp

  @Override
  public void updateTuningKeyInfo(String keyName, String tuningName) {
    Ui.onMain(
        () -> {
          keyInfo =
              activity.getString(
                  R.string.tuning_key_info_format,
                  HarpNames.key(keyName),
                  HarpNames.tuning(tuningName));
          showInfo();
        });
  }

  @Override
  public void updatePlayingTechnique(PlayingTechniqueClassifier.Classification classification) {
    Ui.onMain(
        () -> {
          technique = describe(classification);
          showInfo();
        });
  }

  private String describe(PlayingTechniqueClassifier.Classification classification) {
    int name;
    switch (classification.technique()) {
      case INTERVAL -> name = R.string.harp_technique_interval;
      case OCTAVE -> name = R.string.harp_technique_octave;
      case SPLIT -> name = R.string.harp_technique_split;
      case CHORD -> name = R.string.harp_technique_chord;
      default -> {
        return "";
      }
    }
    StringBuilder text = new StringBuilder(activity.getString(name));
    if (!classification.labels().isEmpty()) {
      text.append(' ').append(String.join(" ", classification.labels()));
    }
    if (classification.tongueBlocked()) {
      text.append(" (").append(activity.getString(R.string.harp_technique_tongueblock)).append(')');
    }
    return text.toString();
  }

  private void showInfo() {
    info.setText(technique.isEmpty() ? keyInfo : keyInfo + " · " + technique);
    if (infoElsewhere != null) {
      infoElsewhere.accept(info.getText());
    }
  }
}
