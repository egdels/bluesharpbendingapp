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

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppGraphTest {

  @TempDir Path dir;

  @Test
  void legacyFavoritesAreCopiedOnce() throws Exception {
    Path legacyDir = Files.createDirectories(dir.resolve("legacy"));
    Path legacy = legacyDir.resolve(AppGraph.FAVORITES_FILE);
    Files.writeString(legacy, "[\"old\"]", StandardCharsets.UTF_8);
    Path target = dir.resolve("data").resolve(AppGraph.FAVORITES_FILE);

    AppGraph.migrateLegacyFavorites(legacyDir, target);
    assertEquals("[\"old\"]", Files.readString(target, StandardCharsets.UTF_8));
    assertTrue(Files.exists(legacy), "the old file stays in place");

    // An existing file at the new location is never overwritten.
    Files.writeString(target, "[\"new\"]", StandardCharsets.UTF_8);
    AppGraph.migrateLegacyFavorites(legacyDir, target);
    assertEquals("[\"new\"]", Files.readString(target, StandardCharsets.UTF_8));
  }

  @Test
  void nothingHappensWithoutLegacyFavorites() {
    Path target = dir.resolve("data").resolve(AppGraph.FAVORITES_FILE);
    AppGraph.migrateLegacyFavorites(dir.resolve("missing"), target);
    assertFalse(Files.exists(target));
  }

  @Test
  void theFavoritesOfAnEarlierVersionAreReadAndKeptInTheDataFolder() throws Exception {
    Path legacyDir = Files.createDirectories(dir.resolve("legacy"));
    // As the library of the earlier versions wrote them.
    Files.writeString(
        legacyDir.resolve(AppGraph.FAVORITES_FILE),
        "[{\"sortOrder\":0,\"holes\":10,\"createdAt\":1700000000000,\"tuningHash\":null,"
            + "\"label\":\"Mein Blues\",\"id\":\"a-1\",\"tuningId\":\"RICHTER\",\"key\":\"G\"}]",
        StandardCharsets.UTF_8);

    TestApp app = TestApp.start(dir);
    try {
      assertEquals(1, app.graph.favorites().load().size());
      assertEquals("Mein Blues", app.graph.favorites().load().get(0).label);
      assertEquals("G", app.graph.favorites().load().get(0).key);
      assertTrue(Files.exists(dir.resolve("data").resolve(AppGraph.FAVORITES_FILE)));
    } finally {
      app.stop();
    }
  }
}
