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
package de.schliweb.bluesharpbendingapp.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import de.schliweb.bluesharpbendingapp.model.MainModel;
import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import de.schliweb.bluesharpbendingapp.model.harmonica.Harmonica;
import de.schliweb.bluesharpbendingapp.model.harmonica.NoteLookup;
import de.schliweb.bluesharpbendingapp.service.ModelStorageService;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import java.lang.reflect.Field;
import java.util.concurrent.ExecutorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The harp of a new start is tuned to the stored concert pitch, not to 440 Hz. */
class HarpControllerConcertPitchTest {

  @AfterEach
  void backToTheUsualPitch() {
    NoteLookup.setConcertPitch(440);
  }

  @Test
  void theFirstHarpIsTunedToTheStoredConcertPitch() throws Exception {
    NoteLookup.setConcertPitch(440);
    MainModel model = new MainModel();
    model.setStoredKeyIndex(AbstractHarmonica.KEY.C.ordinal());
    model.setStoredTuneIndex(AbstractHarmonica.TUNE.RICHTER.ordinal());
    model.setStoredConcertPitchIndex(11); // 442 Hz

    HarpController controller =
        new HarpController(
            model,
            mock(ModelStorageService.class),
            mock(MainWindow.class),
            mock(ExecutorService.class));

    assertEquals(442, NoteLookup.getConcertPitch());
    Field field = HarpController.class.getDeclaredField("harmonica");
    field.setAccessible(true);
    Harmonica harmonica = (Harmonica) field.get(controller);
    // Blow 1 of a C harp is C4: 261.63 Hz at 440 Hz, 262.81 Hz at 442 Hz.
    assertEquals(261.63 * 442 / 440, harmonica.getNoteFrequency(1, 0), 0.02);
  }
}
