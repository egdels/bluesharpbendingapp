package de.schliweb.bluesharpbendingapp.view;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import android.os.Looper;
import android.widget.Spinner;
import androidx.fragment.app.testing.FragmentScenario;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.controller.AndroidSettingsHandler;
import de.schliweb.bluesharpbendingapp.controller.HarpSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.NoteSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.view.android.SettingsFragment;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/**
 * Tests which selections the settings view reports to its handlers: those of the user, not the ones
 * the controllers set when the view is opened.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SettingsFragmentSelectionTest {

  private static final String[] KEYS = {"A", "B", "C", "D", "E", "F", "G"};
  private static final String[] ALGORITHMS = {"YIN", "MPM", "HYBRID"};

  private HarpSettingsViewHandler harpHandler;
  private MicrophoneSettingsViewHandler microphoneHandler;
  private NoteSettingsViewHandler noteHandler;
  private AndroidSettingsHandler androidHandler;
  private FragmentScenario<SettingsFragment> scenario;

  @Before
  public void setUp() {
    harpHandler = mock(HarpSettingsViewHandler.class);
    microphoneHandler = mock(MicrophoneSettingsViewHandler.class);
    noteHandler = mock(NoteSettingsViewHandler.class);
    androidHandler = mock(AndroidSettingsHandler.class);
    scenario =
        FragmentScenario.launchInContainer(
            SettingsFragment.class, null, R.style.Theme_BluesHarpBendingApp);
    scenario.onFragment(
        fragment -> {
          fragment.setHarpSettingsViewHandler(harpHandler);
          fragment.setMicrophoneSettingsViewHandler(microphoneHandler);
          fragment.setNoteSettingsViewHandler(noteHandler);
          fragment.setAndroidSettingsViewHandler(androidHandler);
          // What the controllers do when the view is opened
          fragment.setKeys(KEYS);
          fragment.setSelectedKey(2);
          fragment.setAlgorithms(ALGORITHMS);
          fragment.setSelectedAlgorithm(1);
        });
    idle();
  }

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  /** Opening the settings used to run every handler, which among others restarted the mic. */
  @Test
  public void openingTheViewReportsNothing() {
    verify(harpHandler, never()).handleKeySelection(anyInt());
    verify(microphoneHandler, never()).handleAlgorithmSelection(anyInt());
  }

  @Test
  public void aSelectionOfTheUserIsReported() {
    scenario.onFragment(
        fragment -> {
          Spinner spinner = fragment.requireView().findViewById(R.id.settings_key_list);
          spinner.setSelection(5);
        });
    idle();

    verify(harpHandler).handleKeySelection(5);
    verify(microphoneHandler, never()).handleAlgorithmSelection(anyInt());
  }

  @Test
  public void resetPassesTheDefaultsToTheHandlers() {
    MainModel defaults = new MainModel();
    scenario.onFragment(
        fragment -> fragment.requireView().findViewById(R.id.settings_reset_button).performClick());
    idle();

    verify(harpHandler).handleKeySelection(defaults.getStoredKeyIndex());
    verify(harpHandler).handleTuneSelection(defaults.getStoredTuneIndex());
    verify(microphoneHandler).handleAlgorithmSelection(defaults.getStoredAlgorithmIndex());
    verify(microphoneHandler).handleChordEngineSelection(defaults.getStoredChordEngineIndex());
    verify(noteHandler).handleConcertPitchSelection(defaults.getStoredConcertPitchIndex());
    verify(androidHandler).handleLockScreenSelection(defaults.getStoredLockScreenIndex());
  }
}
