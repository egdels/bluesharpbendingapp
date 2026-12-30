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
 * ONNX Runtime's and those of the components linked into the ONNX Runtime libraries.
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
            "5_ONNXRuntime_LICENSE.txt",
            "6_ONNXRuntime_ThirdPartyNotices.txt"),
        files.stream().sorted().toList());
  }

  @Test
  public void theTextsAreTheExpectedOnes() throws IOException {
    assertTrue(read("5_ONNXRuntime_LICENSE.txt").contains("Microsoft Corporation"));
    assertTrue(read("3_BasicPitch_LICENSE.txt").contains("Apache License"));
    assertTrue(read("2_LetsBend_NOTICE.txt").contains("built from source"));
    assertTrue(read("6_ONNXRuntime_ThirdPartyNotices.txt").length() > 10_000);
  }

  private static String read(String file) throws IOException {
    Context context = ApplicationProvider.getApplicationContext();
    try (InputStream in = context.getAssets().open("licenses/" + file)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
