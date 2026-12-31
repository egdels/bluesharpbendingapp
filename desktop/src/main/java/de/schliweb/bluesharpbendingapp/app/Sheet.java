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

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * A dialog inside the window: a sheet over what is shown, which is dimmed and waits. No window of
 * its own, so that nothing can get behind the app or onto another screen. Escape closes it, and so
 * does a press beside it. A sheet opened from a sheet takes its place until it closes.
 */
final class Sheet {

  private final StackPane layers;
  private final StackPane veil = new StackPane();
  private final VBox card = new VBox();
  private final HBox buttons = new HBox(8);
  private final Label title = new Label();
  private Node below;
  private Runnable onClosed = () -> {};
  private boolean isOpen;

  /**
   * Creates a sheet; {@link #show()} puts it over the window.
   *
   * @param layers what the window's screens and sheets lie in, one above the other
   * @param id the name to find the sheet by
   * @param title what it is about
   * @param content what it shows
   */
  Sheet(StackPane layers, String id, String title, Node content) {
    this.layers = layers;
    this.title.setText(title);
    this.title.getStyleClass().add("sheet-title");
    this.title.setWrapText(true);
    veil.setId(id);
    veil.getProperties().put(Sheet.class, this);
    veil.getStyleClass().add("veil");
    card.getStyleClass().add("sheet");
    buttons.setAlignment(Pos.CENTER_RIGHT);
    buttons.getStyleClass().add("sheet-buttons");
    VBox.setVgrow(content, Priority.ALWAYS);
    card.getChildren().addAll(this.title, content, buttons);
    card.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    veil.getChildren().add(card);
    veil.addEventHandler(
        KeyEvent.KEY_PRESSED,
        event -> {
          if (event.getCode() == KeyCode.ESCAPE) {
            event.consume();
            close();
          }
        });
    veil.setOnMouseClicked(
        event -> {
          if (event.getTarget() == veil) {
            close();
          }
        });
  }

  /** How wide the sheet is at most. */
  Sheet width(double width) {
    card.setPrefWidth(width);
    card.setMaxWidth(width);
    return this;
  }

  /** Lets the sheet take the height the window has, for a long text. */
  Sheet tall() {
    card.setMaxHeight(Double.MAX_VALUE);
    return this;
  }

  /**
   * Adds a button that closes the sheet and then does something.
   *
   * @param id the name to find it by
   * @param text its words
   * @param isMain whether it is the one Enter presses
   * @param then what to do when it was pressed; may be null
   */
  Sheet button(String id, String text, boolean isMain, Runnable then) {
    Button button = lasting(id, text, then);
    button.setDefaultButton(isMain);
    Runnable does = then;
    button.setOnAction(
        event -> {
          close();
          if (does != null) {
            does.run();
          }
        });
    return this;
  }

  /** Adds a button on the left that does something and leaves the sheet open. */
  Button lasting(String id, String text, Runnable does) {
    Button button = Ui.quiet(text);
    button.setId(id);
    if (does != null) {
      button.setOnAction(event -> does.run());
    }
    buttons.getChildren().add(button);
    return button;
  }

  /** Puts air between the buttons added so far, on the left, and those to come, on the right. */
  Sheet air() {
    Region air = new Region();
    HBox.setHgrow(air, Priority.ALWAYS);
    buttons.getChildren().add(air);
    return this;
  }

  /** What to do when the sheet has closed, however it was closed. */
  Sheet onClosed(Runnable onClosed) {
    this.onClosed = onClosed;
    return this;
  }

  /** Puts the sheet over the window. */
  Sheet show() {
    if (isOpen) {
      return this;
    }
    isOpen = true;
    if (!layers.getChildren().isEmpty()) {
      below = layers.getChildren().get(layers.getChildren().size() - 1);
      below.setDisable(true);
      // A sheet over a sheet takes its place for the time, or the window would be dimmed twice.
      if (below.getStyleClass().contains("veil")) {
        below.setVisible(false);
      }
    }
    layers.getChildren().add(veil);
    focusMain();
    return this;
  }

  /** Gives the keyboard to the button Enter presses. */
  private void focusMain() {
    for (Node node : buttons.getChildren()) {
      if (node instanceof Button button && button.isDefaultButton()) {
        button.requestFocus();
      }
    }
  }

  /** Gives the keyboard to a part of the sheet. */
  Sheet focus(Node node) {
    node.requestFocus();
    return this;
  }

  /** Takes the sheet away. */
  void close() {
    if (!isOpen) {
      return;
    }
    isOpen = false;
    layers.getChildren().remove(veil);
    if (below != null) {
      below.setDisable(false);
      below.setVisible(true);
      // A sheet that comes back has the keyboard again, at its main button.
      if (below.getProperties().get(Sheet.class) instanceof Sheet sheet) {
        sheet.focusMain();
      }
      below = null;
    }
    onClosed.run();
  }

  /** Whether the sheet is shown. */
  boolean isOpen() {
    return isOpen;
  }

  /** The button with a name; for tests. */
  Button button(String id) {
    return (Button) buttons.lookup("#" + id);
  }

  /** What the sheet is about; for tests. */
  String title() {
    return title.getText();
  }
}
