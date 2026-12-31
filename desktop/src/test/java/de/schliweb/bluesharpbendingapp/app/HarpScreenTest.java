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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.utils.basicpitch.PlayingTechniqueClassifier.Classification;
import de.schliweb.bluesharpbendingapp.utils.basicpitch.PlayingTechniqueClassifier.Technique;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HarpScreenTest {

  @TempDir Path folder;
  private TestApp app;
  private HarpScreen harp;

  @BeforeEach
  void start() {
    app = TestApp.start(folder);
    harp = app.window.harpScreen();
  }

  @AfterEach
  void stop() {
    app.stop();
  }

  @Test
  void theNotesOfTheHarpAreShownByTheirKind() {
    // A Richter harp in C: channel 1 blows C4 and draws D4, with one draw bend; no blow bend.
    assertEquals("C4", harp.note(1, 0).name());
    assertEquals(NoteView.Kind.PLAIN, harp.note(1, 0).kind());
    assertEquals("D4", harp.note(1, 1).name());
    assertEquals(NoteView.Kind.DRAW_BEND, harp.note(1, 2).kind());
    assertTrue(Fx.call(() -> harp.note(1, 2).isVisible()));
    assertEquals(NoteView.Kind.OVER, harp.note(1, -1).kind());
    assertEquals(NoteView.Kind.BLOW_BEND, harp.note(10, -1).kind());
    assertFalse(Fx.call(() -> harp.note(1, 4).isVisible()), "channel 1 has no fourth draw bend");
    assertNull(harp.note(11, 0));
    assertNull(harp.note(1, 5));
  }

  @Test
  void aNoteThatSoundsShowsHowFarItIsFromItsPitch() {
    harp.getHarpViewElement(4, 1).update(-20);
    Fx.settle();

    assertTrue(harp.note(4, 1).sounds());
    assertEquals(-20, harp.note(4, 1).cents(), 0.001);

    harp.getHarpViewElement(4, 1).highlightAsChord();
    assertTrue(harp.note(4, 1).isChord());
    harp.getHarpViewElement(4, 1).clear();
    Fx.settle();
    assertFalse(harp.note(4, 1).sounds());
    assertFalse(harp.note(4, 1).isChord());
  }

  @Test
  void aClickShowsANoteLargeAndTheLargeOneFollowsIt() {
    NoteView note = harp.note(4, 1);
    Fx.run(() -> harp.enlarge(note));

    assertSame(note, harp.enlarged());
    assertTrue(Fx.call(() -> harp.large().isVisible()));
    assertSame(note, harp.large().shown());
    note.update(12);
    Fx.settle();
    assertEquals(note.name(), Fx.call(() -> harp.large().written()));

    Fx.run(harp::shrink);
    assertNull(harp.enlarged());
    assertFalse(Fx.call(() -> harp.large().isVisible()));
    assertNull(harp.large().shown());
  }

  @Test
  void anotherHarpTakesTheLargeNoteAway() {
    Fx.run(() -> harp.enlarge(harp.note(4, 1)));

    Fx.run(() -> app.graph.harp().handleKeySelection(app.graph.model().getStoredKeyIndex() + 1));
    Fx.run(() -> app.graph.harp().initNotes());
    Fx.until(() -> harp.enlarged() == null);

    assertFalse(Fx.call(() -> harp.large().isVisible()));
  }

  @Test
  void thePlayingTechniqueIsSaidInWords() {
    Fx.run(() -> Texts.use(Locale.ENGLISH));
    assertEquals(
        "", HarpScreen.describe(new Classification(Technique.SINGLE_NOTE, false, List.of())));
    assertEquals(
        "Octave +1 +4 (tongue block)",
        HarpScreen.describe(new Classification(Technique.OCTAVE, true, List.of("+1", "+4"))));

    harp.updatePlayingTechnique(new Classification(Technique.CHORD, false, List.of("-1", "-2")));
    Fx.settle();
    assertEquals("Richter • C · Chord -1 -2", Fx.call(harp::infoLine));
  }
}
