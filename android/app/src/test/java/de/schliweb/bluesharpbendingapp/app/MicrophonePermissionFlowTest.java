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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Looper;
import android.provider.Settings;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;

/** How the app asks for the microphone: at the start, with an explanation after a refusal. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MicrophonePermissionFlowTest {

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static void setRationale(boolean show) {
    Shadows.shadowOf(RuntimeEnvironment.getApplication().getPackageManager())
        .setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, show);
  }

  private static MainActivity start() {
    MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
    idle();
    return activity;
  }

  private static AlertDialog latestDialog() {
    Dialog dialog = ShadowDialog.getLatestDialog();
    assertNotNull("a dialog is shown", dialog);
    assertTrue(dialog.isShowing());
    return (AlertDialog) dialog;
  }

  @Test
  public void firstStartAsksForThePermission() {
    setRationale(false);
    MainActivity activity = start();

    ShadowActivity.PermissionsRequest request =
        Shadows.shadowOf(activity).getLastRequestedPermission();
    assertNotNull("the permission is requested", request);
    assertEquals(Manifest.permission.RECORD_AUDIO, request.requestedPermissions[0]);
  }

  @Test
  public void afterARefusalTheExplanationOffersToAskAgain() {
    setRationale(true);
    MainActivity activity = start();
    assertNull(
        "not requested before the explanation",
        Shadows.shadowOf(activity).getLastRequestedPermission());

    latestDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();

    ShadowActivity.PermissionsRequest request =
        Shadows.shadowOf(activity).getLastRequestedPermission();
    assertNotNull("the button requests the permission", request);
    assertEquals(Manifest.permission.RECORD_AUDIO, request.requestedPermissions[0]);
  }

  @Test
  public void theExplanationLeadsToThePrivacyPolicyAndStaysOpen() {
    setRationale(true);
    MainActivity activity = start();
    AlertDialog dialog = latestDialog();

    dialog.getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
    idle();

    AlertDialog policy = latestDialog();
    assertNotSame("the privacy policy is shown, inside the app", dialog, policy);
    assertTrue(policy.isShowing());
    assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
    policy.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();
    assertTrue("the question is still to be answered", dialog.isShowing());
    assertNull(Shadows.shadowOf(activity).getLastRequestedPermission());
  }

  @Test
  public void theExplanationComesBackWhenTheActivityIsCreatedAnew() {
    setRationale(true);
    org.robolectric.android.controller.ActivityController<MainActivity> controller =
        Robolectric.buildActivity(MainActivity.class).setup();
    idle();
    AlertDialog first = latestDialog();

    controller.recreate();
    idle();

    assertFalse("closed with its activity", first.isShowing());
    AlertDialog second = latestDialog();
    assertNotSame(first, second);
    assertNotNull(second.getButton(DialogInterface.BUTTON_NEUTRAL));
  }

  @Test
  public void aBlockedPermissionLeadsToTheSystemSettings() {
    setRationale(false);
    MainActivity activity = start();
    // The system answers without showing its dialog: refused, and it will not ask again.
    ShadowActivity.PermissionsRequest request =
        Shadows.shadowOf(activity).getLastRequestedPermission();
    activity.onRequestPermissionsResult(
        request.requestCode,
        request.requestedPermissions,
        new int[] {PackageManager.PERMISSION_DENIED});
    idle();

    latestDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
    idle();

    Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
    assertNotNull("the settings are opened", started);
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.getAction());
    assertEquals("package:" + activity.getPackageName(), started.getDataString());
  }

  @Test
  public void withThePermissionNothingIsAsked() {
    Shadows.shadowOf(RuntimeEnvironment.getApplication())
        .grantPermissions(Manifest.permission.RECORD_AUDIO);
    MainActivity activity = start();

    assertNull(Shadows.shadowOf(activity).getLastRequestedPermission());
  }
}
