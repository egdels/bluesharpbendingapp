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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import de.schliweb.bluesharpbendingapp.controller.HarpSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.MicrophoneSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.controller.NoteSettingsViewHandler;
import de.schliweb.bluesharpbendingapp.model.MainModel;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SettingsScreenTest {

  private HarpSettingsViewHandler harp;
  private MicrophoneSettingsViewHandler microphone;
  private NoteSettingsViewHandler note;
  private SettingsScreen screen;

  @BeforeEach
  void build() {
    harp = mock(HarpSettingsViewHandler.class);
    microphone = mock(MicrophoneSettingsViewHandler.class);
    note = mock(NoteSettingsViewHandler.class);
    screen =
        Fx.call(
            () -> {
              Locale.setDefault(Locale.ENGLISH);
              Texts.use(Locale.ENGLISH);
              return new SettingsScreen(harp, microphone, note);
            });
  }

  @Test
  void fillingTheScreenIsNoChoiceOfTheUser() {
    screen.setKeys(new String[] {"A", "B", "C"});
    screen.setSelectedKey(2);
    screen.setAlgorithms(new String[] {"YIN", "MPM"});
    screen.setSelectedAlgorithm(1);
    screen.setSelectedShowChord(1);
    Fx.settle();

    assertEquals(2, (int) Fx.call(() -> screen.keys().chosen()));
    assertTrue(Fx.call(() -> screen.showChord().isSelected()));
    verify(harp, never()).handleKeySelection(anyInt());
    verify(harp, never()).handleShowChordSelection(anyInt());
    verify(microphone, never()).handleAlgorithmSelection(anyInt());
  }

  @Test
  void whatTheUserChoosesIsHandedOn() {
    screen.setKeys(new String[] {"A", "B", "C"});
    screen.setMicrophones(new String[] {"One", "Two"});
    screen.setChordEngines(new String[] {"CHORD_DETECTOR", "BASIC_PITCH"});
    Fx.settle();

    Fx.run(() -> screen.keys().chooseAsUser(1));
    Fx.run(() -> screen.microphones().chooseAsUser(1));
    Fx.run(() -> screen.chordEngines().chooseAsUser(1));
    Fx.run(() -> screen.showChord().fire());

    verify(harp).handleKeySelection(1);
    verify(microphone).handleMicrophoneSelection(1);
    verify(microphone).handleChordEngineSelection(1);
    verify(harp).handleShowChordSelection(1);
  }

  @Test
  void aNewListKeepsWhatWasChosen() {
    screen.setKeys(new String[] {"A", "B", "C"});
    screen.setSelectedKey(2);
    screen.setKeys(new String[] {"A", "B", "C"});
    Fx.settle();

    assertEquals(2, (int) Fx.call(() -> screen.keys().chosen()));
    verify(harp, never()).handleKeySelection(anyInt());
  }

  @Test
  void resetSetsEverythingBack() {
    MainModel defaults = new MainModel();

    Fx.run(() -> screen.reset().fire());

    verify(harp).handleKeySelection(defaults.getStoredKeyIndex());
    verify(harp).handleTuneSelection(defaults.getStoredTuneIndex());
    verify(harp).handleShowChordSelection(defaults.getStoredShowChordIndex());
    verify(note).handleConcertPitchSelection(defaults.getStoredConcertPitchIndex());
    verify(note).handleNotationSelection(defaults.getStoredNotationIndex());
    verify(microphone).handleMicrophoneSelection(defaults.getStoredMicrophoneIndex());
    verify(microphone).handleAlgorithmSelection(defaults.getStoredAlgorithmIndex());
    verify(microphone).handleConfidenceSelection(defaults.getStoredConfidenceIndex());
    verify(microphone).handleChordConfidenceSelection(defaults.getStoredChordConfidenceIndex());
    verify(microphone).handleChordEngineSelection(defaults.getStoredChordEngineIndex());
  }

  @Test
  void whatTheMicrophoneHearsIsWritten() {
    assertEquals("–", Fx.call(screen::heard));

    screen.setFrequency(440.0);
    screen.setVolume(0.25);
    Fx.settle();

    assertEquals("A4 · 440.00 Hz", Fx.call(screen::heard));
  }
}
