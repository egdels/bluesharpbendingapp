package de.schliweb.bluesharpbendingapp.app;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.StyleSpan;
import de.schliweb.bluesharpbendingapp.utils.Manual;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Tests that the app carries the help, which is written once in the folder help of the repository,
 * and shows it in the language of the device or in English.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class HelpAssetsTest {

  private final Context context = RuntimeEnvironment.getApplication();

  @Test
  public void theHelpIsPackagedInEnglishAndGerman() {
    assertEquals("Let's Bend Help", AboutScreen.manual(context, Manual.HELP, "en").title());
    assertEquals("Let's Bend Hilfe", AboutScreen.manual(context, Manual.HELP, "de").title());
  }

  @Test
  public void aLanguageWithoutHelpGetsTheEnglishOne() {
    assertEquals("Let's Bend Help", AboutScreen.manual(context, Manual.HELP, "xx").title());
  }

  @Test
  public void thePrivacyPolicyIsPackagedInEveryLanguageOfTheApp() {
    String english = "Privacy Policy of the Let's Bend Apps";
    assertEquals(english, AboutScreen.manual(context, Manual.PRIVACY, "en").title());
    for (String language : new String[] {"de", "es", "fr", "ja", "zh"}) {
      Manual manual = AboutScreen.manual(context, Manual.PRIVACY, language);
      assertNotEquals(language, english, manual.title());
      assertTrue(
          language, AboutScreen.words(context, manual).toString().contains("api.github.com"));
    }
  }

  @Test
  public void theTextHoldsEveryBlockAndSetsStrongWordsBold() {
    Manual manual = AboutScreen.manual(context, Manual.HELP, "en");
    assertNotNull(manual);

    CharSequence words = AboutScreen.words(context, manual);

    String text = words.toString();
    for (Manual.Block block : manual.blocks()) {
      assertTrue(block.text(), text.contains(block.text()));
    }
    int at = text.indexOf("Settings");
    StyleSpan[] spans = ((Spanned) words).getSpans(at, at + 1, StyleSpan.class);
    assertEquals(1, spans.length);
    assertEquals(Typeface.BOLD, spans[0].getStyle());
  }
}
