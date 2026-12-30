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
package de.schliweb.bluesharpbendingapp.utils.ncnn;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Finds and loads the native NCNN library ({@code bluesharp_ncnn}), built from the {@code
 * external/ncnn} submodule and {@code native/ncnn-bridge}.
 *
 * <p>Three places, tried in order:
 *
 * <ol>
 *   <li>The file named by the system property {@value #LIBRARY_PROPERTY} - how the tests of this
 *       module find the library that {@code gradle/ncnn-host.gradle} builds.
 *   <li>The classpath resource {@code /native/<library file>} - how the desktop app ships it,
 *       inside its jar. It is copied to a temporary file, because the system can only load a
 *       library from a file.
 *   <li>The system's own search ({@link System#loadLibrary}) - on Android, where the library is
 *       part of the app ({@code jniLibs}).
 * </ol>
 */
final class NcnnLibrary {

  /** System property that names the library file. */
  static final String LIBRARY_PROPERTY = "bluesharp.ncnn.library";

  private static final String NAME = "bluesharp_ncnn";

  private static boolean loaded;

  private NcnnLibrary() {}

  /**
   * Loads the library once.
   *
   * @throws IOException if the library in the jar cannot be copied to a file
   * @throws UnsatisfiedLinkError if the library is in none of the places or the system refuses to
   *     load it
   */
  static synchronized void loadIfNeeded() throws IOException {
    if (loaded) {
      return;
    }
    String given = System.getProperty(LIBRARY_PROPERTY);
    if (given != null && !given.isEmpty()) {
      System.load(new File(given).getAbsolutePath());
    } else {
      Path extracted = extractFromClasspath();
      if (extracted != null) {
        System.load(extracted.toAbsolutePath().toString());
      } else {
        System.loadLibrary(NAME);
      }
    }
    loaded = true;
  }

  private static Path extractFromClasspath() throws IOException {
    String fileName = System.mapLibraryName(NAME);
    try (InputStream in = NcnnLibrary.class.getResourceAsStream("/native/" + fileName)) {
      if (in == null) {
        return null;
      }
      Path dir = Files.createTempDirectory("bluesharp-ncnn");
      Path file = dir.resolve(fileName);
      Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
      // Windows keeps a loaded library locked, so these are no-ops there; the files are small.
      file.toFile().deleteOnExit();
      dir.toFile().deleteOnExit();
      return file;
    }
  }
}
