package de.schliweb.bluesharpbendingapp.app;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Application;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Looper;
import android.provider.Settings;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;

/**
 * Tests what the app does about a missing microphone permission. Whoever had refused it once used
 * to be shown a dialog that could only be closed, on every start, and was never asked again.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MicrophonePermissionFlowTest {

  private static void idle() {
    Shadows.shadowOf(Looper.getMainLooper()).idle();
  }

  private static void setRationale(boolean show) {
    Application app = ApplicationProvider.getApplicationContext();
    Shadows.shadowOf(app.getPackageManager())
        .setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, show);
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
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      scenario.onActivity(
          activity -> {
            ShadowActivity.PermissionsRequest request =
                Shadows.shadowOf(activity).getLastRequestedPermission();
            assertNotNull("the permission is requested", request);
            assertEquals(Manifest.permission.RECORD_AUDIO, request.requestedPermissions[0]);
          });
    }
  }

  @Test
  public void afterARefusalTheExplanationOffersToAskAgain() {
    setRationale(true);
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      idle();
      scenario.onActivity(
          activity ->
              assertNull(
                  "not requested before the explanation",
                  Shadows.shadowOf(activity).getLastRequestedPermission()));

      latestDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
      idle();

      scenario.onActivity(
          activity -> {
            ShadowActivity.PermissionsRequest request =
                Shadows.shadowOf(activity).getLastRequestedPermission();
            assertNotNull("the button requests the permission", request);
            assertEquals(Manifest.permission.RECORD_AUDIO, request.requestedPermissions[0]);
          });
    }
  }

  @Test
  public void aBlockedPermissionLeadsToTheSystemSettings() {
    setRationale(false);
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      idle();
      // The system answers without showing its dialog: refused, and it will not ask again.
      scenario.onActivity(
          activity -> {
            ShadowActivity.PermissionsRequest request =
                Shadows.shadowOf(activity).getLastRequestedPermission();
            activity.onRequestPermissionsResult(
                request.requestCode,
                request.requestedPermissions,
                new int[] {android.content.pm.PackageManager.PERMISSION_DENIED});
          });
      idle();

      latestDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick();
      idle();

      scenario.onActivity(
          activity -> {
            Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull("the settings are opened", started);
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.getAction());
            assertEquals("package:" + activity.getPackageName(), started.getDataString());
          });
    }
  }
}
