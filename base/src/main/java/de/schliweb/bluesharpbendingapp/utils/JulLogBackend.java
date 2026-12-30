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

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Logger;

/** Logging through {@code java.util.logging}, for platforms without SLF4J (Android). */
final class JulLogBackend implements LogBackend {

  private static final Logger LOG = Logger.getLogger("LetsBend");

  private final ThreadLocal<Map<String, String>> context = ThreadLocal.withInitial(HashMap::new);

  @Override
  public void log(Level level, String format, Object... args) {
    java.util.logging.Level julLevel =
        switch (level) {
          case DEBUG -> java.util.logging.Level.FINE;
          case INFO -> java.util.logging.Level.INFO;
          case WARN -> java.util.logging.Level.WARNING;
          case ERROR -> java.util.logging.Level.SEVERE;
        };
    if (!LOG.isLoggable(julLevel)) {
      return;
    }
    StringBuilder message = new StringBuilder(format.length() + 32);
    int used = 0;
    int from = 0;
    int at;
    while (used < args.length && (at = format.indexOf("{}", from)) >= 0) {
      message.append(format, from, at).append(args[used++]);
      from = at + 2;
    }
    message.append(format, from, format.length());
    Throwable thrown =
        used < args.length && args[args.length - 1] instanceof Throwable t ? t : null;
    String component = context.get().get("component");
    String text = component == null ? message.toString() : "[" + component + "] " + message;
    if (thrown == null) {
      LOG.log(julLevel, text);
    } else {
      LOG.log(julLevel, text, thrown);
    }
  }

  @Override
  public void put(String key, String value) {
    context.get().put(key, value);
  }

  @Override
  public String get(String key) {
    return context.get().get(key);
  }

  @Override
  public void remove(String key) {
    context.get().remove(key);
  }

  @Override
  public void clear() {
    context.get().clear();
  }
}
