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

/**
 * Where {@link LoggingUtils} and {@link LoggingContext} write to. With SLF4J on the classpath
 * (desktop, web) that is SLF4J, as before; without it (Android) it is {@code java.util.logging},
 * which every platform has, so the app needs no logging library.
 */
interface LogBackend {

  /** The four levels the application uses. */
  enum Level {
    DEBUG,
    INFO,
    WARN,
    ERROR
  }

  /**
   * Writes a message.
   *
   * @param level the level
   * @param format the message, with <code>{}</code> for each argument
   * @param args the arguments; a {@link Throwable} after the last placeholder's argument is logged
   *     with its stack trace
   */
  void log(Level level, String format, Object... args);

  /**
   * Sets a value of the calling thread's context.
   *
   * @param key the key
   * @param value the value
   */
  void put(String key, String value);

  /**
   * Returns a value of the calling thread's context.
   *
   * @param key the key
   * @return the value, or null
   */
  String get(String key);

  /**
   * Removes a value from the calling thread's context.
   *
   * @param key the key
   */
  void remove(String key);

  /** Empties the calling thread's context. */
  void clear();

  /**
   * Returns the backend of this process.
   *
   * @return SLF4J if it is on the classpath, else java.util.logging
   */
  static LogBackend current() {
    return Holder.BACKEND;
  }

  /** Chooses the backend once, at the first use. */
  final class Holder {
    static final LogBackend BACKEND = choose();

    private Holder() {}

    private static LogBackend choose() {
      try {
        Class.forName("org.slf4j.LoggerFactory");
        return new Slf4jLogBackend();
      } catch (ClassNotFoundException | LinkageError e) {
        return new JulLogBackend();
      }
    }
  }
}
