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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.schliweb.bluesharpbendingapp.controller.TrainingContainer;
import de.schliweb.bluesharpbendingapp.controller.TrainingViewHandler;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrainingScreenTest {

  private TrainingViewHandler handler;
  private TrainingScreen screen;

  @BeforeEach
  void build() {
    handler = mock(TrainingViewHandler.class);
    screen =
        Fx.call(
            () -> {
              Texts.use(Locale.ENGLISH);
              return new TrainingScreen(handler);
            });
  }

  private void show(String note, int progress, boolean isRunning) {
    TrainingContainer container = mock(TrainingContainer.class);
    when(container.getActualNoteName()).thenReturn(note);
    when(container.getProgress()).thenReturn(progress);
    when(container.isRunning()).thenReturn(isRunning);
    screen.initTrainingContainer(container);
    Fx.settle();
  }

  @Test
  void theNamesOfTheTrainingsAreMadeReadable() {
    assertArrayEquals(
        new String[] {"Blues Scale", "Major Pentatonic Scale", "Dummy"},
        TrainingScreen.readable(new String[] {"BLUES_SCALE", "MAJOR_PENTATONIC_SCALE", "DUMMY"}));
    assertArrayEquals(new String[0], TrainingScreen.readable(null));
    assertEquals("+7 ct", TrainingScreen.written(7.4));
    assertEquals("-12 ct", TrainingScreen.written(-12.2));
  }

  @Test
  void theNoteToPlayAndTheProgressAreShown() {
    show("D4", 40, true);

    assertEquals("D4", screen.note().name());
    assertEquals("40 %", Fx.call(screen::percent));
    assertTrue(Fx.call(screen::isRunning));
    assertEquals("Stop", Fx.call(() -> screen.startStop().getText()));
  }

  @Test
  void theDistanceFromThePitchStandsBesideTheProgress() {
    show("D4", 0, true);

    screen.getActualHarpViewElement().update(-12.4);
    Fx.settle();
    assertEquals("-12 ct", Fx.call(screen::cents));
    assertTrue(screen.note().sounds());

    screen.getActualHarpViewElement().clear();
    Fx.settle();
    assertEquals("", Fx.call(screen::cents));
    assertFalse(screen.note().sounds());
  }

  @Test
  void theButtonStartsAndStops() {
    show("D4", 0, false);
    Fx.run(() -> screen.startStop().fire());
    verify(handler).handleTrainingStart();
    verify(handler, never()).handleTrainingStop();

    show("D4", 0, true);
    Fx.run(() -> screen.startStop().fire());
    verify(handler).handleTrainingStop();
    assertEquals("Start", Fx.call(() -> screen.startStop().getText()));
  }

  @Test
  void whatTheControllerSetsIsNoChoiceOfTheUser() {
    screen.setTrainings(new String[] {"BLUES_SCALE", "DUMMY"});
    screen.setSelectedTraining(1);
    Fx.settle();
    verify(handler, never()).handleTrainingSelection(org.mockito.ArgumentMatchers.anyInt());

    Fx.run(() -> screen.trainings().chooseAsUser(0));
    verify(handler).handleTrainingSelection(0);
  }

  @Test
  void aTrainingThatEndsByItselfShowsStartAgain() {
    show("D4", 100, true);
    screen.toggleButton();
    Fx.settle();
    assertFalse(Fx.call(screen::isRunning));
  }
}
