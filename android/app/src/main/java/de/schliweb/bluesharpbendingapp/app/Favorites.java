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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.favorites.Favorite;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.util.List;

/**
 * The favourites: pairs of tuning and key to change to with one touch. They are in the menu of the
 * top line; this is what can be done with them: save or remove the harp that is set, change to a
 * favourite, rename one, delete one.
 */
final class Favorites {

  /** The holes of the harps the app knows; part of what makes a favourite. */
  private static final Integer HOLES = 10;

  private final Activity activity;
  private final AppGraph graph;
  private final Runnable onChanged;

  /**
   * Creates the favourites of a window.
   *
   * @param activity the activity that shows the questions
   * @param graph the application's parts
   * @param onChanged what to do when the favourites or the harp have changed
   */
  Favorites(Activity activity, AppGraph graph, Runnable onChanged) {
    this.activity = activity;
    this.graph = graph;
    this.onChanged = onChanged;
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

  /** Whether the harp that is set is a favourite. */
  boolean isCurrentFavorite() {
    try {
      return graph.favorites().isCurrentFavorite(currentTuning(), null, currentKey(), HOLES);
    } catch (RuntimeException e) {
      LoggingUtils.logError("Reading the favourites failed", e);
      return false;
    }
  }

  /** The name of a favourite: the one it was given, else its tuning and key. */
  static String label(Favorite favorite) {
    if (favorite.label != null && !favorite.label.isEmpty()) {
      return favorite.label;
    }
    String tuning = favorite.tuningId != null ? favorite.tuningId : "";
    String key = favorite.key != null ? favorite.key : "";
    return tuning + " • " + key;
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
      onChanged.run();
    } catch (RuntimeException e) {
      LoggingUtils.logError("Applying a favourite failed", e);
    }
  }

  /** Saves the harp that is set as a favourite, or removes it if it is one. */
  void toggleCurrent() {
    try {
      Favorite created = graph.favorites().toggle(currentTuning(), null, currentKey(), HOLES, null);
      Toast.makeText(
              activity,
              created != null ? R.string.favs_saved : R.string.favs_removed,
              Toast.LENGTH_SHORT)
          .show();
      onChanged.run();
    } catch (RuntimeException e) {
      LoggingUtils.logError("Changing a favourite failed", e);
    }
  }

  /** Shows all favourites to choose one to rename or delete. */
  void manage() {
    List<Favorite> list = all();
    CharSequence[] names = new CharSequence[list.size()];
    for (int i = 0; i < names.length; i++) {
      names[i] = label(list.get(i));
    }
    new AlertDialog.Builder(activity)
        .setTitle(R.string.favs_manage)
        .setItems(names, (dialog, which) -> askWhatToDoWith(list.get(which)))
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  /** Asks whether to rename or to delete a favourite. */
  void askWhatToDoWith(Favorite favorite) {
    CharSequence[] choices = {
      activity.getString(R.string.favs_rename), activity.getString(R.string.favs_delete)
    };
    new AlertDialog.Builder(activity)
        .setTitle(label(favorite))
        .setItems(
            choices,
            (dialog, which) -> {
              if (which == 0) {
                askForName(favorite);
              } else {
                askToDelete(favorite);
              }
            })
        .show();
  }

  private void askForName(Favorite favorite) {
    EditText field = Ui.boxed(new EditText(activity));
    field.setSingleLine();
    field.setText(label(favorite));
    field.setSelectAllOnFocus(true);
    FrameLayout holder = new FrameLayout(activity);
    int edge = Ui.dp(activity, 24);
    holder.setPadding(edge, Ui.dp(activity, 8), edge, 0);
    holder.addView(field);
    new AlertDialog.Builder(activity)
        .setTitle(R.string.favs_rename)
        .setView(holder)
        .setPositiveButton(
            android.R.string.ok,
            (dialog, which) -> {
              String name = field.getText().toString().trim();
              if (!name.isEmpty()) {
                graph.favorites().rename(favorite.id, name);
                onChanged.run();
              }
            })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }

  private void askToDelete(Favorite favorite) {
    new AlertDialog.Builder(activity)
        .setTitle(R.string.favs_delete)
        .setMessage(R.string.favs_delete_confirm)
        .setPositiveButton(
            android.R.string.ok,
            (dialog, which) -> {
              graph.favorites().remove(favorite.id);
              onChanged.run();
            })
        .setNegativeButton(android.R.string.cancel, null)
        .show();
  }
}
