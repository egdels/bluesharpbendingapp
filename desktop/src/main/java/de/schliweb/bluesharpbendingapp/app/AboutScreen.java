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

import de.schliweb.bluesharpbendingapp.service.VersionService;
import de.schliweb.bluesharpbendingapp.support.SupportLinks;
import de.schliweb.bluesharpbendingapp.utils.LicenseTexts;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import de.schliweb.bluesharpbendingapp.utils.Manual;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * What the app is: its name and version, where its guide and its newest version are, how to reach
 * its author and to support the work, and the licences of what it is made of.
 */
final class AboutScreen {

  private static final String DOWNLOAD = "https://www.letsbend.de/";
  private static final String MAIL = "mailto:christian.kierdorf@schliweb.de?subject=";

  /** Where the help files are among the resources. */
  static final String HELP = "/help/";

  /** Where the licence texts are among the resources. */
  static final String LICENSES = "/licenses/";

  final ScrollPane root;

  private final StackPane layers;
  private final Button update = Ui.quiet(Texts.get("about.update.button"));
  private final Label updateResult = Ui.text("", true);

  /** Asks the host which version is the newest; replaced in tests. */
  Supplier<String> newestVersion = VersionService::getVersionFromHost;

  AboutScreen(StackPane layers) {
    this.layers = layers;
    VBox card = Ui.card();
    card.getStyleClass().add("about");
    card.setAlignment(Pos.TOP_CENTER);

    InputStream picture = AboutScreen.class.getResourceAsStream("/images/ic_about.png");
    if (picture != null) {
      // The sign is white: it stands on a field of the app's colour, light or dark.
      // The picture holds the harp alone, in more points than are shown, for sharp screens.
      ImageView harp = new ImageView(new Image(picture));
      harp.setPreserveRatio(true);
      harp.setSmooth(true);
      harp.setFitWidth(84);
      StackPane sign = new StackPane(harp);
      sign.setMinSize(108, 108);
      sign.getStyleClass().add("logo");
      sign.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
      card.getChildren().add(sign);
    }
    Label name = new Label("Let's Bend");
    name.getStyleClass().add("app-name");
    Label description = Ui.text(Texts.get("about.description"), true);
    Label versionLine = Ui.text(Texts.get("about.version", version()), true);
    versionLine.setId("about-version");
    card.getChildren().addAll(name, description, versionLine);

    card.getChildren().add(link("about-guide", Texts.get("about.userguide"), this::showHelp));
    update.setId("about-update");
    update.setOnAction(event -> checkForUpdate());
    updateResult.setId("about-update-result");
    updateResult.setVisible(false);
    updateResult.setManaged(false);
    card.getChildren().addAll(update, updateResult);
    card.getChildren()
        .addAll(
            link("about-download", Texts.get("about.download"), () -> Ui.open(DOWNLOAD)),
            link("about-mail", Texts.get("about.mail"), () -> Ui.open(MAIL + mailSubject())),
            link(
                "about-support",
                Texts.get("about.support"),
                () -> Ui.open(SupportLinks.DONATE_URI.toString())),
            link("about-privacy", Texts.get("about.privacy"), this::showPrivacy),
            link("about-licenses", Texts.get("about.licenses"), this::showLicenses));

    root = Ui.page(Ui.column(card));
    root.setId("about");
  }

  private static Button link(String id, String text, Runnable does) {
    Button button = Ui.quiet(text);
    button.setId(id);
    button.setOnAction(event -> does.run());
    return button;
  }

  /** The version of the app; "dev" when it runs from its classes and not from its package. */
  static String version() {
    String version = AboutScreen.class.getPackage().getImplementationVersion();
    return version != null ? version : "dev";
  }

  private static String mailSubject() {
    return "BluesHarpBendingApp%20" + version();
  }

  // ---- The newest version

  private void say(String text) {
    updateResult.setText(text);
    updateResult.setVisible(true);
    updateResult.setManaged(true);
  }

  /** Asks the host for the newest version and says how the one that runs compares. */
  void checkForUpdate() {
    update.setDisable(true);
    say(Texts.get("about.update.checking"));
    Thread thread =
        new Thread(
            () -> {
              String newest;
              try {
                newest = newestVersion.get();
              } catch (RuntimeException e) {
                LoggingUtils.logWarning("The newest version cannot be asked for", e.getMessage());
                newest = null;
              }
              String found = plain(newest);
              Ui.onFx(
                  () -> {
                    if (found == null) {
                      say(Texts.get("about.update.failed"));
                    } else if (found.equals(version())) {
                      say(Texts.get("about.update.uptodate", found));
                    } else {
                      say(Texts.get("about.update.available", found));
                    }
                    update.setDisable(false);
                  });
            },
            "update-check");
    thread.setDaemon(true);
    thread.start();
  }

