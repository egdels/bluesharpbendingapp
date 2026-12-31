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
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.app.AppWindow.Page;
import de.schliweb.bluesharpbendingapp.utils.LicenseTexts;
import de.schliweb.bluesharpbendingapp.utils.Manual;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AboutScreenTest {

  @TempDir Path folder;
  private TestApp app;
  private final List<String> opened = new ArrayList<>();

  @BeforeEach
  void start() {
    Ui.opener = opened::add;
    app = TestApp.start(folder);
    app.show(Page.ABOUT);
  }

  @AfterEach
  void stop() {
    app.stop();
  }

  @Test
  void theLinksOpenTheirAddresses() {
    app.press("about-download");
    app.press("about-mail");
    app.press("about-support");

    assertEquals(3, opened.size());
    assertEquals("https://www.letsbend.de/", opened.get(0));
    assertTrue(opened.get(1).startsWith("mailto:"), opened.get(1));
    assertTrue(opened.get(2).startsWith("https://"), opened.get(2));
    Label version = app.find("about-version");
    assertEquals("Version: dev", Fx.call(version::getText));
  }

  @Test
  void theHelpIsShownInTheAppAndOpensNoAddress() {
    app.press("about-guide");

    assertTrue(app.shows("help"));
    assertTrue(opened.isEmpty());
    VBox words = app.find("help-words");
    Manual manual = AboutScreen.manual(Manual.HELP, "");
    assertEquals("Let's Bend Help", manual.title());
    assertEquals(manual.blocks().size(), Fx.call(() -> words.getChildren().size()));
    app.press("help-ok");
    assertFalse(app.shows("help"));
  }

  @Test
  void theHelpComesInTheLanguageOfTheInterfaceOrInEnglish() {
    assertEquals("Let's Bend Hilfe", AboutScreen.manual(Manual.HELP, "de").title());
    // A language the help is not written in yet.
    assertEquals("Let's Bend Help", AboutScreen.manual(Manual.HELP, "xx").title());
  }

  @Test
  void thePrivacyPolicyIsShownInTheAppAndOpensNoAddress() {
    app.press("about-privacy");

    assertTrue(app.shows("privacy"));
    assertTrue(opened.isEmpty());
    VBox words = app.find("privacy-words");
    Manual manual = AboutScreen.manual(Manual.PRIVACY, "");
    assertEquals("Privacy Policy of the Let's Bend Apps", manual.title());
    assertEquals(manual.blocks().size(), Fx.call(() -> words.getChildren().size()));
    assertEquals(
        "Datenschutzerklärung der Let's-Bend-Apps",
        AboutScreen.manual(Manual.PRIVACY, "de").title());
    app.press("privacy-ok");
    assertFalse(app.shows("privacy"));
  }

  @Test
  void theCheckSaysWhetherThereIsANewerVersion() {
    AboutScreen about = app.window.aboutScreen();

    about.newestVersion = () -> "v99.0.0";
    app.press("about-update");
    Fx.until(() -> about.updateResult().contains("99.0.0"));
    assertEquals("New version available: 99.0.0", Fx.call(about::updateResult));

    // The host writes a "v" before the version; it is the same version all the same.
    about.newestVersion = () -> "v" + AboutScreen.version();
    app.press("about-update");
    Fx.until(() -> about.updateResult().startsWith("You are up to date"));

    about.newestVersion = () -> null;
    app.press("about-update");
    Fx.until(() -> about.updateResult().startsWith("Version check failed"));
    Button update = app.find("about-update");
    assertFalse(Fx.call(update::isDisabled));
  }

  @Test
  void everyLicenceTheAppCarriesCanBeRead() {
    for (String file : LicenseTexts.DESKTOP_TITLES.keySet()) {
      String text = AboutScreen.read(file);
      assertNotNull(text, file);
      assertTrue(text.length() > 200, file);
    }

    app.press("about-licenses");
    assertTrue(app.shows("licenses"));
    Button last = app.find("license-" + (LicenseTexts.DESKTOP_TITLES.size() - 1));
    assertEquals(
        "JavaFX and Java runtime – GPL 2 with Classpath Exception", Fx.call(last::getText));

    app.press("license-" + (LicenseTexts.DESKTOP_TITLES.size() - 1));
    assertFalse(app.shows("licenses"));
    Label words = app.find("license-words");
    assertTrue(Fx.call(words::getText).contains("CLASSPATH"));

    // Closing a text leads back to the list.
    app.press("license-ok");
    assertTrue(app.shows("licenses"));
    app.press("licenses-ok");
    assertFalse(app.shows("licenses"));
    assertFalse(app.shows("license"));
  }
}
