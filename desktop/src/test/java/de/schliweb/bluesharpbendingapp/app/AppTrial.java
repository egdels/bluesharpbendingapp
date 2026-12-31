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

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import de.schliweb.bluesharpbendingapp.app.AppWindow.Page;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A walk through the whole app that leaves a picture of every screen and sheet, light and dark, to
 * look at. Runs only when asked for: {@code ./gradlew :desktop:test --tests '*AppTrial'
 * -Ptrial=<folder> [-Ptrial.language=de]}. No window is shown.
 */
class AppTrial {

  @TempDir Path folder;
  private Path pictures;
  private TestApp app;
  private String suffix;

  private void picture(String name) {
    Fx.settle();
    Fx.picture(app.scene, pictures.resolve(name + suffix + ".png"));
  }

  @Test
  void walk() throws Exception {
    String target = System.getProperty("letsbend.trial");
    assumeTrue(target != null && !target.isBlank());
    pictures = Files.createDirectories(Path.of(target));
    Locale language = Locale.forLanguageTag(System.getProperty("letsbend.trial.language", "de"));
    Locale.setDefault(language);
    for (boolean isDark : new boolean[] {false, true}) {
      suffix = isDark ? "_dark" : "_light";
      app = TestApp.start(Files.createDirectories(folder.resolve(suffix)), language, isDark);
      try {
        walkThrough();
      } finally {
        app.stop();
      }
    }
  }

  private void walkThrough() {
    HarpScreen harp = app.window.harpScreen();
    picture("01_harp");
    harp.getHarpViewElement(4, 1).update(-18);
    harp.getHarpViewElement(5, 0).update(4);
    harp.getHarpViewElement(5, 0).highlightAsChord();
    harp.getHarpViewElement(6, 0).update(-3);
    harp.getHarpViewElement(6, 0).highlightAsChord();
    picture("02_harp_sounding");
    Fx.run(() -> harp.enlarge(harp.note(4, 1)));
    picture("03_harp_large");
    Fx.run(harp::shrink);
    harp.getHarpViewElement(4, 1).clear();
    harp.getHarpViewElement(5, 0).clear();
    harp.getHarpViewElement(6, 0).clear();

    app.show(Page.TRAINING);
    picture("04_training");
    app.press("training-start");
    Fx.until(() -> app.window.trainingScreen().isRunning());
    app.window.trainingScreen().getActualHarpViewElement().update(23);
    picture("05_training_running");
    app.press("training-start");

    app.show(Page.SETTINGS);
    app.window.settingsScreen().setFrequency(440);
    app.window.settingsScreen().setVolume(0.21);
    picture("06_settings");

    app.show(Page.ABOUT);
    picture("07_about");
    app.press("about-guide");
    picture("07_help");
    app.press("help-ok");
    app.press("about-privacy");
    picture("07_privacy");
    app.press("privacy-ok");
    app.press("about-licenses");
    picture("08_licenses");
    app.press("license-4");
    picture("09_license");
    app.press("license-ok");
    app.press("licenses-ok");

    app.show(Page.HARP);
    Fx.run(() -> app.window.favorites().manage());
    picture("10_favorites_empty");
    app.press("favorites-save");
    picture("11_favorite_save");
    app.press("favorite-save-ok");
    Fx.until(() -> app.graph.favorites().load().size() == 1);
    Fx.run(() -> app.graph.harp().handleKeySelection(app.graph.model().getStoredKeyIndex() + 3));
    TestApp.sleep();
    Fx.run(() -> app.graph.harp().initNotes());
    app.press("favorites-save");
    TextField name = app.find("favorite-name");
    Fx.run(() -> name.setText("Irish Session"));
    app.press("favorite-save-ok");
    Fx.until(() -> app.graph.favorites().load().size() == 2);
    picture("12_favorites");
    app.press("favorite-0-rename");
    picture("13_favorite_rename");
    app.press("favorite-rename-cancel");
    app.press("favorite-0-delete");
    picture("14_favorite_delete");
    app.press("favorite-delete-cancel");
    app.press("favorites-ok");
    assertTrue(app.shows("harp"));
    picture("15_harp_other_key");
  }
}
