/*
 * Copyright (c) 2026 Christian Kierdorf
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
package de.schliweb.bluesharpbendingapp.service;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.annotation.NonNull;
import java.util.HashMap;
import java.util.Map;

/** {@link SettingsStore} on Android {@link SharedPreferences} (file {@value #PREFS_NAME}). */
public class SharedPreferencesSettingsStore implements SettingsStore {

  /** Name of the preferences file. */
  public static final String PREFS_NAME = "settings";

  private final SharedPreferences preferences;

  /**
   * Creates the store.
   *
   * @param context any context; the application context is used
   */
  public SharedPreferencesSettingsStore(@NonNull Context context) {
    this.preferences =
        context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
  }

  /** Values put since the last {@link #flush()}, written together by it. */
  private final Map<String, String> pending = new HashMap<>();

  @Override
  public synchronized String get(String key) {
    String value = pending.get(key);
    return value != null ? value : preferences.getString(key, null);
  }

  @Override
  public synchronized void put(String key, String value) {
    pending.put(key, value);
  }

  /**
   * Writes everything put since the last flush in one edit. Storing the model puts more than a
   * dozen values; each used to be an edit of its own.
   */
  @Override
  public synchronized void flush() {
    if (pending.isEmpty()) {
      return;
    }
    SharedPreferences.Editor editor = preferences.edit();
    for (Map.Entry<String, String> entry : pending.entrySet()) {
      editor.putString(entry.getKey(), entry.getValue());
    }
    // apply() writes asynchronously; reads see the new values immediately.
    editor.apply();
    pending.clear();
  }
}
