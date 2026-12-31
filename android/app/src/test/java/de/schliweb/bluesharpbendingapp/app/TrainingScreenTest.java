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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.Activity;
import android.os.Looper;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.TrainingContainer;
import de.schliweb.bluesharpbendingapp.controller.TrainingViewHandler;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** Training: the button starts and stops, and the screen shows where the training is. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TrainingScreenTest {

  private Activity activity;
  private TrainingViewHandler handler;
  private TrainingScreen screen;

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  @Before
  public void setUp() {
    handler = mock(TrainingViewHandler.class);
    activity = Robolectric.buildActivity(Activity.class).setup().get();
    screen = new TrainingScreen(activity, handler);
    activity.setContentView(screen.root);
    screen.setTrainings(new String[] {"MAJOR", "BLUES"});
    screen.setSelectedTraining(1);
    screen.setPrecisions(new String[] {"5", "10"});
    screen.setSelectedPrecision(0);
    idle();
  }

  private TrainingContainer container(boolean running) {
    TrainingContainer container = mock(TrainingContainer.class);
    when(container.getProgress()).thenReturn(40);
    when(container.getActualNoteName()).thenReturn("G4");
    when(container.isRunning()).thenReturn(running);
    return container;
  }

  @Test
  public void uprightTheTrainingReadsFromTopToBottom() {
    assertFalse(screen.isBeside());
  }

  /** On a phone that lies on its side the start would otherwise be below the screen's end. */
  @Test
  @Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
  public void onItsSideTheStartStandsBesideTheNote() {
    assertTrue(screen.isBeside());

    activity.getWindow().getDecorView().measure(0, 0);
    idle();
    assertTrue(screen.startStop().isShown());
  }

  @Test
  public void openingTheScreenReportsNothing() {
    verify(handler, never()).handleTrainingSelection(anyInt());
    verify(handler, never()).handlePrecisionSelection(anyInt());
  }

  @Test
  public void theButtonStartsAndThenStops() {
    screen.initTrainingContainer(container(false));
    idle();
    assertEquals(
        activity.getString(R.string.training_start_button),
        screen.startStop().getText().toString());

    screen.startStop().performClick();
    verify(handler).handleTrainingStart();

    // The controller shows the running training.
    screen.initTrainingContainer(container(true));
    idle();
    assertTrue(screen.isRunning());
    assertEquals(
        activity.getString(R.string.training_stop_button), screen.startStop().getText().toString());

    screen.startStop().performClick();
    verify(handler).handleTrainingStop();
    assertFalse(screen.isRunning());
  }

  @Test
  public void aTrainingThatEndsBringsTheStartBack() {
    screen.initTrainingContainer(container(true));
    idle();

    screen.toggleButton();
    idle();

    assertFalse(screen.isRunning());
    assertEquals(
        activity.getString(R.string.training_start_button),
        screen.startStop().getText().toString());
  }

  @Test
  public void leavingTheScreenStopsARunningTraining() {
    screen.initTrainingContainer(container(true));
    idle();

    screen.leave();

    verify(handler).handleTrainingStop();
  }

  @Test
  public void theNoteToPlayIsShownWithItsDistance() {
    screen.initTrainingContainer(container(true));
    idle();
    NoteView note = screen.note();
    assertEquals("G4", note.name());
    assertEquals("", screen.cents().toString());

    screen.getActualHarpViewElement().update(-7.4);
    idle();
    assertTrue(note.sounds());
    assertEquals(-7.4, note.cents(), 0);
    assertEquals("-7 ct", screen.cents().toString());

    screen.getActualHarpViewElement().clear();
    idle();
    assertFalse(note.sounds());
    assertEquals("", screen.cents().toString());
  }

  @Test
  public void scalesAreShownWithReadableNames() {
    assertArrayEquals(
        new String[] {"Blues Scale", "Major Pentatonic Scale", "Dur"},
        TrainingScreen.readable(new String[] {"BLUES_SCALE", "MAJOR_PENTATONIC_SCALE", "DUR"}));
  }

  @Test
  public void aSelectedScaleIsReported() {
    activity.<android.widget.Spinner>findViewById(firstSpinnerId()).setSelection(0);
    idle();

    verify(handler).handleTrainingSelection(0);
  }

  private int firstSpinnerId() {
    return find(screen.root).getId();
  }

  private static android.widget.Spinner find(android.view.View view) {
    if (view instanceof android.widget.Spinner spinner) {
      return spinner;
    }
    if (view instanceof android.view.ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        android.widget.Spinner found = find(group.getChildAt(i));
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }
}
