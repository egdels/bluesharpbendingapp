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

import de.schliweb.bluesharpbendingapp.model.microphone.desktop.MicrophoneDesktop;
import de.schliweb.bluesharpbendingapp.service.PreferencesSettingsStore;
import de.schliweb.bluesharpbendingapp.utils.LoggingContext;
import de.schliweb.bluesharpbendingapp.utils.LoggingUtils;
import java.io.InputStream;
import java.net.URL;
import java.util.Objects;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;

/**
 * The desktop app: one window, built in code. It follows the system between light and dark, and
 * stops listening while its window is minimised.
 */
public class MainDesktop extends Application {

  private AppGraph graph;

  /**
   * Starts the app.
   *
   * @param args the arguments of the command line
   */
  public static void main(String[] args) {
    LoggingContext.setComponent("MainDesktop");
    LoggingUtils.logAppStartup("Desktop Application");
    launch(args);
  }

  /** The style sheets of a window: the colours, light or dark, and what is drawn with them. */
  static String[] styleSheets(boolean isDark) {
    return new String[] {sheet(isDark ? "dark.css" : "light.css"), sheet("app.css")};
  }

  private static String sheet(String name) {
    URL url = MainDesktop.class.getResource(name);
    return Objects.requireNonNull(url, name).toExternalForm();
  }

  @Override
  public void start(Stage stage) {
    try {
      AppWindow window = new AppWindow();
      graph =
          new AppGraph(
              AppDirectories.forCurrentUser(),
              new PreferencesSettingsStore(),
              window,
              new MicrophoneDesktop());
      window.attach(graph);

      Scene scene = new Scene(window.root, 980, 680);
      var scheme = Platform.getPreferences().colorSchemeProperty();
      scene.getStylesheets().setAll(styleSheets(scheme.get() == ColorScheme.DARK));
      scheme.addListener(
          (property, before, now) ->
              scene.getStylesheets().setAll(styleSheets(now == ColorScheme.DARK)));

      graph.main().start();
      stage
          .iconifiedProperty()
          .addListener(
              (property, wasIconified, isIconified) -> {
                if (isIconified) {
                  graph.main().stop();
                } else {
                  graph.main().start();
                }
              });

      // Not on the Mac: there the Dock shows the icon of the app's package, drawn like every other
      // app's, and an icon set here would take its place while the app runs.
      if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac")) {
        try (InputStream icon = MainDesktop.class.getResourceAsStream("/ic_launcher_round.png")) {
          if (icon != null) {
            stage.getIcons().add(new Image(icon));
          }
        }
      }
      stage.setScene(scene);
      stage.setTitle("Let's Bend");
      stage.setMinWidth(640);
      stage.setMinHeight(480);
      stage.show();
      LoggingUtils.logInitialized("Desktop Application UI");
    } catch (Exception e) {
      LoggingContext.setComponent("MainDesktop");
      LoggingUtils.logError("Error while starting the application", e);
      Platform.exit();
    }
  }

  @Override
  public void stop() {
    LoggingContext.setComponent("MainDesktop");
    LoggingUtils.logAppShutdown("Desktop Application");
    if (graph != null) {
      graph.main().stop();
    }
    System.exit(0);
  }
}
