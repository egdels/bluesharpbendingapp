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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Handler;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherTest {

  @TempDir Path dir;

  @AfterEach
  void closeTheLog() {
    Logger log = Logger.getLogger(Launcher.LOGGER);
    for (Handler handler : log.getHandlers()) {
      log.removeHandler(handler);
      handler.close();
    }
    log.setUseParentHandlers(true);
    log.setLevel(null);
  }

  private String log() throws Exception {
    for (Handler handler : Logger.getLogger(Launcher.LOGGER).getHandlers()) {
      handler.flush();
    }
    return Files.readString(dir.resolve("logs").resolve("letsbend.0.log"));
  }

  @Test
  void theSharedCodeLogsToAFileInTheLogDirectory() throws Exception {
    Launcher.configureLogging(dir.resolve("logs"), false);

    LoggingUtils.logDebug("a detail");
    LoggingUtils.logError("something failed", new IllegalStateException("the cause"));

    String log = log();
    assertTrue(log.contains("a detail"), log);
    assertTrue(log.contains("something failed"), log);
    assertTrue(log.contains("the cause"), log);
  }

  @Test
  void aPackagedAppLogsOnlyWhatMatters() throws Exception {
    Launcher.configureLogging(dir.resolve("logs"), true);

    LoggingUtils.logDebug("a detail");
    LoggingUtils.logWarning("a warning");

    String log = log();
    assertFalse(log.contains("a detail"), log);
    assertTrue(log.contains("a warning"), log);
  }
}
