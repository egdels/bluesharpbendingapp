package de.schliweb.bluesharpbendingapp.app;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.os.Looper;
import androidx.test.core.app.ActivityScenario;
import de.schliweb.bluesharpbendingapp.controller.MainController;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

/**
 * Tests that recreating the activity (rotation) keeps the dependency graph. It used to be rebuilt
 * for every activity instance: new microphone, new controllers, a running training lost and the
 * previous chord engine session left open.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityRecreationTest {

  @Test
  public void recreationKeepsTheControllersAndMovesTheWindow() {
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      Shadows.shadowOf(Looper.getMainLooper()).idle();
      AtomicReference<MainActivity> first = new AtomicReference<>();
      AtomicReference<MainController> controller = new AtomicReference<>();
      scenario.onActivity(
          activity -> {
            first.set(activity);
            controller.set(activity.mainController);
            assertNotNull(activity.mainController);
            assertTrue("the harp view is the start view", activity.isHarpViewActive());
          });

      scenario.recreate();
      Shadows.shadowOf(Looper.getMainLooper()).idle();

      scenario.onActivity(
          activity -> {
            assertNotSame(first.get(), activity);
            assertSame("same controllers", controller.get(), activity.mainController);
            assertSame("same model", first.get().model, activity.model);
            assertTrue(activity.isHarpViewActive());
          });
    }
  }

  @Test
  public void aDestroyedActivityIsNoLongerTheWindowOfTheControllers() {
    AtomicReference<MainWindow> window = new AtomicReference<>();
    ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class);
    Shadows.shadowOf(Looper.getMainLooper()).idle();
    scenario.onActivity(
        activity ->
            window.set(((BlueSharpBendingApplication) activity.getApplication()).getMainWindow()));
    assertTrue(window.get().isHarpViewActive());

    scenario.close();
    Shadows.shadowOf(Looper.getMainLooper()).idle();

    assertFalse("no view is active without an activity", window.get().isHarpViewActive());
  }
}
