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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.app.AppWindow.Page;
import java.nio.file.Path;
import java.util.List;
import javafx.css.PseudoClass;
import javafx.scene.control.Button;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppWindowTest {

  @TempDir Path folder;
  private TestApp app;

  @BeforeEach
  void start() {
    app = TestApp.start(folder);
  }

  @AfterEach
  void stop() {
    app.stop();
  }

  private List<String> menu() {
    return Fx.call(
        () ->
            app.window.favoritesMenu().getItems().stream()
                .map(item -> item.getText() == null ? "-" : item.getText())
                .toList());
  }

  private void saveFavorite(String name) {
    Fx.run(() -> app.window.favorites().manage());
    app.press("favorites-save");
    if (name != null) {
      TextField field = app.find("favorite-name");
      Fx.run(() -> field.setText(name));
    }
    app.press("favorite-save-ok");
    Fx.until(() -> app.graph.favorites().load().size() == 1);
  }

  @Test
  void theAppStartsWithTheHarpAndListens() {
    assertEquals(Page.HARP, app.window.page());
    assertTrue(app.window.isHarpViewActive());
    assertTrue(app.microphone.isOpen);
    assertEquals("C4", app.window.harpScreen().note(1, 0).name());
    assertEquals("Richter • C", app.window.harpScreen().infoLine());
    assertTrue(
        Fx.call(
            () ->
                app.window
                    .tab(Page.HARP)
                    .getPseudoClassStates()
                    .contains(PseudoClass.getPseudoClass("current"))));
  }

  @Test
  void theTabsLeadToTheScreensAndTheControllersFillThem() {
    app.show(Page.SETTINGS);
    assertEquals(Page.SETTINGS, app.window.page());
    assertTrue(app.window.isHarpSettingsViewActive());
    assertTrue(app.window.isMicrophoneSettingsViewActive());
    assertTrue(app.window.isNoteSettingsViewActive());
    assertFalse(app.window.isHarpViewActive());
    Fx.until(() -> !app.window.settingsScreen().keys().view.getItems().isEmpty());
    assertEquals(
        app.graph.model().getStoredKeyIndex(),
        (int) Fx.call(() -> app.window.settingsScreen().keys().chosen()));
    assertEquals(
        2, (int) Fx.call(() -> app.window.settingsScreen().microphones().view.getItems().size()));

    app.show(Page.TRAINING);
    assertTrue(app.window.isTrainingViewActive());
    Fx.until(() -> !app.window.trainingScreen().trainings().view.getItems().isEmpty());

    app.show(Page.ABOUT);
    assertTrue(app.shows("about"));
    assertFalse(app.window.isTrainingViewActive());

    app.show(Page.HARP);
    assertTrue(app.shows("harp"));
  }

  @Test
  void aChoiceInTheSettingsChangesTheHarp() {
    app.show(Page.SETTINGS);
    Fx.until(() -> !app.window.settingsScreen().keys().view.getItems().isEmpty());
    int other = app.graph.model().getStoredKeyIndex() + 1;

    Fx.run(() -> app.window.settingsScreen().keys().chooseAsUser(other));
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == other);
    app.show(Page.HARP);

    Fx.until(() -> !"C4".equals(app.window.harpScreen().note(1, 0).name()));
  }

  @Test
  void leavingTheTrainingEndsIt() {
    app.show(Page.TRAINING);
    app.press("training-start");
    Fx.until(() -> app.window.trainingScreen().isRunning());

    app.show(Page.HARP);

    assertFalse(Fx.call(() -> app.window.trainingScreen().isRunning()));
  }

  @Test
  void theMenuLeadsToTheFavoritesAndListsThem() {
    assertEquals(List.of("Manage favorites"), menu());

    saveFavorite(null);

    assertEquals("Richter • C", menu().get(0));
    assertEquals("Manage favorites", menu().get(menu().size() - 1));
  }

  @Test
  void theSheetSavesTheHarpUnderTheProposedNameAndStaysOpen() {
    Fx.run(() -> app.window.favorites().manage());
    assertTrue(app.shows("favorites-empty"));
    app.press("favorites-save");
    TextField field = app.find("favorite-name");
    assertEquals("Richter • C", Fx.call(field::getText));

    app.press("favorite-save-ok");
    Fx.until(() -> app.graph.favorites().load().size() == 1);

    assertTrue(app.shows("favorites"), "the sheet stays");
    assertFalse(app.shows("favorite-save"));
    assertNull(app.graph.favorites().load().get(0).label, "called by its tuning and key");
    VBox rows = app.find("favorites-rows");
    assertEquals(1, (int) Fx.call(() -> rows.getChildren().size()));
    Button save = app.find("favorites-save");
    assertFalse(Fx.call(save::isVisible), "saved already: nothing to save");
  }

  /** Whether a line of the favourites lies in what the list shows, not below its edge. */
  private boolean isSeen(String id) {
    javafx.scene.Node name = app.find(id);
    VBox rows = app.find("favorites-rows");
    return Fx.call(
        () -> {
          javafx.geometry.Bounds line = name.localToScene(name.getBoundsInLocal());
          // The lines are cut to their parent, which is what the list shows of them.
          javafx.scene.Node shown = rows.getParent();
          javafx.geometry.Bounds seen = shown.localToScene(shown.getLayoutBounds());
          return line.getHeight() > 10
              && seen.getMinY() <= line.getMinY() + 0.5
              && seen.getMaxY() >= line.getMaxY() - 0.5;
        });
  }

  @Test
  void theWordsOfAnEmptyListAreSeenInFull() {
    Fx.run(() -> app.window.favorites().manage());
    Fx.settle();

    // They are broken into two lines, and the list is as high as both.
    assertTrue(isSeen("favorites-empty"));
  }

  @Test
  void aSavedFavoriteIsSeenInTheSheetAtOnce() {
    saveFavorite(null);
    Fx.settle();
    assertTrue(isSeen("favorite-0"), "the first, right after it was saved");

    // A second one, for another key.
    app.press("favorites-ok");
    int key = app.graph.model().getStoredKeyIndex();
    Fx.run(() -> app.graph.harp().handleKeySelection(key + 1));
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == key + 1);
    Fx.run(() -> app.window.favorites().manage());
    Fx.settle();
    assertTrue(isSeen("favorite-0"), "the first, when the sheet is opened again");

    app.press("favorites-save");
    app.press("favorite-save-ok");
    Fx.until(() -> app.graph.favorites().load().size() == 2);
    Fx.settle();
    assertTrue(isSeen("favorite-0"), "the first, after the second was saved");
    assertTrue(isSeen("favorite-1"), "the second, right after it was saved");
  }

  @Test
  void aFavoriteCanBeSavedUnderAnotherName() {
    saveFavorite("Blues in C");

    assertEquals("Blues in C", app.graph.favorites().load().get(0).label);
    assertEquals("Blues in C", menu().get(0));
  }

  @Test
  void aFavoriteChangesTheHarpAndShowsIt() {
    saveFavorite(null);
    app.press("favorites-ok");
    int saved = app.graph.model().getStoredKeyIndex();
    Fx.run(() -> app.graph.harp().handleKeySelection(saved + 1));
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == saved + 1);
    app.show(Page.SETTINGS);

    MenuItem first = Fx.call(() -> app.window.favoritesMenu().getItems().get(0));
    Fx.run(first::fire);
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == saved);

    assertEquals(Page.HARP, app.window.page());
    Fx.until(() -> "C4".equals(app.window.harpScreen().note(1, 0).name()));
  }

  @Test
  void aClickOnAFavoriteInTheSheetChangesTheHarpAtOnce() {
    saveFavorite(null);
    app.press("favorites-ok");
    int saved = app.graph.model().getStoredKeyIndex();
    Fx.run(() -> app.graph.harp().handleKeySelection(saved + 1));
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == saved + 1);

    Fx.run(() -> app.window.favorites().manage());
    Button save = app.find("favorites-save");
    assertTrue(Fx.call(save::isVisible), "another harp is set: it can be saved");
    app.press("favorite-0");

    assertFalse(app.shows("favorites"));
    Fx.until(() -> app.graph.model().getStoredKeyIndex() == saved);
  }

  @Test
  void favoritesAreRenamedAndDeletedInTheSheet() {
    saveFavorite(null);

    app.press("favorite-0-rename");
    TextField field = app.find("favorite-name");
    Fx.run(() -> field.setText("Mine"));
    app.press("favorite-rename-ok");
    Fx.until(() -> "Mine".equals(app.graph.favorites().load().get(0).label));
    Button name = app.find("favorite-0");
    assertEquals("Mine", Fx.call(name::getText));

    // The question names the favourite, and its button says what it does.
    app.press("favorite-0-delete");
    assertTrue(app.shows("favorite-delete"));
    Button delete = app.find("favorite-delete-ok");
    assertEquals("Delete favorite", Fx.call(delete::getText));
    app.press("favorite-delete-ok");
    Fx.until(() -> app.graph.favorites().load().isEmpty());

    assertTrue(app.shows("favorites"));
    assertTrue(app.shows("favorites-empty"));
  }

  @Test
  void aSheetHoldsTheWindowAndEscapeClosesIt() {
    Sheet sheet = Fx.call(() -> app.window.favorites().manage());
    assertTrue(Fx.call(() -> app.window.root.getChildren().get(0).isDisabled()));
    assertNotNull(Fx.call(() -> sheet.button("favorites-ok")));

    Fx.run(
        () ->
            app.window
                .root
                .lookup("#favorites")
                .fireEvent(
                    new KeyEvent(
                        KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false)));

    assertFalse(Fx.call(sheet::isOpen));
    assertFalse(app.shows("favorites"));
    assertFalse(Fx.call(() -> app.window.root.getChildren().get(0).isDisabled()));
  }
}
