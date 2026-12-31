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

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.os.Looper;
import de.schliweb.bluesharpbendingapp.model.harmonica.NoteLookup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/** A whole training in the app as it is installed: nothing chosen, Start, and the notes played. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TrainingRunTest {

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  /** Lets the app hear the note for a while, as the microphone would. */
  private static void play(MainActivity activity, String name, long milliseconds)
      throws InterruptedException {
    double frequency = NoteLookup.getNoteFrequency(name);
    BlueSharpBendingApplication application =
        (BlueSharpBendingApplication) activity.getApplication();
    long end = System.currentTimeMillis() + milliseconds;
    while (System.currentTimeMillis() < end) {
      application.graph().microphone().handle(frequency, 0.5, null);
      Thread.sleep(20);
      idle();
    }
  }

  @Test
  public void aNoteThatIsMetLeadsToTheNext() throws InterruptedException {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
    idle();
    activity.show(MainActivity.Page.TRAINING);
    idle();
    TrainingScreen screen = (TrainingScreen) activity.getTrainingView();
    screen.startStop().performClick();
    idle();
    assertTrue(screen.isRunning());

    String first = screen.note().name();
    play(activity, first, 1500);
    String second = screen.note().name();
    assertNotEquals(first, second);

    play(activity, second, 1500);
    assertNotEquals(second, screen.note().name());
  }
}
