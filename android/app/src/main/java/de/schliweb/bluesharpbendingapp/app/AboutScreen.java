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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.utils.LicenseTexts;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import de.schliweb.bluesharpbendingapp.utils.Manual;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * About the app: its name and version, the help, the privacy policy and the licences it has to
 * show.
 */
final class AboutScreen {

  /** Where the help files are among the assets. */
  static final String HELP = "help";

  /** What the app does with the microphone and with data: nothing leaves the device. */

  /** The folder of the assets with the licence texts. */
  static final String LICENSES = "licenses";

  final ScrollView root;

  private final Activity activity;
  private final Button licenses;
  private final Button privacy;

  AboutScreen(Activity activity) {
    this.activity = activity;
    LinearLayout column = Ui.column(activity);
    LinearLayout card = Ui.card(activity);
    card.setGravity(Gravity.CENTER_HORIZONTAL);
    int edge = Ui.dp(activity, 24);
    card.setPadding(edge, edge, edge, Ui.dp(activity, 12));

    TextView name = Ui.text(activity, activity.getString(R.string.app_name), false);
    name.setTextSize(24);
    name.setAccessibilityHeading(true);
    name.setGravity(Gravity.CENTER);
    card.addView(name, Ui.wide());
    TextView description = Ui.text(activity, activity.getString(R.string.about_description), true);
    description.setGravity(Gravity.CENTER);
    card.addView(description, Ui.wide(activity, 8));
    TextView version = Ui.text(activity, version(), true);
    version.setGravity(Gravity.CENTER);
    card.addView(version, Ui.wide(activity, 4));

    Button guide = Ui.quiet(activity, activity.getString(R.string.about_user_guide));
    guide.setOnClickListener(v -> show(activity, Manual.HELP));
    card.addView(guide, Ui.wide(activity, 16));
    privacy = Ui.quiet(activity, activity.getString(R.string.about_privacy_policy));
    privacy.setOnClickListener(v -> show(activity, Manual.PRIVACY));
    card.addView(privacy, Ui.wide());
    licenses = Ui.quiet(activity, activity.getString(R.string.about_licenses));
    licenses.setOnClickListener(v -> showLicenses());
    card.addView(licenses, Ui.wide());

    column.addView(card, Ui.wide());
    root = Ui.page(column);
  }

  private String version() {
    try {
      PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
      return activity.getString(
          R.string.about_version, info.versionName, info.getLongVersionCode());
    } catch (PackageManager.NameNotFoundException e) {
      return "";
    }
  }

  /** The button that shows the privacy policy; for tests. */
  Button privacy() {
    return privacy;
  }

  /** The button that shows the licences; for tests. */
  Button licenses() {
    return licenses;
  }

