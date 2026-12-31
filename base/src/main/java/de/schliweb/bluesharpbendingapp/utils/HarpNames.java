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

import java.util.Locale;

/**
 * What keys and tunings are called where a person reads them. The app stores and compares them by
 * the names of their constants ("LF_HASH", "PADDYRICHTER"); harmonicas are sold as "Low F#" and
 * "Paddy Richter", in every language, so these names are not translated.
 */
public final class HarpNames {

  private HarpNames() {}

  /** The name of a key: "A_FLAT" is Ab, "HG" High G, "LF_HASH" Low F#, "LLE" Double Low E. */
  public static String key(String id) {
    if (id == null || id.isEmpty()) {
      return "";
    }
    String rest = id;
    String register = "";
    // No plain key begins with L or H: the letter before the note tells the register.
    if (rest.startsWith("LL") && rest.length() > 2) {
      register = "Double Low ";
      rest = rest.substring(2);
    } else if (rest.startsWith("L") && rest.length() > 1) {
      register = "Low ";
      rest = rest.substring(1);
    } else if (rest.startsWith("H") && rest.length() > 1) {
      register = "High ";
      rest = rest.substring(1);
    }
    String note;
    if (rest.endsWith("_FLAT")) {
      note = rest.substring(0, rest.length() - 5) + "b";
    } else if (rest.endsWith("_HASH")) {
      note = rest.substring(0, rest.length() - 5) + "#";
    } else {
      note = rest;
    }
    if (!note.matches("[A-G][b#]?")) {
      return id;
    }
    return register + note;
  }

  /** The name of a tuning: "PADDYRICHTER" is Paddy Richter, "HARMONICMOLL" Harmonic Minor. */
  public static String tuning(String id) {
    if (id == null || id.isEmpty()) {
      return "";
    }
    switch (id) {
      case "PADDYRICHTER":
        return "Paddy Richter";
      case "HARMONICMOLL":
        return "Harmonic Minor";
      case "NATURALMOLL":
        return "Natural Minor";
      case "MELODYMAKER":
        return "Melody Maker";
      default:
        if (!id.matches("[A-Z]+")) {
          return id;
        }
        return id.charAt(0) + id.substring(1).toLowerCase(Locale.ROOT);
    }
  }

  /** The names of several keys, in their order. */
  public static String[] keys(String[] ids) {
    String[] names = new String[ids.length];
    for (int i = 0; i < ids.length; i++) {
      names[i] = key(ids[i]);
    }
    return names;
  }

  /** The names of several tunings, in their order. */
  public static String[] tunings(String[] ids) {
    String[] names = new String[ids.length];
    for (int i = 0; i < ids.length; i++) {
      names[i] = tuning(ids[i]);
    }
    return names;
  }
}
