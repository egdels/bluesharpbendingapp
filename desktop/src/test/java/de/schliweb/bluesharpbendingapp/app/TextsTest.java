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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class TextsTest {

  private static final String[] LANGUAGES = {"de", "es", "fr", "ja", "zh"};

  private static Set<String> keys(Locale locale) {
    ResourceBundle bundle =
        ResourceBundle.getBundle(
            "i18n.messages",
            locale,
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    Set<String> own = new TreeSet<>();
    // Only what the file of the language itself says, not what it inherits.
    for (String key : bundle.keySet()) {
      if (bundle.containsKey(key)) {
        own.add(key);
      }
    }
    return own;
  }

  @Test
  void everyLanguageSaysEverything() throws IOException {
    Set<String> all = keys(Locale.ROOT);
    assertFalse(all.isEmpty());
    for (String language : LANGUAGES) {
      Path file = Path.of("src/main/resources/i18n/messages_" + language + ".properties");
      Set<String> own = new TreeSet<>();
      for (String line : Files.readAllLines(file)) {
        if (!line.isBlank() && !line.startsWith("#") && line.contains("=")) {
          String value = line.substring(line.indexOf('=') + 1);
          assertFalse(value.isBlank(), language + ": " + line);
          own.add(line.substring(0, line.indexOf('=')));
        }
      }
      assertEquals(all, own, language);
    }
  }

  @Test
  void everyTextTheCodeAsksForIsThere() throws IOException {
    Set<String> all = keys(Locale.ROOT);
    Set<String> asked = new TreeSet<>();
    Pattern name =
        Pattern.compile("\"((?:main|harp|training|settings|about|favorites|dialog)\\.[a-z.]+)\"");
    try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
      for (Path file : files.filter(each -> each.toString().endsWith(".java")).toList()) {
        Matcher matcher = name.matcher(Files.readString(file));
        while (matcher.find()) {
          asked.add(matcher.group(1));
        }
      }
    }
    assertTrue(asked.size() > 40, asked.toString());
    asked.removeAll(all);
    assertEquals(Set.of(), asked, "asked for and missing");
  }

  @Test
  void aTextThatIsMissingShowsItsName() {
    Texts.use(Locale.ENGLISH);
    assertEquals("no.such.text", Texts.get("no.such.text"));
    assertEquals("Version: 1.2", Texts.get("about.version", "1.2"));
  }
}
