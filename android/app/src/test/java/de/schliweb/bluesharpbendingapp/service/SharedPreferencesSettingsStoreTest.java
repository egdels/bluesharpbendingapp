package de.schliweb.bluesharpbendingapp.service;

/*
 * MIT License
 *
 * Copyright (c) 2025 Christian Kierdorf
 */

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Tests that the Android settings store writes what was put in one edit, on flush. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SharedPreferencesSettingsStoreTest {

  private SharedPreferences preferences;
  private SharedPreferencesSettingsStore store;

  @Before
  public void setUp() {
    Context context = ApplicationProvider.getApplicationContext();
    preferences =
        context.getSharedPreferences(
            SharedPreferencesSettingsStore.PREFS_NAME, Context.MODE_PRIVATE);
    preferences.edit().clear().commit();
    store = new SharedPreferencesSettingsStore(context);
  }

  @Test
  public void valuesAreReadableAtOnceButWrittenOnFlush() {
    store.put("key", "C");
    store.put("tune", "RICHTER");

    assertEquals("C", store.get("key"));
    assertNull("nothing is written before flush", preferences.getString("key", null));

    store.flush();

    assertEquals("C", preferences.getString("key", null));
    assertEquals("RICHTER", preferences.getString("tune", null));
    assertEquals("C", store.get("key"));
  }

  @Test
  public void laterValueReplacesEarlierOne() {
    store.put("key", "C");
    store.flush();
    store.put("key", "G");

    assertEquals("G", store.get("key"));
    store.flush();
    assertEquals("G", preferences.getString("key", null));
  }

  @Test
  public void aSecondStoreReadsWhatWasFlushed() {
    store.put("key", "A");
    store.flush();

    SharedPreferencesSettingsStore other =
        new SharedPreferencesSettingsStore(ApplicationProvider.getApplicationContext());
    assertEquals("A", other.get("key"));
  }
}
