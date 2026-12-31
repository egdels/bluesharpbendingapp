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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The licence texts the apps carry: the files by their names, what each is called in a list, and a
 * form of a text that reads well in a narrow dialog.
 */
public final class LicenseTexts {

  /** The files in the order they are listed, and what each is called. */
  public static final Map<String, String> TITLES = titles();

  /**
   * The same for the desktop app, which also passes on JavaFX and, in its packages, a Java runtime:
   * both come under the GPL with the Classpath Exception.
   */
  public static final Map<String, String> DESKTOP_TITLES = desktopTitles();

  /** A line drawn with twenty or more of the same sign. */
  private static final Pattern RULE = Pattern.compile("([-=*_])\\1{19,}");

  private LicenseTexts() {}

  private static Map<String, String> desktopTitles() {
    Map<String, String> titles = new LinkedHashMap<>(titles());
    titles.put("6_OpenJFX_LICENSE.txt", "JavaFX and Java runtime – GPL 2 with Classpath Exception");
    return Collections.unmodifiableMap(titles);
  }

  private static Map<String, String> titles() {
    Map<String, String> titles = new LinkedHashMap<>();
    titles.put("1_LetsBend_LICENSE.txt", "Let's Bend – MIT License");
    titles.put("2_LetsBend_NOTICE.txt", "Let's Bend – Notices");
    titles.put("3_BasicPitch_LICENSE.txt", "Basic Pitch – Apache License 2.0");
    titles.put("4_BasicPitch_NOTICE.txt", "Basic Pitch – Notice");
    titles.put("5_NCNN_LICENSE.txt", "NCNN – BSD 3-Clause License");
    return Collections.unmodifiableMap(titles);
  }

  /**
   * What a licence text is called in the list: by its project and licence if it is one of those the
   * apps are known to carry, else by its file, "6_Other_LICENSE.txt" as "Other LICENSE".
   *
   * @param fileName the name of the file
   * @return the title
   */
  public static String title(String fileName) {
    String known = DESKTOP_TITLES.get(fileName);
    if (known != null) {
      return known;
    }
    String name =
        fileName.endsWith(".txt") ? fileName.substring(0, fileName.length() - 4) : fileName;
    return name.replaceFirst("^\\d+_", "").replace('_', ' ');
  }

  /**
   * Makes a licence text fit a narrow dialog. The files are broken into lines of about 75
   * characters, which are broken again in a narrow dialog and leave every second line short: lines
   * that belong to one paragraph are joined, unless a line ends a sentence, and rules of dashes are
   * cut to a length that fits. The wording is not changed.
   *
   * @param text the text of the file
   * @return the text to show
   */
  public static String readable(String text) {
    String[] lines = text.replace("\r", "").split("\n", -1);
    StringBuilder out = new StringBuilder(text.length());
    for (int i = 0; i < lines.length; i++) {
      String line = RULE.matcher(lines[i]).replaceAll("$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1$1");
      out.append(line);
      if (i == lines.length - 1) {
        break;
      }
      String next = lines[i + 1];
      boolean continues =
          line.length() >= 50
              && !line.endsWith(".")
              && !next.isEmpty()
              && Character.isLetterOrDigit(next.charAt(0))
              && Character.isLetterOrDigit(line.charAt(0));
      out.append(continues ? ' ' : '\n');
    }
    return out.toString();
  }
}
