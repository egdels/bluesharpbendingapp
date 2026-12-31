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
package de.schliweb.bluesharpbendingapp.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.model.harmonica.AbstractHarmonica;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HarpNamesTest {

  @Test
  void keysAreCalledAsHarmonicasAreSold() {
    assertEquals("C", HarpNames.key("C"));
    assertEquals("Ab", HarpNames.key("A_FLAT"));
    assertEquals("F#", HarpNames.key("F_HASH"));
    assertEquals("High G", HarpNames.key("HG"));
    assertEquals("High Bb", HarpNames.key("HB_FLAT"));
    assertEquals("Low F#", HarpNames.key("LF_HASH"));
    assertEquals("Double Low E", HarpNames.key("LLE"));
    assertEquals("Double Low F#", HarpNames.key("LLF_HASH"));
  }

  @Test
  void tuningsAreCalledAsHarmonicasAreSold() {
    assertEquals("Richter", HarpNames.tuning("RICHTER"));
    assertEquals("Paddy Richter", HarpNames.tuning("PADDYRICHTER"));
    assertEquals("Harmonic Minor", HarpNames.tuning("HARMONICMOLL"));
    assertEquals("Natural Minor", HarpNames.tuning("NATURALMOLL"));
    assertEquals("Melody Maker", HarpNames.tuning("MELODYMAKER"));
  }

  @Test
  void everyKeyAndTuningTheAppKnowsHasItsOwnReadableName() {
    Set<String> names = new HashSet<>();
    for (String key : AbstractHarmonica.getSupporterKeys()) {
      String name = HarpNames.key(key);
      assertFalse(name.contains("_"), name);
      assertTrue(names.add(name), "twice: " + name);
    }
    names.clear();
    for (String tuning : AbstractHarmonica.getSupportedTunes()) {
      String name = HarpNames.tuning(tuning);
      assertFalse(name.equals(tuning), name);
      assertTrue(names.add(name), "twice: " + name);
    }
  }

  @Test
  void whatIsNotKnownStaysAsItIs() {
    assertEquals("", HarpNames.key(null));
    assertEquals("X9", HarpNames.key("X9"));
    assertEquals("", HarpNames.tuning(""));
    assertEquals("My tuning", HarpNames.tuning("My tuning"));
  }
}
