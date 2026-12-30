package de.schliweb.bluesharpbendingapp.app;

/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the “Software”),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED “AS IS”, WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */

import android.app.Application;
import androidx.annotation.NonNull;
import de.schliweb.bluesharpbendingapp.di.*;
import de.schliweb.bluesharpbendingapp.model.microphone.android.MicrophoneAndroid;
import de.schliweb.bluesharpbendingapp.service.SharedPreferencesSettingsStore;
import de.schliweb.bluesharpbendingapp.view.MainWindow;
import lombok.Getter;

/**
 * Application class for the BlueSharp Bending App. Initializes the dependency injection framework
 * (Dagger) and provides access to the component.
 */
public class BlueSharpBendingApplication extends Application {

  /** The Dagger component instance used for dependency injection throughout the application. */
  @Getter private AndroidAppComponent appComponent;

  /**
   * The window the controllers talk to. The activity attaches itself while it exists, so the graph
   * with the microphone, the controllers and the loaded chord engine survives activity recreation.
   */
  @Getter private final AttachableMainWindow mainWindow = new AttachableMainWindow();

  /**
   * Called when the application is starting. This is where the dependency injection is initialized.
   */
  @Override
  public void onCreate() {
    super.onCreate();
    // Log application startup
    DependencyInjectionInitializer.logAppStartup(
        "BlueSharpBendingApplication", "BlueSharp Bending Application");

    // Initialize dependency injection
    initializeDependencyInjection();
  }

  /** Makes the given window (the activity) the one the controllers talk to. */
  public void attachMainWindow(@NonNull MainWindow window) {
    mainWindow.attach(window);
  }

  /** Detaches the given window if it is still the current one. */
  public void detachMainWindow(@NonNull MainWindow window) {
    mainWindow.detach(window);
  }

  /**
   * Builds the dependency graph, once per process. It used to be rebuilt for every activity
   * instance, which on each rotation created a new microphone, new controllers and thread pools,
   * dropped a running training and left the previous chord engine session open.
   */
  private void initializeDependencyInjection() {
    // Settings live in SharedPreferences; versions up to 3.9 kept them in a file in getFilesDir(),
    // which is migrated once.
    String legacyDirectory = this.getApplicationContext().getFilesDir().getAbsolutePath();

    // Create modules with the provided dependencies
    BaseModule baseModule =
        DependencyInjectionInitializer.createBaseModule(
            new SharedPreferencesSettingsStore(this), legacyDirectory);
    ViewModule viewModule = DependencyInjectionInitializer.createViewModule(mainWindow);
    MicrophoneModule microphoneModule =
        DependencyInjectionInitializer.createMicrophoneModule(new MicrophoneAndroid());

    // Create the Dagger component with all required modules
    appComponent =
        DaggerAndroidAppComponent.builder()
            .baseModule(baseModule)
            .viewModule(viewModule)
            .microphoneModule(microphoneModule)
            .favoritesModule(new FavoritesModule(getApplicationContext()))
            .build();

    // Log that dependency injection has been initialized
    DependencyInjectionInitializer.logDependencyInjectionInitialized("BlueSharpBendingApplication");
  }
}
