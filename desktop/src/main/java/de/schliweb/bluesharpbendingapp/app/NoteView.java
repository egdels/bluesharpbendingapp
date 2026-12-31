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

import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.css.PseudoClass;
import javafx.geometry.VPos;
import javafx.scene.AccessibleRole;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;

/**
 * A note: a rounded field with its name. While the note sounds a line shows how far it is from its
 * pitch: in the middle and green when it is in tune, towards the upper edge and red when it is
 * sharp, towards the lower when flat. A note that sounds in a chord turns to the chord's colour.
 *
 * <p>What sounds comes from the threads that listen; the field is drawn again on the thread of the
 * interface, once for all that came in the meantime.
 */
final class NoteView extends Region implements HarpViewNoteElement {

  /** The kinds of notes, each with its colour in app.css. */
  enum Kind {
    PLAIN("plain"),
    BLOW_BEND("blow-bend"),
    DRAW_BEND("draw-bend"),
    OVER("over"),
    SOFT("soft");

    final String styleClass;

    Kind(String styleClass) {
      this.styleClass = styleClass;
    }
  }

  private static final double MAX_CENTS = 50.0;
  private static final PseudoClass CHORD = PseudoClass.getPseudoClass("chord");

  private final double corner;
  private final double largestText;
  private final boolean showsCents;
  private final Region line = new Region();
  private final Rectangle shape = new Rectangle();
  private final Text words = new Text();
  private final Text numbers = new Text();
  // Lies behind the cents, so that they stay readable where the line passes them.
  private final Region plate = new Region();
  private final AtomicBoolean isRedrawPending = new AtomicBoolean();

  private volatile String name = "";
  private volatile Kind kind = Kind.PLAIN;
  private volatile double cents;
  private volatile boolean sounds;
  private volatile boolean isChord;

  /** The larger field that shows this note as well, if there is one. */
  private volatile NoteView mirror;

  /** The note this field shows in place of its own, if it is the larger field of another. */
  private volatile NoteView shown;

  private Kind drawnKind;
  private double fontSize = -1;

  /**
   * Creates a field.
   *
   * @param corner the radius of the corners
   * @param largestText the largest size of the name
   * @param showsCents whether the distance from the pitch is written below the name
   */
  NoteView(double corner, double largestText, boolean showsCents) {
    this.corner = corner;
    this.largestText = largestText;
    this.showsCents = showsCents;
    getStyleClass().add("note-view");
    setStyle("-fx-background-radius: " + corner + ";");
    setMinSize(0, 0);
    setAccessibleRole(AccessibleRole.TEXT);
    line.setManaged(false);
    line.setVisible(false);
    line.setClip(shape);
    words.getStyleClass().add("note-name");
    words.setTextOrigin(VPos.TOP);
    numbers.getStyleClass().addAll("note-name", "note-cents");
    numbers.setTextOrigin(VPos.TOP);
    numbers.setVisible(showsCents);
    plate.getStyleClass().add("note-cents-plate");
    plate.setManaged(false);
    plate.setVisible(false);
    getChildren().addAll(line, plate, words, numbers);
    draw();
  }

  /** Sets which note this is. */
  void setNote(String name, Kind kind) {
    this.name = name == null ? "" : name;
    this.kind = kind;
    changed();
  }

  /** The name of the note; for tests. */
  String name() {
    return name;
  }

  /** The kind of the note; for tests. */
  Kind kind() {
    return kind;
  }

  /** Whether the note sounds; for tests. */
  boolean sounds() {
    return sounds;
  }

  /** Whether the note sounds in a chord; for tests. */
  boolean isChord() {
    return isChord;
  }

  /** How far the note that sounds is from its pitch; for tests. */
  double cents() {
    return cents;
  }

  /** What is written on the field; for tests. */
  String written() {
    return words.getText();
  }

  /** The note this field shows in place of its own; for tests. */
  NoteView shown() {
    return shown;
  }

  /**
   * Shows this note in a larger field as well, which follows it from then on.
   *
   * @param larger the larger field; null to end it
   */
  void showIn(NoteView larger) {
    NoteView before = mirror;
    if (before != null) {
      before.shown = null;
    }
    mirror = larger;
    if (larger != null) {
      larger.shown = this;
      larger.changed();
    }
  }

  @Override
  public void update(double cents) {
    this.cents = cents;
    this.sounds = true;
    changed();
  }

  @Override
  public void clear() {
    this.sounds = false;
    this.isChord = false;
    this.cents = 0;
    changed();
  }

  @Override
  public void highlightAsChord() {
    this.isChord = true;
    changed();
  }