  /** A version without the "v" the host puts before it, so that "v3.9.0" is 3.9.0. */
  static String plain(String version) {
    if (version == null) {
      return null;
    }
    String trimmed = version.trim();
    return trimmed.startsWith("v") || trimmed.startsWith("V") ? trimmed.substring(1) : trimmed;
  }

  /** What the check for a newer version said; for tests. */
  String updateResult() {
    return updateResult.getText();
  }

  // ---- The help

  /**
   * Reads the help or the privacy policy in a language, or in English if there is none in it; null
   * if the app does not carry it at all.
   *
   * @param name {@link Manual#HELP} or {@link Manual#PRIVACY}
   */
  static Manual manual(String name, String language) {
    for (String file : Manual.files(name, language)) {
      try (InputStream in = AboutScreen.class.getResourceAsStream(HELP + file)) {
        if (in != null) {
          String title = Texts.get(Manual.HELP.equals(name) ? "about.userguide" : "about.privacy");
          return Manual.read(new String(in.readAllBytes(), StandardCharsets.UTF_8), title);
        }
      } catch (IOException e) {
        LoggingUtils.logError("The help cannot be read: " + file, e);
      }
    }
    return null;
  }

  /**
   * Shows the help.
   *
   * @return the sheet; null if the app carries no help
   */
  Sheet showHelp() {
    return show(Manual.HELP, "help");
  }

  /**
   * Shows the privacy policy of the apps.
   *
   * @return the sheet; null if the app does not carry it
   */
  Sheet showPrivacy() {
    return show(Manual.PRIVACY, "privacy");
  }

  private Sheet show(String name, String id) {
    Manual manual = manual(name, Texts.language());
    if (manual == null) {
      return null;
    }
    VBox words = new VBox();
    words.setId(id + "-words");
    words.getStyleClass().add("help");
    for (Manual.Block block : manual.blocks()) {
      if (block.kind() == Manual.Kind.HEADING) {
        Label heading = new Label(block.text());
        heading.getStyleClass().add("help-heading");
        heading.setWrapText(true);
        words.getChildren().add(heading);
        continue;
      }
      TextFlow flow = new TextFlow();
      boolean isItem = block.kind() == Manual.Kind.ITEM;
      flow.getStyleClass().add(isItem ? "help-item" : "help-paragraph");
      if (isItem) {
        flow.getChildren().add(helpText("\u2022  ", false));
      }
      for (Manual.Words part : block.words()) {
        flow.getChildren().add(helpText(part.text(), part.strong()));
      }
      words.getChildren().add(flow);
    }
    ScrollPane scroll = new ScrollPane(words);
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    return new Sheet(layers, id, manual.title(), scroll)
        .width(620)
        .tall()
        .air()
        .button(id + "-ok", Texts.get("dialog.ok"), true, null)
        .show();
  }

  private static Text helpText(String text, boolean isStrong) {
    Text node = new Text(text);
    node.getStyleClass().add(isStrong ? "help-strong" : "help-text");
    return node;
  }

  // ---- The licences

  /** Reads a licence text; null if the app does not carry it. */
  static String read(String file) {
    try (InputStream in = AboutScreen.class.getResourceAsStream(LICENSES + file)) {
      return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      LoggingUtils.logError("The licence cannot be read: " + file, e);
      return null;
    }
  }

  /**
   * Lists the licences; a click on one shows its text.
   *
   * @return the sheet
   */
  Sheet showLicenses() {
    VBox list = new VBox();
    Sheet sheet = new Sheet(layers, "licenses", Texts.get("about.licenses"), list).width(440);
    int place = 0;
    for (var entry : LicenseTexts.DESKTOP_TITLES.entrySet()) {
      String text = read(entry.getKey());
      if (text == null) {
        continue;
      }
      Button title = Ui.quiet(entry.getValue());
      title.setId("license-" + place++);
      title.getStyleClass().add("favorite");
      title.setMaxWidth(Double.MAX_VALUE);
      title.setAlignment(Pos.CENTER_LEFT);
      title.setOnAction(
          event -> {
            sheet.close();
            showLicense(entry.getValue(), text);
          });
      list.getChildren().add(title);
    }
    sheet.air().button("licenses-ok", Texts.get("dialog.ok"), true, null);
    return sheet.show();
  }

  private void showLicense(String title, String text) {
    Label words = Ui.text(LicenseTexts.readable(text), false);
    words.setId("license-words");
    words.getStyleClass().add("license");
    ScrollPane scroll = new ScrollPane(words);
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    // Closing a text leads back to the list, from which it was chosen.
    new Sheet(layers, "license", title, scroll)
        .width(600)
        .tall()
        .air()
        .button("license-ok", Texts.get("dialog.ok"), true, null)
        .onClosed(this::showLicenses)
        .show();
  }
}
