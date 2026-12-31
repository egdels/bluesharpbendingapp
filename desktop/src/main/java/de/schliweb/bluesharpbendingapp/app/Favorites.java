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

import de.schliweb.bluesharpbendingapp.favorites.Favorite;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.utils.HarpNames;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * The favourites: pairs of tuning and key to change to with one click. The menu of the top line
 * lists them, and one sheet does everything else: save the harp that is set, change to a favourite,
 * rename one, delete one.
 */
final class Favorites {

  /** The holes of the harps the app knows; part of what makes a favourite. */
  private static final Integer HOLES = 10;

  /** The height of the list from which it scrolls. */
  private static final double MAX_HEIGHT = 320;

  private static final String[] EDIT = {
    "M4.5,19.5 L5.3,15.6 L15.9,5 a1.6,1.6 0 0 1 2.3,0 l0.8,0.8 a1.6,1.6 0 0 1 0,2.3 L8.4,18.7 Z",
    "M14,7 L17,10"
  };

  private static final String[] DELETE = {
    "M4.5,7 h15",
    "M9.5,7 V5 a1,1 0 0 1 1,-1 h3 a1,1 0 0 1 1,1 v2",
    "M6.5,7 l0.8,11.6 a1.5,1.5 0 0 0 1.5,1.4 h6.4 a1.5,1.5 0 0 0 1.5,-1.4 L17.5,7",
    "M10,11 v5.5",
    "M14,11 v5.5"
  };

  private final StackPane layers;
  private final AppGraph graph;
  private final Runnable onApplied;

