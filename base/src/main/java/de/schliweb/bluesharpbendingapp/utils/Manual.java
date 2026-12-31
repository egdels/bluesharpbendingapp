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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A text the app shows to its users: the help or the privacy policy. Each is written once, in the
 * folder {@code help} of the repository: {@code HELP.md} and {@code PRIVACY.md} in English, {@code
 * HELP.<language>.md} and {@code PRIVACY.<language>.md} for other languages. The builds put these
 * files into the desktop app, the Android app and the website, and each shows them with its own
 * parts; nothing of these texts is written anywhere else.
 *
 * <p>The files use a small part of Markdown, and this class reads just that: a title after "# ",
 * headings after "## ", paragraphs, list items after "- " (whose further lines are indented), and
 * {@code **strong**} words. There are no pictures or tables; an address is written out, and the
 * website makes a link of it.
 */
public record Manual(String title, List<Block> blocks) {

  /** What a block is. */
  public enum Kind {
    HEADING,
    PARAGRAPH,
    ITEM
  }

  /** A heading, a paragraph or a list item, as a run of words. */
  public record Block(Kind kind, List<Words> words) {

    /** The words without their emphasis. */
    public String text() {
      StringBuilder out = new StringBuilder();
      for (Words part : words) {
        out.append(part.text());
      }
      return out.toString();
    }
  }

  /** An address in a text: up to the next space, bracket or quote, without a closing mark. */
  private static final Pattern ADDRESS =
      Pattern.compile("https://[A-Za-z0-9._~:/?#@!$%&*+,;=-]*[A-Za-z0-9/#=-]");

  /** Words that are all strong or all plain. */
  public record Words(String text, boolean strong) {}

  /** The name of the help. */
  public static final String HELP = "HELP";

  /** The name of the privacy policy of the apps. */
  public static final String PRIVACY = "PRIVACY";

  /**
   * The names of the files to look for, in this order, for a language: the one of the language,
   * then the English one.
   *
   * @param name {@link #HELP} or {@link #PRIVACY}
   * @param language a language as {@link Locale#getLanguage()} gives it, such as "de"
   */
  public static List<String> files(String name, String language) {
    String english = name + ".md";
    if (language == null || language.isEmpty() || "en".equals(language)) {
      return List.of(english);
    }
    return List.of(name + "." + language.toLowerCase(Locale.ROOT) + ".md", english);
  }

  /**
   * Reads a help file.
   *
   * @param markdown the text of the file
   * @param fallbackTitle the title if the file has none
   */
  public static Manual read(String markdown, String fallbackTitle) {
    List<Block> blocks = new ArrayList<>();
    String title = fallbackTitle;
    StringBuilder open = new StringBuilder();
    Kind kind = null;
    for (String raw : markdown.split("\\r?\\n", -1)) {
      String line = raw.strip();
      boolean continuesItem = kind == Kind.ITEM && raw.startsWith("  ") && !line.isEmpty();
      boolean continuesParagraph =
          kind == Kind.PARAGRAPH && !line.isEmpty() && !line.startsWith("#") && !isItem(raw);
      if (continuesItem || continuesParagraph) {
        open.append(' ').append(line);
        continue;
      }
      if (kind != null) {
        blocks.add(new Block(kind, words(open.toString())));
        open.setLength(0);
        kind = null;
      }
      if (line.isEmpty()) {
        continue;
      }
      if (raw.startsWith("## ")) {
        blocks.add(new Block(Kind.HEADING, words(line.substring(3).strip())));
      } else if (raw.startsWith("# ")) {
        title = line.substring(2).strip();
      } else if (isItem(raw)) {
        kind = Kind.ITEM;
        open.append(line.substring(2).strip());
      } else {
        kind = Kind.PARAGRAPH;
        open.append(line);
      }
    }
    if (kind != null) {
      blocks.add(new Block(kind, words(open.toString())));
    }
    return new Manual(title, List.copyOf(blocks));
  }

  private static boolean isItem(String raw) {
    return raw.startsWith("- ");
  }

  /** Splits a text at its {@code **} marks; a mark without its partner stays as written. */
  static List<Words> words(String text) {
    List<Words> out = new ArrayList<>();
    int at = 0;
    while (at < text.length()) {
      int from = text.indexOf("**", at);
      int to = from < 0 ? -1 : text.indexOf("**", from + 2);
      if (to < 0) {
        out.add(new Words(text.substring(at), false));
        break;
      }
      if (from > at) {
        out.add(new Words(text.substring(at, from), false));
      }
      if (to > from + 2) {
        out.add(new Words(text.substring(from + 2, to), true));
      }
      at = to + 2;
    }
    return List.copyOf(out);
  }

  /**
   * The text as a piece of HTML, for the website: {@code h2}, {@code p}, {@code ul} with {@code
   * li}, and {@code strong}. Everything written in the file is escaped; an address starting with
   * https:// becomes a link.
   */
  public String html() {
    StringBuilder out = new StringBuilder();
    boolean inList = false;
    for (Block block : blocks) {
      boolean isItem = block.kind() == Kind.ITEM;
      if (inList && !isItem) {
        out.append("</ul>\n");
      }
      if (!inList && isItem) {
        out.append("<ul>\n");
      }
      inList = isItem;
      String tag = block.kind() == Kind.HEADING ? "h2" : isItem ? "li" : "p";
      out.append('<').append(tag).append('>');
      for (Words part : block.words()) {
        String escaped =
            part.text().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        escaped = ADDRESS.matcher(escaped).replaceAll("<a href=\"$0\">$0</a>");
        out.append(part.strong() ? "<strong>" + escaped + "</strong>" : escaped);
      }
      out.append("</").append(tag).append(">\n");
    }
    if (inList) {
      out.append("</ul>\n");
    }
    return out.toString();
  }
}
