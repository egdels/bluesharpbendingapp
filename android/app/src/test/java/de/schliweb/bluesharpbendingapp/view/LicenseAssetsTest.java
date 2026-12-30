package de.schliweb.bluesharpbendingapp.view;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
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
    Context context = ApplicationProvider.getApplicationContext();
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

  private static String read(String file) throws IOException {
    Context context = ApplicationProvider.getApplicationContext();
    try (InputStream in = context.getAssets().open("licenses/" + file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
