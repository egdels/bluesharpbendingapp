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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.PlayingTechniqueClassifier;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** The harp: what its notes show and the note that is shown large. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HarpScreenTest {

  private MainActivity activity;
  private HarpScreen harp;

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  @Before
  public void setUp() {
    activity = Robolectric.buildActivity(MainActivity.class).setup().get();
    idle();
    harp = activity.harpScreen();
  }

  @Test
  public void aNoteThatSoundsShowsItsDistanceUntilItIsCleared() {
    NoteView note = harp.note(4, 0);

    harp.getHarpViewElement(4, 0).update(-12.5);
    assertTrue(note.sounds());
    assertEquals(-12.5, note.cents(), 0);

    harp.getHarpViewElement(4, 0).highlightAsChord();
    assertTrue(note.isChord());

    harp.getHarpViewElement(4, 0).clear();
    assertFalse(note.sounds());
    assertFalse(note.isChord());
  }

  @Test
  public void aNoteDrawsItsLineWhereTheDistanceIs() {
    NoteView note = new NoteView(activity, 0, 14, false);
    note.setNote("", activity.getColor(R.color.note_plain), activity.getColor(R.color.on_note));
    note.layout(0, 0, 40, 100);
    Bitmap picture = Bitmap.createBitmap(40, 100, Bitmap.Config.ARGB_8888);

    note.update(0);
    note.draw(new Canvas(picture));
    int middle = picture.getPixel(20, 50);
    assertEquals("green in the middle when hit", 250, android.graphics.Color.green(middle));
    assertEquals(0, android.graphics.Color.red(middle));
    assertEquals(activity.getColor(R.color.note_plain), picture.getPixel(20, 20));

    picture.eraseColor(0);
    note.update(50);
    note.draw(new Canvas(picture));
    int upper = picture.getPixel(20, 3);
    assertEquals("red at the upper edge when far too high", 250, android.graphics.Color.red(upper));
    assertEquals(activity.getColor(R.color.note_plain), picture.getPixel(20, 50));

    picture.eraseColor(0);
    note.clear();
    note.draw(new Canvas(picture));
    assertEquals(activity.getColor(R.color.note_plain), picture.getPixel(20, 50));
  }

  @Test
  public void aTouchedNoteIsShownLargeUntilTheLargeOneIsTouched() {
    NoteView note = harp.note(4, 0);
    View large = harp.root.getChildAt(harp.root.getChildCount() - 1);
    assertEquals(View.GONE, large.getVisibility());

    note.performClick();
    assertSame(note, harp.enlarged());
    assertEquals(View.VISIBLE, large.getVisibility());
    assertEquals(note.name(), large.getContentDescription().toString());

    large.performClick();
    assertNull(harp.enlarged());
    assertEquals(View.GONE, large.getVisibility());
  }

  @Test
  public void theLineAboveNamesTheTechnique() {
    harp.updatePlayingTechnique(
        new PlayingTechniqueClassifier.Classification(
            PlayingTechniqueClassifier.Technique.OCTAVE, true, List.of("1B", "4B")));
    idle();

    String line = harp.infoLine().toString();
    assertTrue(line, line.contains("Richter"));
    assertTrue(line, line.contains(activity.getString(R.string.harp_technique_octave) + " 1B 4B"));
    assertTrue(line, line.contains(activity.getString(R.string.harp_technique_tongueblock)));
  }
}
