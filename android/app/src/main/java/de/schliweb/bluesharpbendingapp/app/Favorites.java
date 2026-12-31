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
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.favorites.Favorite;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.util.List;

/**
 * The favourites: pairs of tuning and key to change to with one touch. The menu of the top line
 * lists them, and one dialog does everything else: save the harp that is set, change to a
 * favourite, rename one, delete one.
 */
final class Favorites {

  /** The holes of the harps the app knows; part of what makes a favourite. */
  private static final Integer HOLES = 10;

  /** The id of the field for a name in its dialog; for tests. */
  static final int FIELD = View.generateViewId();

  private final Activity activity;
  private final AppGraph graph;
  private final Runnable onApplied;

  /** The lines of the dialog that is open, one per favourite; for tests. */
  private LinearLayout rows;

  /**
   * Creates the favourites of a window.
   *
   * @param activity the activity that shows the dialogs
   * @param graph the application's parts
   * @param onApplied what to do when the harp was changed to a favourite
   */
  Favorites(Activity activity, AppGraph graph, Runnable onApplied) {
    this.activity = activity;
    this.graph = graph;
    this.onApplied = onApplied;
  }

  private String currentTuning() {
    return AbstractHarmonica.getSupportedTunes()[graph.model().getStoredTuneIndex()];
  }

  private String currentKey() {
    return AbstractHarmonica.getSupporterKeys()[graph.model().getStoredKeyIndex()];
  }

  /** The favourites in their order; empty if they cannot be read. */
  List<Favorite> all() {
    try {
      List<Favorite> list = graph.favorites().load();
      return list != null ? list : List.of();
    } catch (RuntimeException e) {
      LoggingUtils.logError("Reading the favourites failed", e);
      return List.of();
    }
  }

  private boolean isCurrent(Favorite favorite) {
    return favorite.matches(currentTuning(), null, currentKey(), HOLES);
  }

  /** Whether the harp that is set is a favourite. */
  boolean isCurrentFavorite() {
    for (Favorite favorite : all()) {
      if (isCurrent(favorite)) {
        return true;
      }
    }
    return false;
  }

  private static String name(String tuning, String key) {
    return HarpNames.tuning(tuning) + " • " + HarpNames.key(key);
  }

  /** The name of a favourite: the one it was given, else its tuning and key. */
  static String label(Favorite favorite) {
    if (favorite.label != null && !favorite.label.isEmpty()) {
      return favorite.label;
    }
    return name(favorite.tuningId, favorite.key);
  }

  private static int indexOf(String[] values, String value, int otherwise) {
    if (value != null) {
      for (int i = 0; i < values.length; i++) {
        if (value.equals(values[i])) {
          return i;
        }
      }
    }
    return otherwise;
  }

  /** Changes the harp to a favourite's tuning and key. */
  void apply(Favorite favorite) {
    try {
      int tune =
          indexOf(
              AbstractHarmonica.getSupportedTunes(),
              favorite.tuningId,
              graph.model().getStoredTuneIndex());
      int key =
          indexOf(
              AbstractHarmonica.getSupporterKeys(),
              favorite.key,
              graph.model().getStoredKeyIndex());
      graph.harp().handleTuneSelection(tune);
      graph.harp().handleKeySelection(key);
      onApplied.run();
    } catch (RuntimeException e) {
      LoggingUtils.logError("Applying a favourite failed", e);
    }
  }

  // ---- The dialog

