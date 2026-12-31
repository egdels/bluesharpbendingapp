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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Where the app starts: sets up the log and hands over to {@link MainDesktop}. A class of its own
 * that is no JavaFX application, so that the app starts from a plain jar.
 *
 * <p>The log is written with the JDK's own logging, to a few files of limited size in the log
 * directory of the system. {@code --logging.profile=PROD}, as the packages are started, logs what
 * matters; without it everything is logged, to the console as well.
 */
public class Launcher {

  /** The system property that names another log directory than the system's. */
  static final String LOG_DIR_PROPERTY = "bluesharpbendingapp.log.dir";

  /** The name of the logger the shared code writes to. */
  static final String LOGGER = "LetsBend";

  private static final int LOG_FILE_BYTES = 1_000_000;
  private static final int LOG_FILES = 3;

  // Kept, or the logger and its settings could be collected.
  @SuppressWarnings("UnusedVariable")
  private static Logger logger;

  /**
   * Starts the app.
   *
   * @param args the arguments of the command line
   */
  public static void main(String[] args) {
    String profile = "DEV";
    for (String arg : args) {
      if (arg.startsWith("--logging.profile=")) {
        profile = arg.substring("--logging.profile=".length()).toUpperCase(Locale.ROOT);
        break;
      }
    }
    configureLogging(logDirectory(), "PROD".equals(profile));
    MainDesktop.main(args);
  }

  private static Path logDirectory() {
    String configured = System.getProperty(LOG_DIR_PROPERTY);
    return configured == null || configured.isBlank()
        ? AppDirectories.forCurrentUser().logDir()
        : Paths.get(configured);
  }

  /**
   * Sets up the log.
   *
   * @param directory where the log files are written
   * @param isProduction whether only what matters is logged, and nothing to the console
   */
  static void configureLogging(Path directory, boolean isProduction) {
    System.setProperty(
        "java.util.logging.SimpleFormatter.format", "%1$tF %1$tT.%1$tL %4$-7s %5$s%6$s%n");
    Logger log = Logger.getLogger(LOGGER);
    Level level = isProduction ? Level.INFO : Level.FINE;
    log.setLevel(level);
    log.setUseParentHandlers(false);
    for (var handler : log.getHandlers()) {
      log.removeHandler(handler);
      handler.close();
    }
    if (!isProduction) {
      ConsoleHandler console = new ConsoleHandler();
      console.setLevel(level);
      log.addHandler(console);
    }
    try {
      Files.createDirectories(directory);
      FileHandler file =
          new FileHandler(
              directory.resolve("letsbend.%g.log").toString(), LOG_FILE_BYTES, LOG_FILES, true);
      file.setLevel(level);
      file.setFormatter(new SimpleFormatter());
      log.addHandler(file);
    } catch (IOException | SecurityException e) {
      // The app works without a log file.
      System.err.println("No log file in " + directory + ": " + e.getMessage());
    }
    logger = log;
  }
}
