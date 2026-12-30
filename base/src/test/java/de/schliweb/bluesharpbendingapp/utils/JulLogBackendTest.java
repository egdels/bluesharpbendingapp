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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The logging of platforms without SLF4J. */
class JulLogBackendTest {

  private final List<LogRecord> records = new ArrayList<>();
  private final Handler handler =
      new Handler() {
        @Override
        public void publish(LogRecord logRecord) {
          records.add(logRecord);
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
      };
  private final Logger logger = Logger.getLogger("LetsBend");
  private Level levelBefore;

  @BeforeEach
  void listen() {
    levelBefore = logger.getLevel();
    logger.setLevel(Level.ALL);
    logger.addHandler(handler);
  }

  @AfterEach
  void restore() {
    logger.removeHandler(handler);
    logger.setLevel(levelBefore);
  }

  @Test
  void fillsThePlaceholders() {
    new JulLogBackend()
        .log(LogBackend.Level.INFO, "Configuration change - {} - {}: {}", "a", "b", 3);

    assertEquals(1, records.size());
    assertEquals(Level.INFO, records.get(0).getLevel());
    assertEquals("Configuration change - a - b: 3", records.get(0).getMessage());
    assertNull(records.get(0).getThrown());
  }

  @Test
  void logsAThrowableAfterTheArguments() {
    Exception failure = new IllegalStateException("broken");

    new JulLogBackend().log(LogBackend.Level.ERROR, "{}: {}", "Load", "broken", failure);

    assertEquals(Level.SEVERE, records.get(0).getLevel());
    assertEquals("Load: broken", records.get(0).getMessage());
    assertSame(failure, records.get(0).getThrown());
  }

  @Test
  void namesTheComponentOfTheThread() {
    JulLogBackend backend = new JulLogBackend();
    backend.put("component", "Microphone");
    backend.log(LogBackend.Level.WARN, "No input");
    backend.remove("component");
    backend.log(LogBackend.Level.DEBUG, "quiet");

    assertEquals("[Microphone] No input", records.get(0).getMessage());
    assertEquals(Level.WARNING, records.get(0).getLevel());
    assertEquals("quiet", records.get(1).getMessage());
    assertNull(backend.get("component"));
  }

  @Test
  void skipsWhatTheLevelHides() {
    logger.setLevel(Level.INFO);

    new JulLogBackend().log(LogBackend.Level.DEBUG, "{}", "not shown");

    assertEquals(0, records.size());
  }
}
