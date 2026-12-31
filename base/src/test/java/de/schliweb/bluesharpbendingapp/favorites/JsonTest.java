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
package de.schliweb.bluesharpbendingapp.favorites;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

  @Test
  void readsWhatTheLibraryWroteBefore() {
    // As org.json wrote the favourites of earlier versions.
    String stored =
        "[{\"sortOrder\":0,\"holes\":10,\"createdAt\":1700000000000,\"tuningHash\":null,"
            + "\"label\":\"Mein \\\"Blues\\\" \\u00e4\\/b\",\"id\":\"a-1\",\"tuningId\":\"RICHTER\","
            + "\"key\":\"C\"}]";

    Object read = Json.read(stored);

    Map<?, ?> first = (Map<?, ?>) ((List<?>) read).get(0);
    assertEquals(0L, first.get("sortOrder"));
    assertEquals(10L, first.get("holes"));
    assertEquals(1700000000000L, first.get("createdAt"));
    assertNull(first.get("tuningHash"));
    assertEquals("Mein \"Blues\" ä/b", first.get("label"));
    assertEquals("RICHTER", first.get("tuningId"));
  }

  @Test
  void readsNestedValuesAndNumbers() {
    Object read = Json.read(" { \"a\" : [ 1 , -2.5 , true , false , null , {} , [] ] } ");

    assertEquals(
        java.util.Arrays.asList(1L, -2.5, true, false, null, Map.of(), List.of()),
        ((Map<?, ?>) read).get("a"));
  }

  @Test
  void whatIsWrittenIsReadAgain() {
    String odd = "Zeile\n\"Tab\"\t\\ \u0001 ♯ 日本";

    assertEquals(odd, Json.read(Json.write(odd)));
    assertEquals("null", Json.write(null));
  }

  @Test
  void refusesWhatIsNotJson() {
    for (String wrong : new String[] {"", "[1,", "{\"a\"}", "[1] 2", "nope", "\"open", "[1 2]"}) {
      assertThrows(IllegalArgumentException.class, () -> Json.read(wrong), wrong);
    }
  }
}
