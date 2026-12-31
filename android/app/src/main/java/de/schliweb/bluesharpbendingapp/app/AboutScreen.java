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
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import de.schliweb.bluesharpbendingapp.R;
import de.schliweb.bluesharpbendingapp.utils.LicenseTexts;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** About the app: its name and version, the user guide and the licences it has to show. */
final class AboutScreen {

  private static final String USER_GUIDE = "https://letsbend.de/doc.html";

  /** What the app does with the microphone and with data: nothing leaves the device. */
  static final String PRIVACY_POLICY =
      "https://www.letsbend.de/datenschutz.html#privacy_policy_android";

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
    guide.setOnClickListener(v -> open(activity, USER_GUIDE));
    card.addView(guide, Ui.wide(activity, 16));
    privacy = Ui.quiet(activity, activity.getString(R.string.about_privacy_policy));
    privacy.setOnClickListener(v -> open(activity, PRIVACY_POLICY));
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
    String text;
    try (InputStream in = activity.getAssets().open(LICENSES + "/" + file)) {
      ByteArrayOutputStream all = new ByteArrayOutputStream();
      byte[] part = new byte[8192];
      int count;
      while ((count = in.read(part)) > 0) {
        all.write(part, 0, count);
      }
      text = new String(all.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      LoggingUtils.logError("A licence cannot be read", e);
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