  private void changed() {
    redrawSoon();
    NoteView larger = mirror;
    if (larger != null) {
      larger.redrawSoon();
    }
  }

  private void redrawSoon() {
    if (isRedrawPending.compareAndSet(false, true)) {
      Ui.onFx(
          () -> {
            isRedrawPending.set(false);
            draw();
          });
    }
  }

  private void draw() {
    NoteView from = shown != null ? shown : this;
    Kind kindNow = from.kind;
    if (kindNow != drawnKind) {
      if (drawnKind != null) {
        getStyleClass().remove(drawnKind.styleClass);
      }
      getStyleClass().add(kindNow.styleClass);
      drawnKind = kindNow;
    }
    pseudoClassStateChanged(CHORD, from.isChord);
    String text = from.name;
    if (!text.equals(words.getText())) {
      words.setText(text);
      setAccessibleText(text);
      fontSize = -1;
    }
    if (showsCents) {
      numbers.setText(
          from.sounds ? String.format(Locale.ROOT, "%+d ct", Math.round(from.cents)) : "");
    }
    line.setVisible(from.sounds);
    plate.setVisible(showsCents && from.sounds);
    if (from.sounds) {
      double off = Math.max(-MAX_CENTS, Math.min(MAX_CENTS, from.cents));
      double share = Math.abs(off) / MAX_CENTS;
      line.setStyle(
          String.format(
              Locale.ROOT,
              "-fx-background-color: rgb(%d,%d,0);",
              (int) (250 * share),
              (int) (250 * (1 - share))));
    }
    requestLayout();
  }

  @Override
  protected void layoutChildren() {
    NoteView from = shown != null ? shown : this;
    double width = getWidth();
    double height = getHeight();
    double radius = Math.min(corner, Math.min(width, height) / 2);

    if (from.sounds) {
      double off = Math.max(-MAX_CENTS, Math.min(MAX_CENTS, from.cents));
      double thickness = Math.max(height / 10, 3);
      double middle = height / 2 - off / MAX_CENTS * height / 2;
      line.resizeRelocate(0, middle - thickness / 2, width, thickness);
      // The line is cut where the corners of the field are round.
      shape.setX(0);
      shape.setY(-(middle - thickness / 2));
      shape.setWidth(width);
      shape.setHeight(height);
      shape.setArcWidth(2 * radius);
      shape.setArcHeight(2 * radius);
    }

    String text = words.getText();
    if (text.isEmpty() || width <= 0 || height <= 0) {
      return;
    }
    double room = Math.max(1, width - 8);
    double size = Math.min(largestText, height * (showsCents ? 0.4 : 0.5));
    setFontSize(size);
    double needed = words.getLayoutBounds().getWidth();
    if (needed > room) {
      setFontSize(size * room / needed);
    }
    double textWidth = words.getLayoutBounds().getWidth();
    double textHeight = words.getLayoutBounds().getHeight();
    if (!showsCents) {
      words.relocate((width - textWidth) / 2, (height - textHeight) / 2);
      return;
    }
    double smallHeight = numbers.getLayoutBounds().getHeight();
    double top = (height - textHeight - smallHeight) / 2;
    words.relocate((width - textWidth) / 2, top);
    double smallWidth = numbers.getLayoutBounds().getWidth();
    numbers.relocate((width - smallWidth) / 2, top + textHeight);
    double beside = smallHeight * 0.5;
    double above = smallHeight * 0.12;
    plate.setStyle(
        String.format(Locale.ROOT, "-fx-background-radius: %.1f;", smallHeight / 2 + above));
    plate.resizeRelocate(
        (width - smallWidth) / 2 - beside,
        top + textHeight - above,
        smallWidth + 2 * beside,
        smallHeight + 2 * above);
  }

  // The size is set as a style of the texts themselves: a font set in code would be lost
  // whenever the style sheets are applied anew.
  private void setFontSize(double size) {
    double rounded = Math.max(1, Math.round(size * 2) / 2.0);
    if (rounded != fontSize) {
      fontSize = rounded;
      words.setStyle(
          String.format(Locale.ROOT, "-fx-font-size: %.1fpx; -fx-font-weight: bold;", rounded));
      numbers.setStyle(
          String.format(Locale.ROOT, "-fx-font-size: %.1fpx;", Math.max(1, rounded * 0.38)));
      words.applyCss();
      numbers.applyCss();
    }
  }

  @Override
  protected double computePrefWidth(double height) {
    return 64;
  }

  @Override
  protected double computePrefHeight(double width) {
    return 44;
  }
}
