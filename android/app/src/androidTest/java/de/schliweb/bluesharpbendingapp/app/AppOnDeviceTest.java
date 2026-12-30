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
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import de.schliweb.bluesharpbendingapp.OnDevice;
import org.junit.Test;

/** The app on a real system: it starts, shows the harp and every other screen, and ends. */
public class AppOnDeviceTest {

  @Test
  public void startsAndShowsEveryScreen() {
    Instrumentation instrumentation = OnDevice.get();
    Intent intent = new Intent(instrumentation.getTargetContext(), MainActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    MainActivity activity = (MainActivity) instrumentation.startActivitySync(intent);
    try {
      instrumentation.waitForIdleSync();
      assertTrue(activity.isHarpViewActive());
      instrumentation.runOnMainSync(
          () -> {
            for (int channel = 1; channel <= 10; channel++) {
              assertEquals(View.VISIBLE, activity.harpScreen().note(channel, 0).getVisibility());
              assertFalse(activity.harpScreen().note(channel, 0).name().isEmpty());
            }
          });
      for (MainActivity.Page page : MainActivity.Page.values()) {
        instrumentation.runOnMainSync(() -> activity.show(page));
        instrumentation.waitForIdleSync();
        assertEquals(page, activity.page());
        assertEquals(1, activity.content().getChildCount());
        assertTrue(activity.content().getChildAt(0).getHeight() > 0);
      }
      instrumentation.runOnMainSync(() -> activity.show(MainActivity.Page.HARP));
      instrumentation.waitForIdleSync();
      assertTrue(activity.isHarpViewActive());
    } finally {
      instrumentation.runOnMainSync(activity::finish);
      instrumentation.waitForIdleSync();
    }
  }
}
