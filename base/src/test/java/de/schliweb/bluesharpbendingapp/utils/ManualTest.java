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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.schliweb.bluesharpbendingapp.utils.Manual.Kind;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ManualTest {

  @Test
  void readsTitleHeadingsParagraphsAndItems() {
    Manual manual =
        Manual.read(
            "# The title\n\nA paragraph\nover two lines.\n\n## A heading\n\n"
                + "- An item\n  that goes on.\n- Another\nNot part of the item.\n",
            "none");

    assertEquals("The title", manual.title());
    assertEquals(
        List.of(Kind.PARAGRAPH, Kind.HEADING, Kind.ITEM, Kind.ITEM, Kind.PARAGRAPH),
        manual.blocks().stream().map(Manual.Block::kind).toList());
    assertEquals("A paragraph over two lines.", manual.blocks().get(0).text());
    assertEquals("A heading", manual.blocks().get(1).text());
    assertEquals("An item that goes on.", manual.blocks().get(2).text());
    assertEquals("Not part of the item.", manual.blocks().get(4).text());
  }

  @Test
  void aFileWithoutATitleGetsTheOneGiven() {
    assertEquals("Help", Manual.read("Only words.", "Help").title());
  }

  @Test
  void strongWordsAreSetApartAndALoneMarkStaysAsWritten() {
    assertEquals(
        List.of(
            new Manual.Words("Press ", false),
            new Manual.Words("Start", true),
            new Manual.Words(" now.", false)),
        Manual.words("Press **Start** now."));
    assertEquals(List.of(new Manual.Words("2 ** 3", false)), Manual.words("2 ** 3"));
  }

  @Test
  void theFileOfALanguageComesBeforeTheEnglishOne() {
    assertEquals(List.of("HELP.de.md", "HELP.md"), Manual.files("de"));
    assertEquals(List.of("HELP.md"), Manual.files("en"));
    assertEquals(List.of("HELP.md"), Manual.files(""));
  }

  @Test
  void theHtmlHoldsListsTogetherAndEscapesWhatIsWritten() {
    String html = Manual.read("## A <b>\n\n- one\n- **two** & more\n\nEnd.", "t").html();

    assertEquals(
        "<h2>A &lt;b&gt;</h2>\n<ul>\n<li>one</li>\n<li><strong>two</strong> &amp; more</li>\n"
            + "</ul>\n<p>End.</p>\n",
        html);
  }

  /** The help files themselves: every language has the sections of the English one. */
  @Test
  void everyHelpFileHasTheSectionsOfTheEnglishOne() throws IOException {
    Path folder = Path.of("..", "help");
    assertTrue(Files.isDirectory(folder), "The folder help is missing");
    Manual english = read(folder.resolve(Manual.FILE));
    assertFalse(english.blocks().isEmpty());
    try (Stream<Path> files = Files.list(folder)) {
      for (Path file : files.filter(f -> f.getFileName().toString().endsWith(".md")).toList()) {
        Manual manual = read(file);
        assertEquals(
            kinds(english), kinds(manual), file.getFileName() + " is built unlike " + Manual.FILE);
        for (Manual.Block block : manual.blocks()) {
          assertFalse(block.text().contains("**"), "A lone ** in " + file + ": " + block.text());
          assertFalse(block.text().contains("]("), "A link in " + file + ": " + block.text());
        }
      }
    }
  }

  private static Manual read(Path file) throws IOException {
    return Manual.read(Files.readString(file, StandardCharsets.UTF_8), "none");
  }

  private static List<Kind> kinds(Manual manual) {
    return manual.blocks().stream().map(Manual.Block::kind).toList();
  }
}