  /**
   * Creates the favourites of a window.
   *
   * @param layers where the window's sheets are shown
   * @param graph the app's parts
   * @param onApplied what to do when the harp was changed to a favourite
   */
  Favorites(StackPane layers, AppGraph graph, Runnable onApplied) {
    this.layers = layers;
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
        if (value.trim().equalsIgnoreCase(values[i])) {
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

  // ---- The sheet

  /**
   * Shows the favourites. A click on one changes the harp to it; beside each are the signs to
   * rename and to delete it. Below is what saves the harp that is set, unless it is saved already.
   * The sheet stays while favourites are saved, renamed and deleted.
   *
   * @return the sheet
   */
  Sheet manage() {
    VBox rows = new VBox();
    rows.setId("favorites-rows");
    // As high as its lines, up to a height from which it scrolls. Asked of the lines themselves
    // whenever the sheet is laid out: the height they have at the moment lags a step behind, and a
    // favourite just saved was hidden below the edge.
    ScrollPane scroll =
        new ScrollPane(rows) {
          @Override
          public javafx.geometry.Orientation getContentBias() {
            // The height follows from the width: a line of words that is broken is higher.
            return javafx.geometry.Orientation.HORIZONTAL;
          }

          @Override
          protected double computePrefHeight(double width) {
            double inside = width < 0 ? -1 : width - snappedLeftInset() - snappedRightInset() - 2;
            double lines = rows.prefHeight(inside) + snappedTopInset() + snappedBottomInset() + 2;
            return Math.min(MAX_HEIGHT, Math.ceil(lines));
          }
        };
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setMinHeight(0);
    Sheet sheet = new Sheet(layers, "favorites", Texts.get("favorites.title"), scroll).width(440);
    Button save = sheet.lasting("favorites-save", Texts.get("favorites.save"), null);
    save.setOnAction(event -> askToSave(() -> fill(sheet, rows, save)));
    sheet.air().button("favorites-ok", Texts.get("dialog.ok"), true, null);
    fill(sheet, rows, save);
    return sheet.show();
  }

  private void fill(Sheet sheet, VBox rows, Button save) {
    rows.getChildren().clear();
    boolean hasCurrent = false;
    int place = 0;
    for (Favorite favorite : all()) {
      boolean isCurrent = isCurrent(favorite);
      hasCurrent |= isCurrent;
      String id = "favorite-" + place++;

      // The harp that is set is the one in bold.
      Button name = Ui.quiet(label(favorite));
      name.setId(id);
      name.getStyleClass().add("favorite");
      if (isCurrent) {
        name.getStyleClass().add("current");
      }
      name.setMaxWidth(Double.MAX_VALUE);
      name.setAlignment(Pos.CENTER_LEFT);
      name.setOnAction(
          event -> {
            sheet.close();
            apply(favorite);
          });
      HBox.setHgrow(name, Priority.ALWAYS);

      Button rename =
          Ui.sign(Ui.icon(EDIT), Texts.get("favorites.rename") + ": " + label(favorite));
      rename.setId(id + "-rename");
      rename.setOnAction(event -> askForName(favorite, () -> fill(sheet, rows, save)));
      Button delete =
          Ui.sign(Ui.icon(DELETE), Texts.get("favorites.delete") + ": " + label(favorite));
      delete.setId(id + "-delete");
      delete.setOnAction(event -> askToDelete(favorite, () -> fill(sheet, rows, save)));

      HBox row = new HBox(4, name, rename, delete);
      row.setAlignment(Pos.CENTER_LEFT);
      rows.getChildren().add(row);
    }
    if (rows.getChildren().isEmpty()) {
      Label none = Ui.text(Texts.get("favorites.empty"), true);
      none.setMinHeight(Region.USE_PREF_SIZE);
      none.setId("favorites-empty");
      rows.getChildren().add(none);
    }
    save.setVisible(!hasCurrent);
    save.setManaged(!hasCurrent);
  }

  /** A field for a name, with the name in it selected, so that typing replaces it. */
  private static TextField nameField(String id, String name) {
    TextField field = new TextField(name);
    field.setId(id);
    field.selectAll();
    return field;
  }

  /**
   * Asks under which name to save the harp that is set; its tuning and key are proposed.
   *
   * @param then what to do when it is saved
   * @return the sheet
   */
  Sheet askToSave(Runnable then) {
    String tuning = currentTuning();
    String key = currentKey();
    String proposed = name(tuning, key);
    TextField field = nameField("favorite-name", proposed);
    return new Sheet(layers, "favorite-save", Texts.get("favorites.save"), field)
        .width(380)
        .air()
        .button("favorite-save-cancel", Texts.get("dialog.cancel"), false, null)
        .button(
            "favorite-save-ok",
            Texts.get("dialog.ok"),
            true,
            () -> {
              String name = field.getText().trim();
              // Without a name of its own a favourite is called by its tuning and key.
              String label = name.isEmpty() || name.equals(proposed) ? null : name;
              if (!graph.favorites().isCurrentFavorite(tuning, null, key, HOLES)) {
                graph.favorites().toggle(tuning, null, key, HOLES, label);
              }
              then.run();
            })
        .show()
        .focus(field);
  }

  private Sheet askForName(Favorite favorite, Runnable then) {
    TextField field = nameField("favorite-name", label(favorite));
    return new Sheet(layers, "favorite-rename", Texts.get("favorites.rename"), field)
        .width(380)
        .air()
        .button("favorite-rename-cancel", Texts.get("dialog.cancel"), false, null)
        .button(
            "favorite-rename-ok",
            Texts.get("dialog.ok"),
            true,
            () -> {
              String name = field.getText().trim();
              // An empty name gives the favourite back the name of its tuning and key.
              graph.favorites().rename(favorite.id, name.isEmpty() ? null : name);
              then.run();
            })
        .show()
        .focus(field);
  }

  private Sheet askToDelete(Favorite favorite, Runnable then) {
    Label question = Ui.text(Texts.get("favorites.delete.confirm"), false);
    return new Sheet(layers, "favorite-delete", label(favorite), question)
        .width(380)
        .air()
        .button("favorite-delete-cancel", Texts.get("dialog.cancel"), true, null)
        .button(
            "favorite-delete-ok",
            Texts.get("favorites.delete"),
            false,
            () -> {
              graph.favorites().remove(favorite.id);
              then.run();
            })
        .show();
  }
}