  /** Shows a page of the app's website in the browser. */
  static void open(Activity activity, String address) {
    try {
      activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(address)));
    } catch (ActivityNotFoundException e) {
      LoggingUtils.logWarning("No app shows web pages", e.getMessage());
    }
  }

  /** What a licence text is called in the list; see {@link LicenseTexts#title}. */
  static String title(String fileName) {
    return LicenseTexts.title(fileName);
  }

  /** Reads a text among the assets; null if it is not there. */
  static String asset(Context context, String path) {
    try (InputStream in = context.getAssets().open(path)) {
      ByteArrayOutputStream all = new ByteArrayOutputStream();
      byte[] part = new byte[8192];
      int count;
      while ((count = in.read(part)) > 0) {
        all.write(part, 0, count);
      }
      return new String(all.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      return null;
    }
  }

  /**
   * Reads the help or the privacy policy in a language, or in English if there is none in it; null
   * if the app does not carry it at all.
   *
   * @param name {@link Manual#HELP} or {@link Manual#PRIVACY}
   */
  static Manual manual(Context context, String name, String language) {
    for (String file : Manual.files(name, language)) {
      String text = asset(context, HELP + "/" + file);
      if (text != null) {
        int title =
            Manual.HELP.equals(name) ? R.string.about_user_guide : R.string.about_privacy_policy;
        return Manual.read(text, context.getString(title));
      }
    }
    return null;
  }

  /**
   * The help as one text: headings in the brand colour, list items behind a dot, strong words bold.
   */
  static CharSequence words(Context context, Manual manual) {
    SpannableStringBuilder out = new SpannableStringBuilder();
    int indent = Ui.dp(context, 14);
    for (Manual.Block block : manual.blocks()) {
      if (out.length() > 0) {
        out.append(block.kind() == Manual.Kind.HEADING ? "\n\n" : "\n");
      }
      int start = out.length();
      if (block.kind() == Manual.Kind.ITEM) {
        out.append("\u2022 ");
      }
      for (Manual.Words part : block.words()) {
        int from = out.length();
        out.append(part.text());
        if (part.strong()) {
          out.setSpan(new StyleSpan(Typeface.BOLD), from, out.length(), 0);
        }
      }
      if (block.kind() == Manual.Kind.HEADING) {
        out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), 0);
        out.setSpan(
            new ForegroundColorSpan(context.getColor(R.color.brand)), start, out.length(), 0);
        out.setSpan(new RelativeSizeSpan(1.1f), start, out.length(), 0);
      } else if (block.kind() == Manual.Kind.ITEM) {
        out.setSpan(new LeadingMarginSpan.Standard(0, indent), start, out.length(), 0);
      }
      out.append("\n");
    }
    return out;
  }

  /**
   * Shows the help or the privacy policy, in the language of the device if it is written in it.
   *
   * @param name {@link Manual#HELP} or {@link Manual#PRIVACY}
   * @return the dialog; null if the app does not carry the text
   */
  static AlertDialog show(Activity activity, String name) {
    String language = activity.getResources().getConfiguration().getLocales().get(0).getLanguage();
    Manual manual = manual(activity, name, language);
    if (manual == null) {
      LoggingUtils.logError("A text of the app is missing", name);
      return null;
    }
    TextView words = Ui.text(activity, "", true);
    words.setText(words(activity, manual));
    words.setTextColor(activity.getColor(R.color.text));
    words.setTextIsSelectable(true);
    int edge = Ui.dp(activity, 24);
    words.setPadding(edge, Ui.dp(activity, 8), edge, 0);
    ScrollView scroll = new ScrollView(activity);
    scroll.addView(words);
    return Ui.show(
        activity,
        new AlertDialog.Builder(activity)
            .setTitle(manual.title())
            .setView(scroll)
            .setPositiveButton(android.R.string.ok, null));
  }

  private void showLicenses() {
    String[] files;
    try {
      files = activity.getAssets().list(LICENSES);
    } catch (IOException e) {
      LoggingUtils.logError("The licences cannot be listed", e);
      return;
    }
    if (files == null || files.length == 0) {
      return;
    }
    Arrays.sort(files);
    CharSequence[] titles = new CharSequence[files.length];
    for (int i = 0; i < files.length; i++) {
      titles[i] = title(files[i]);
    }
    Ui.show(
        activity,
        new AlertDialog.Builder(activity)
            .setTitle(R.string.about_licenses)
            .setItems(titles, (dialog, which) -> showLicense(titles[which], files[which]))
            .setPositiveButton(android.R.string.ok, null));
  }

  private void returnToLicenses() {
    if (!activity.isFinishing() && !activity.isDestroyed()) {
      showLicenses();
    }
  }

  /** Makes a licence text fit a narrow dialog; see {@link LicenseTexts#readable}. */
  static String readable(String text) {
    return LicenseTexts.readable(text);
  }

  private void showLicense(CharSequence title, String file) {
    String text = asset(activity, LICENSES + "/" + file);
    if (text == null) {
      LoggingUtils.logError("A licence cannot be read", file);
      return;
    }
    TextView words = Ui.text(activity, readable(text), true);
    words.setTextColor(activity.getColor(R.color.text));
    words.setTextIsSelectable(true);
    int edge = Ui.dp(activity, 24);
    words.setPadding(edge, Ui.dp(activity, 8), edge, 0);
    ScrollView scroll = new ScrollView(activity);
    scroll.addView(words);
    Ui.show(
        activity,
        new AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton(android.R.string.ok, null)
            // Closing a text leads back to the list, from which it was chosen.
            .setOnDismissListener(dialog -> returnToLicenses()));
  }
}
