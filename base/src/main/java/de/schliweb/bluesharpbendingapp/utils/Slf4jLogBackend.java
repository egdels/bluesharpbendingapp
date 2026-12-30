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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

/** Logging through SLF4J. The only class that refers to it; loaded only if SLF4J is present. */
final class Slf4jLogBackend implements LogBackend {

  private static Logger log = LoggerFactory.getLogger(LoggingUtils.class);

  /**
   * Sets the logger instance for testing purposes. This method should only be used in test code.
   *
   * @param logger the logger to use
   */
  static void setLogger(Logger logger) {
    log = logger;
  }

  @Override
  public void log(Level level, String format, Object... args) {
    // The overload SLF4J offers for that many arguments, as a direct call would choose it.
    switch (args.length) {
      case 0 -> {
        switch (level) {
          case DEBUG -> log.debug(format);
          case INFO -> log.info(format);
          case WARN -> log.warn(format);
          case ERROR -> log.error(format);
        }
      }
      case 1 -> {
        switch (level) {
          case DEBUG -> log.debug(format, args[0]);
          case INFO -> log.info(format, args[0]);
          case WARN -> log.warn(format, args[0]);
          case ERROR -> log.error(format, args[0]);
        }
      }
      case 2 -> {
        switch (level) {
          case DEBUG -> log.debug(format, args[0], args[1]);
          case INFO -> log.info(format, args[0], args[1]);
          case WARN -> log.warn(format, args[0], args[1]);
          case ERROR -> log.error(format, args[0], args[1]);
        }
      }
      default -> {
        switch (level) {
          case DEBUG -> log.debug(format, args);
          case INFO -> log.info(format, args);
          case WARN -> log.warn(format, args);
          case ERROR -> log.error(format, args);
        }
      }
    }
  }

  @Override
  public void put(String key, String value) {
    MDC.put(key, value);
  }

  @Override
  public String get(String key) {
    return MDC.get(key);
  }

  @Override
  public void remove(String key) {
    MDC.remove(key);
  }

  @Override
  public void clear() {
    MDC.clear();
  }
}
