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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.TrainingContainer;
import de.schliweb.bluesharpbendingapp.controller.TrainingViewHandler;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import de.schliweb.bluesharpbendingapp.view.TrainingView;
import java.util.Locale;

/** Training: the note to play, large, how far one is, which scale and how exactly, and a start. */
final class TrainingScreen implements TrainingView {

  final ScrollView root;

  private final Activity activity;
  private final TrainingViewHandler handler;
  private final NoteView note;
  private final Choice trainings;
  private final Choice precisions;
  private final ProgressBar progress;
  private final TextView percent;
  private final TextView cents;

  /** The note for the controllers: it shows the line, and the distance is written beside it. */
  private final HarpViewNoteElement element =
      new HarpViewNoteElement() {
        @Override
        public void update(double distance) {
          note.update(distance);
          Ui.onMain(() -> cents.setText(written(distance)));
        }

        @Override
        public void clear() {
          note.clear();
          Ui.onMain(() -> cents.setText(""));
        }

        @Override
        public void highlightAsChord() {
          note.highlightAsChord();
        }
      };

  private final Button startStop;
  private boolean isRunning;

  TrainingScreen(Activity activity, TrainingViewHandler handler) {
    this.activity = activity;
    this.handler = handler;
    int screen = activity.getResources().getDisplayMetrics().heightPixels;
    // A phone that lies on its side is low: below the note there is no room for what is set and
    // for the start, which had to be scrolled to. The two then stand beside the note.
    boolean flat = isFlat(activity);
    LinearLayout column = Ui.column(activity);
    LinearLayout beside = flat ? Ui.column(activity) : column;

    // The note to play takes a good part of the screen; how far the training is stands below it.
    note = new NoteView(activity, 24, 100, false);
    note.setNote("", activity.getColor(R.color.soft), activity.getColor(R.color.text));
    int height =
        flat
            ? Math.max(Ui.dp(activity, 120), Math.round(screen * 0.4f))
            : Math.max(
                Ui.dp(activity, 180), Math.min(Ui.dp(activity, 320), Math.round(screen * 0.32f)));
    column.addView(
        note, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height));

