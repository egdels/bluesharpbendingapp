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

import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.net.URI;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

/** The parts the screens are built from. How they look is in app.css. */
final class Ui {

  /** The widest a page of settings or texts becomes; wider windows show air beside it. */
  static final double PAGE_WIDTH = 640;

  /** What opens an address; replaced in tests. */
  static Consumer<String> opener = Ui::openWithTheSystem;

  private Ui() {}

  /** Runs on the thread of the interface: at once if called there, soon otherwise. */
  static void onFx(Runnable task) {
    if (Platform.isFxApplicationThread()) {
      task.run();
    } else {
      Platform.runLater(task);
    }
  }

  /** A line of text; muted for what explains, plain for what is said. */
  static Label text(String text, boolean isMuted) {
    Label label = new Label(text);
    label.setWrapText(true);
    if (isMuted) {
      label.getStyleClass().add("muted");
    }
    return label;
  }

  /** The heading of a group of settings. */
  static Label heading(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("heading");
    return label;
  }

  /** The one button of a screen that does its main thing. */
  static Button filled(String text) {
    Button button = new Button(text);
    button.getStyleClass().add("filled");
    button.setMaxWidth(Double.MAX_VALUE);
    return button;
  }

  /** A button that is only its words. */
  static Button quiet(String text) {
    Button button = new Button(text);
    button.getStyleClass().add("quiet");
    return button;
  }

  /** A button that is only a sign; what it does is said to a screen reader and on hovering. */
  static Button sign(Node picture, String does) {
    Button button = new Button();
    button.setGraphic(picture);
    button.getStyleClass().addAll("quiet", "sign");
    button.setAccessibleText(does);
    button.setTooltip(new javafx.scene.control.Tooltip(does));
    return button;
  }

  /** A sign drawn with lines on a field of 24 by 24. */
  static Node icon(String... paths) {
    Group group = new Group();
    for (String path : paths) {
      SVGPath line = new SVGPath();
      line.setContent(path);
      line.getStyleClass().add("icon");
      group.getChildren().add(line);
    }
    // Keeps the field although the lines do not reach its edges.
    StackPane field = new StackPane(group);
    field.setMinSize(24, 24);
    field.setPrefSize(24, 24);
    field.setMaxSize(24, 24);
    return field;
  }

  /** A sheet of paper on the screen that holds what belongs together. */
  static VBox card(Node... children) {
    VBox card = new VBox(children);
    card.getStyleClass().add("card");
    return card;
  }

  /** A line of a card: what it is about on the left, what sets it on the right. */
  static HBox row(String label, Node control) {
    Label name = new Label(label);
    name.setWrapText(true);
    name.setLabelFor(control);
    Region air = new Region();
    HBox.setHgrow(air, Priority.ALWAYS);
    HBox row = new HBox(12, name, air, control);
    row.setAlignment(Pos.CENTER_LEFT);
    row.getStyleClass().add("row");
    return row;
  }

  /** A column of a page, with the air between its parts. */
  static VBox column(Node... children) {
    VBox column = new VBox(children);
    column.getStyleClass().add("column");
    column.setMaxWidth(PAGE_WIDTH);
    return column;
  }

  /** A page that scrolls and keeps its column in the middle of a wide window. */
  static ScrollPane page(VBox column) {
    StackPane middle = new StackPane(column);
    middle.setAlignment(Pos.TOP_CENTER);
    middle.getStyleClass().add("page");
    ScrollPane scroll = new ScrollPane(middle);
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    return scroll;
  }

  /** Shows a page of the web, or writes a letter, with what the system has for it. */
  static void open(String address) {
    opener.accept(address);
  }

  private static void openWithTheSystem(String address) {
    Thread thread =
        new Thread(
            () -> {
              try {
                String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                if (os.contains("linux")) {
                  new ProcessBuilder("xdg-open", address).start();
                } else {
                  java.awt.Desktop.getDesktop().browse(new URI(address));
                }
              } catch (Exception e) {
                LoggingUtils.logWarning("Nothing opens " + address, e.getMessage());
              }
            },
            "open-address");
    thread.setDaemon(true);
    thread.start();
  }
}