  /**
   * Shows the favourites. A touch on one changes the harp to it; beside each are the signs to
   * rename and to delete it. Below is what saves the harp that is set, unless it is saved already.
   * The dialog stays while favourites are saved, renamed and deleted.
   *
   * @return the dialog
   */
  AlertDialog manage() {
    LinearLayout list = Ui.column(activity);
    list.setPadding(Ui.dp(activity, 24), Ui.dp(activity, 8), Ui.dp(activity, 12), 0);
    rows = list;
    ScrollView scroll = new ScrollView(activity);
    scroll.addView(list);
    AlertDialog dialog =
        Ui.show(
            activity,
            new AlertDialog.Builder(activity)
                .setTitle(R.string.favs_manage)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.favs_add, null));
    // Set here and not with the builder, which would close the dialog on a touch.
    dialog
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setOnClickListener(v -> askToSave(() -> fill(dialog)));
    fill(dialog);
    return dialog;
  }

  /** The lines of the dialog that is open; for tests. */
  LinearLayout rows() {
    return rows;
  }

  private void fill(AlertDialog dialog) {
    LinearLayout list = rows;
    list.removeAllViews();
    boolean hasCurrent = false;
    for (Favorite favorite : all()) {
      boolean isCurrent = isCurrent(favorite);
      hasCurrent |= isCurrent;
      LinearLayout row = new LinearLayout(activity);
      row.setOrientation(LinearLayout.HORIZONTAL);
      row.setGravity(Gravity.CENTER_VERTICAL);

      // The harp that is set is the one in bold.
      TextView name = Ui.text(activity, label(favorite), false);
      name.setTypeface(Typeface.DEFAULT, isCurrent ? Typeface.BOLD : Typeface.NORMAL);
      name.setGravity(Gravity.CENTER_VERTICAL);
      name.setMinHeight(Ui.dp(activity, 48));
      name.setBackgroundResource(R.drawable.plain_button);
      name.setSelected(isCurrent);
      name.setOnClickListener(
          v -> {
            dialog.dismiss();
            apply(favorite);
          });
      row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

      row.addView(
          sign(R.drawable.ic_edit, R.string.favs_rename, label(favorite)),
          new LinearLayout.LayoutParams(Ui.dp(activity, 48), Ui.dp(activity, 48)));
      row.getChildAt(1).setOnClickListener(v -> askForName(favorite, () -> fill(dialog)));
      row.addView(
          sign(R.drawable.ic_delete, R.string.favs_delete, label(favorite)),
          new LinearLayout.LayoutParams(Ui.dp(activity, 48), Ui.dp(activity, 48)));
      row.getChildAt(2).setOnClickListener(v -> askToDelete(favorite, () -> fill(dialog)));
      list.addView(row, Ui.wide());
    }
    dialog
        .getButton(DialogInterface.BUTTON_NEUTRAL)
        .setVisibility(hasCurrent ? View.GONE : View.VISIBLE);
  }

  /** A sign to press in a line; a screen reader hears what it does and to which favourite. */
  private ImageButton sign(int picture, int does, String toWhat) {
    ImageButton button = new ImageButton(activity);
    button.setImageResource(picture);
    button.setImageTintList(
        android.content.res.ColorStateList.valueOf(activity.getColor(R.color.accent)));
    button.setBackgroundResource(R.drawable.plain_button);
    button.setContentDescription(activity.getString(does) + ": " + toWhat);
    button.setTooltipText(activity.getString(does));
    return button;
  }

  /** A field for a name in a dialog, with the keyboard open and the name selected. */
  private EditText nameField(String name) {
    EditText field = Ui.boxed(new EditText(activity));
    field.setId(FIELD);
    field.setSingleLine();
    field.setText(name);
    field.setSelectAllOnFocus(true);
    return field;
  }

  private AlertDialog showWithField(AlertDialog.Builder builder, EditText field) {
    FrameLayout holder = new FrameLayout(activity);
    int edge = Ui.dp(activity, 24);
    holder.setPadding(edge, Ui.dp(activity, 8), edge, 0);
    holder.addView(field);
    AlertDialog dialog = builder.setView(holder).create();
    if (dialog.getWindow() != null) {
      dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
    }
    Ui.show(activity, dialog);
    field.requestFocus();
    return dialog;
  }

  /**
   * Asks under which name to save the harp that is set; its tuning and key are proposed.
   *
   * @param then what to do when it is saved
   */
  void askToSave(Runnable then) {
    String tuning = currentTuning();
    String key = currentKey();
    String proposed = name(tuning, key);
    EditText field = nameField(proposed);
    showWithField(
        new AlertDialog.Builder(activity)
            .setTitle(R.string.favs_add)
            .setPositiveButton(
                android.R.string.ok,
                (dialog, which) -> {
                  String name = field.getText().toString().trim();
                  // Without a name of its own a favourite is called by its tuning and key.
                  String label = name.isEmpty() || name.equals(proposed) ? null : name;
                  if (!graph.favorites().isCurrentFavorite(tuning, null, key, HOLES)) {
                    graph.favorites().toggle(tuning, null, key, HOLES, label);
                    Toast.makeText(activity, R.string.favs_saved, Toast.LENGTH_SHORT).show();
                  }
                  then.run();
                })
            .setNegativeButton(android.R.string.cancel, null),
        field);
  }

  private void askForName(Favorite favorite, Runnable then) {
    EditText field = nameField(label(favorite));
    showWithField(
        new AlertDialog.Builder(activity)
            .setTitle(R.string.favs_rename)
            .setPositiveButton(
                android.R.string.ok,
                (dialog, which) -> {
                  String name = field.getText().toString().trim();
                  // An empty name gives the favourite back the name of its tuning and key.
                  graph.favorites().rename(favorite.id, name.isEmpty() ? null : name);
                  then.run();
                })
            .setNegativeButton(android.R.string.cancel, null),
        field);
  }

  private void askToDelete(Favorite favorite, Runnable then) {
    Ui.show(
        activity,
        new AlertDialog.Builder(activity)
            .setTitle(label(favorite))
            .setMessage(R.string.favs_delete_confirm)
            .setPositiveButton(
                R.string.favs_delete,
                (dialog, which) -> {
                  graph.favorites().remove(favorite.id);
                  Toast.makeText(activity, R.string.favs_removed, Toast.LENGTH_SHORT).show();
                  then.run();
                })
            .setNegativeButton(android.R.string.cancel, null));
  }
}