    LinearLayout progressLine = new LinearLayout(activity);
    progressLine.setOrientation(LinearLayout.HORIZONTAL);
    progressLine.setGravity(Gravity.BOTTOM);
    TextView progressLabel =
        Ui.text(activity, activity.getString(R.string.training_progress_label), true);
    progressLabel.setPadding(0, 0, Ui.dp(activity, 8), 0);
    progressLine.addView(progressLabel);
    percent = Ui.text(activity, "", true);
    progressLine.addView(
        percent, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    // How far the note that sounds is from its pitch: beside the progress, where the line that
    // moves through the note cannot cover it.
    cents = Ui.text(activity, "", false);
    cents.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
    cents.setGravity(Gravity.END);
    cents.setMinWidth(Ui.dp(activity, 72));
    progressLine.addView(cents);
    column.addView(progressLine, Ui.wide(activity, 16));
    progress = Ui.progress(activity);
    progress.setContentDescription(activity.getString(R.string.training_progress_label));
    LinearLayout.LayoutParams barAt =
        new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 8));
    barAt.topMargin = Ui.dp(activity, 6);
    column.addView(progress, barAt);

    LinearLayout settings = Ui.card(activity);
    trainings = new Choice(activity, handler::handleTrainingSelection);
    precisions = new Choice(activity, handler::handlePrecisionSelection);
    settings.addView(
        Ui.row(activity, activity.getString(R.string.training_trainings_label), trainings.view));
    settings.addView(
        Ui.row(activity, activity.getString(R.string.training_precision_label), precisions.view));
    beside.addView(settings, Ui.wide(activity, flat ? 0 : 24));

    startStop = Ui.filled(activity, activity.getString(R.string.training_start_button));
    startStop.setOnClickListener(v -> startOrStop());
    beside.addView(startStop, Ui.wide(activity, 24));

    if (flat) {
      LinearLayout both = new LinearLayout(activity);
      both.setOrientation(LinearLayout.HORIZONTAL);
      both.addView(
          column, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
      LinearLayout.LayoutParams right =
          new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
      right.setMarginStart(Ui.dp(activity, 24));
      both.addView(beside, right);
      int edge = Ui.dp(activity, 16);
      both.setPadding(edge, edge / 2, edge, edge);
      root = new ScrollView(activity);
      root.setFillViewport(true);
      root.addView(
          both,
          new ViewGroup.LayoutParams(
              ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    } else {
      root = Ui.page(column);
    }
  }

  /** Whether the screen is wider than high and too low for the training from top to bottom. */
  static boolean isFlat(Activity activity) {
    android.util.DisplayMetrics screen = activity.getResources().getDisplayMetrics();
    return screen.widthPixels > screen.heightPixels && screen.heightPixels < Ui.dp(activity, 520);
  }

  /** Whether what is set stands beside the note; for tests. */
  boolean isBeside() {
    return startStop.getParent() != note.getParent();
  }

  /** The start button; for tests. */
  Button startStop() {
    return startStop;
  }

  boolean isRunning() {
    return isRunning;
  }

  private void startOrStop() {
    if (isRunning) {
      handler.handleTrainingStop();
      showRunning(false);
    } else {
      handler.handleTrainingStart();
    }
  }

  /** Ends a training that runs, when the screen is left. */
  void leave() {
    if (isRunning) {
      handler.handleTrainingStop();
      isRunning = false;
    }
  }

  /** "+12 ct". */
  static String written(double distance) {
    return String.format(Locale.ROOT, "%+d ct", Math.round(distance));
  }

  /** The view of the note to play; for tests. */
  NoteView note() {
    return note;
  }

  /** The distance that is written beside the progress; for tests. */
  CharSequence cents() {
    return cents.getText();
  }

  private void showProgress(int value) {
    progress.setProgress(value);
    percent.setText(String.format(Locale.getDefault(), "%d %%", value));
  }

  /** "BLUES_SCALE" is shown as "Blues Scale"; the order, by which a scale is chosen, stays. */
  static String[] readable(String[] names) {
    if (names == null) {
      return new String[0];
    }
    String[] readable = new String[names.length];
    for (int i = 0; i < names.length; i++) {
      StringBuilder text = new StringBuilder();
      for (String word : names[i].split("_")) {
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
    startStop.setText(running ? R.string.training_stop_button : R.string.training_start_button);
  }

  @Override
  public void setTrainings(String[] trainings) {
    Ui.onMain(() -> this.trainings.offer(readable(trainings)));
  }

  @Override
  public void setPrecisions(String[] precisions) {
    Ui.onMain(() -> this.precisions.offer(precisions));
  }

  @Override
  public void setSelectedTraining(int selectedTrainingIndex) {
    Ui.onMain(() -> trainings.choose(selectedTrainingIndex));
  }

  @Override
  public void setSelectedPrecision(int selectedPrecisionIndex) {
    Ui.onMain(() -> precisions.choose(selectedPrecisionIndex));
  }

  @Override
  public HarpViewNoteElement getActualHarpViewElement() {
    return element;
  }

  @Override
  public void initTrainingContainer(TrainingContainer trainingContainer) {
    Ui.onMain(
        () -> {
          showProgress(trainingContainer.getProgress());
          String name = trainingContainer.getActualNoteName();
          note.setNote(
              name != null ? name : "",
              activity.getColor(R.color.soft),
              activity.getColor(R.color.text));
          element.clear();
          note.setVisibility(View.VISIBLE);
          showRunning(trainingContainer.isRunning());
        });
  }

  @Override
  public void toggleButton() {
    Ui.onMain(() -> showRunning(false));
  }
}
