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

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.view.HarpViewNoteElement;
import java.util.Locale;

/**
 * One note: a rounded field with the note's name, and while the note sounds a line that says how
 * far it is from the pitch: in the middle and green when it is hit, towards the edge and red the
 * further away. The detectors report from their own threads; the view only keeps the numbers and
 * asks to be drawn again.
 */
final class NoteView extends View implements HarpViewNoteElement {

  /** The line is at the edge at this many cents. */
  private static final double MAX_CENTS = 50.0;

  private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint numbers = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF bounds = new RectF();
  private final Path shape = new Path();
  private final float corner;
  private final float largestText;
  private final boolean showsCents;

  private volatile String name = "";
  private volatile int color;
  private volatile int ink;
  private volatile double cents;
  private volatile boolean sounds;
  private volatile boolean isChord;

  /** A larger view that shows this note too, or null. */
  private volatile NoteView mirror;

  /** The note this larger view shows instead of one of its own, or null. */
  private volatile NoteView shown;

  /**
   * Creates a note.
   *
   * @param context the screen
   * @param cornerDp the radius of the corners
   * @param largestTextSp the size of the name if there is room for it
   * @param showsCents whether the distance is also written, under the name
   */
  NoteView(Context context, float cornerDp, float largestTextSp, boolean showsCents) {
    super(context);
    float density = context.getResources().getDisplayMetrics().density;
    this.corner = cornerDp * density;
    this.largestText =
        largestTextSp * density * context.getResources().getConfiguration().fontScale;
    this.showsCents = showsCents;
    this.color = context.getColor(R.color.note_plain);
    this.ink = context.getColor(R.color.on_note);
    edge.setStyle(Paint.Style.STROKE);
    edge.setStrokeWidth(1.5f * density);
    edge.setColor(context.getColor(R.color.outline));
    words.setTypeface(Typeface.DEFAULT_BOLD);
    words.setTextAlign(Paint.Align.CENTER);
    numbers.setTextAlign(Paint.Align.CENTER);
  }

  /**
   * Says which note this is.
   *
   * @param name its name
   * @param color the colour of the field
   * @param ink the colour of the name on it
   */
  void setNote(String name, int color, int ink) {
    this.name = name == null ? "" : name;
    this.color = color;
    this.ink = ink;
    setContentDescription(this.name);
    changed();
  }

  String name() {
    return name;
  }

  /** Whether the line is shown; for tests. */
  boolean sounds() {
    return sounds;
  }

  /** Whether the note is marked as part of a chord; for tests. */
  boolean isChord() {
    return isChord;
  }

  /** The distance from the pitch that is shown; for tests. */
  double cents() {
    return cents;
  }

  /** Lets a larger view show this note as well, until it is given another or null. */
  void showIn(NoteView larger) {
    NoteView before = mirror;
    if (before != null) {
      before.shown = null;
    }
    mirror = larger;
    if (larger != null) {
      larger.shown = this;
      larger.setContentDescription(name);
      larger.postInvalidate();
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
    postInvalidate();
    NoteView larger = mirror;
    if (larger != null) {
      larger.postInvalidate();
    }
  }

  @Override
  protected void onDraw(Canvas canvas) {
    NoteView from = shown != null ? shown : this;
    float width = getWidth();
    float height = getHeight();
    float half = edge.getStrokeWidth() / 2;
    bounds.set(half, half, width - half, height - half);
    float radius = Math.min(corner, Math.min(bounds.width(), bounds.height()) / 2);

    boolean chord = from.isChord;
    fill.setColor(chord ? getContext().getColor(R.color.note_chord) : from.color);
    canvas.drawRoundRect(bounds, radius, radius, fill);

    if (from.sounds) {
      double off = Math.max(-MAX_CENTS, Math.min(MAX_CENTS, from.cents));
      double share = Math.abs(off) / MAX_CENTS;
      line.setColor(Color.rgb((int) (250 * share), (int) (250 * (1 - share)), 0));
      float thickness = Math.max(height / 10, 3 * getResources().getDisplayMetrics().density);
      float middle = (float) (height / 2 - off / MAX_CENTS * height / 2);
      shape.rewind();
      shape.addRoundRect(bounds, radius, radius, Path.Direction.CW);
      canvas.save();
      canvas.clipPath(shape);
      canvas.drawRect(0, middle - thickness / 2, width, middle + thickness / 2, line);
      canvas.restore();
    }
    canvas.drawRoundRect(bounds, radius, radius, edge);

    String text = from.name;
    if (text.isEmpty()) {
      return;
    }
    int textColor = chord ? getContext().getColor(R.color.on_chord) : from.ink;
    float room = width - 4 * edge.getStrokeWidth();
    float size = Math.min(largestText, height * (showsCents ? 0.4f : 0.5f));
    words.setTextSize(size);
    float needed = words.measureText(text);
    if (needed > room && needed > 0) {
      size = size * room / needed;
      words.setTextSize(size);
    }
    words.setColor(textColor);
    Paint.FontMetrics metrics = words.getFontMetrics();
    float textHeight = metrics.descent - metrics.ascent;
    if (!showsCents) {
      canvas.drawText(text, width / 2, height / 2 - (metrics.ascent + metrics.descent) / 2, words);
      return;
    }
    String distance = String.format(Locale.ROOT, "%+d ct", Math.round(from.cents));
    numbers.setTextSize(size * 0.38f);
    numbers.setColor(textColor);
    numbers.setAlpha(190);
    Paint.FontMetrics small = numbers.getFontMetrics();
    float all = textHeight + small.descent - small.ascent;
    float top = (height - all) / 2;
    canvas.drawText(text, width / 2, top - metrics.ascent, words);
    canvas.drawText(distance, width / 2, top + textHeight - small.ascent, numbers);
  }
}
