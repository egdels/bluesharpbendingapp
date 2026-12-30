package de.schliweb.bluesharpbendingapp.app;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Tests that the app carries the licence texts it has to pass on: its own, the Basic Pitch model's,
 * and NCNN's, which includes the notices of the components contained in NCNN.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class LicenseAssetsTest {

  @Test
  public void allLicenseTextsArePackaged() throws IOException {
    Context context = RuntimeEnvironment.getApplication();
    List<String> files = Arrays.asList(context.getAssets().list("licenses"));

    assertEquals(
        List.of(
            "1_LetsBend_LICENSE.txt",
            "2_LetsBend_NOTICE.txt",
            "3_BasicPitch_LICENSE.txt",
            "4_BasicPitch_NOTICE.txt",
            "5_NCNN_LICENSE.txt"),
        files.stream().sorted().toList());
  }

  @Test
  public void theTextsAreTheExpectedOnes() throws IOException {
    assertTrue(read("5_NCNN_LICENSE.txt").contains("BSD 3-Clause License"));
    assertTrue(read("5_NCNN_LICENSE.txt").contains("Tencent"));
    assertTrue(read("3_BasicPitch_LICENSE.txt").contains("Apache License"));
    assertTrue(read("2_LetsBend_NOTICE.txt").contains("built from source"));
  }

  @Test
  public void everyPackagedTextHasATitleOfItsOwn() throws IOException {
    Context context = RuntimeEnvironment.getApplication();
    for (String file : context.getAssets().list("licenses")) {
      String title = AboutScreen.title(file);
      assertTrue(file + " is called " + title, title.contains(" – "));
    }
    assertEquals("NCNN – BSD 3-Clause License", AboutScreen.title("5_NCNN_LICENSE.txt"));
    assertEquals("Other LICENSE", AboutScreen.title("6_Other_LICENSE.txt"));
  }

  @Test
  public void aTextIsMadeToFitANarrowDialog() {
    String text =
        "Tencent is pleased to support the open source community by making ncnn\n"
            + "available.\n"
            + "\n"
            + "Short line\n"
            + "next\n"
            + "------------------------------------------------------------------------\n"
            + "  1. An indented line that is long enough to be taken for a paragraph line\n"
            + "  2. stays";
    assertEquals(
        "Tencent is pleased to support the open source community by making ncnn available.\n"
            + "\n"
            + "Short line\n"
            + "next\n"
            + "--------------------\n"
            + "  1. An indented line that is long enough to be taken for a paragraph line\n"
            + "  2. stays",
        AboutScreen.readable(text));
  }

  private static String read(String file) throws IOException {
    Context context = RuntimeEnvironment.getApplication();
    try (InputStream in = context.getAssets().open("licenses/" + file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
