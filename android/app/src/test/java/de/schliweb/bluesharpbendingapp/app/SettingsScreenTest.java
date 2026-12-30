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

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.app.Activity;
import android.os.Looper;
import de.schliweb.bluesharpbendingapp.controller.AndroidSettingsHandler;
import de.schliweb.bluesharpbendingapp.controller.HarpSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.NoteSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/**
 * The settings report what the user selects, and only that: showing what is stored when the screen
 * opens must not be taken for a selection, or opening the settings would overwrite them.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsScreenTest {

  private static final String[] KEYS = {"A", "B", "C", "D", "E", "F", "G"};
  private static final String[] ALGORITHMS = {"YIN", "MPM", "HYBRID"};

  private HarpSettingsViewHandler harpHandler;
  private MicrophoneSettingsViewHandler microphoneHandler;
  private NoteSettingsViewHandler noteHandler;
  private AndroidSettingsHandler androidHandler;
  private SettingsScreen screen;

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  @Before
  public void setUp() {
    harpHandler = mock(HarpSettingsViewHandler.class);
    microphoneHandler = mock(MicrophoneSettingsViewHandler.class);
    noteHandler = mock(NoteSettingsViewHandler.class);
    androidHandler = mock(AndroidSettingsHandler.class);
    Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
    screen =
        new SettingsScreen(activity, harpHandler, microphoneHandler, noteHandler, androidHandler);
    activity.setContentView(screen.root);
    // What the controllers do when the screen is opened
    screen.setKeys(KEYS);
    screen.setSelectedKey(2);
    screen.setAlgorithms(ALGORITHMS);
    screen.setSelectedAlgorithm(1);
    screen.setSelectedLockScreen(1);
    screen.setSelectedShowChord(1);
    idle();
  }

  @Test
  public void openingTheScreenReportsNothing() {
    verify(harpHandler, never()).handleKeySelection(anyInt());
    verify(harpHandler, never()).handleShowChordSelection(anyInt());
    verify(microphoneHandler, never()).handleAlgorithmSelection(anyInt());
    verify(androidHandler, never()).handleLockScreenSelection(anyInt());
  }

  @Test
  public void aSelectionOfTheUserIsReported() {
    screen.keys().view.setSelection(5);
    idle();

    verify(harpHandler).handleKeySelection(5);
    verify(microphoneHandler, never()).handleAlgorithmSelection(anyInt());
  }

  @Test
  public void aSwitchOfTheUserIsReported() {
    screen.keepScreenOn().performClick();
    screen.showChord().performClick();
    idle();

    verify(androidHandler).handleLockScreenSelection(0);
    verify(harpHandler).handleShowChordSelection(0);
  }

  @Test
  public void resetPassesTheDefaultsToTheHandlers() {
    MainModel defaults = new MainModel();

    screen.reset().performClick();
    idle();

    verify(harpHandler).handleKeySelection(defaults.getStoredKeyIndex());
    verify(harpHandler).handleTuneSelection(defaults.getStoredTuneIndex());
    verify(harpHandler).handleShowChordSelection(defaults.getStoredShowChordIndex());
    verify(microphoneHandler).handleAlgorithmSelection(defaults.getStoredAlgorithmIndex());
    verify(microphoneHandler).handleChordEngineSelection(defaults.getStoredChordEngineIndex());
    verify(noteHandler).handleConcertPitchSelection(defaults.getStoredConcertPitchIndex());
    verify(androidHandler).handleLockScreenSelection(defaults.getStoredLockScreenIndex());
  }
}
