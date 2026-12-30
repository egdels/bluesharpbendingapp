# The Android interface

The Android app is built from the platform's own views and has no library in it: no AndroidX, no
Material Components, no Navigation, no Dagger, no Kotlin, no SLF4J. The only thing packaged with
it besides its own code is the shared code of `:base` and the native NCNN library
(see [ncnn.md](ncnn.md)). The build fails if a library finds its way into the app
(`check<Variant>HasNoLibraries` in `android/app/build.gradle`).

## How it is put together

All of it is in `android/app/src/main/java/de/schliweb/bluesharpbendingapp/app`:

| Class | What it is |
|---|---|
| `BlueSharpBendingApplication`, `AppGraph` | The application's parts (model, controllers, favourites, microphone), put together by hand once per process, so that they outlive an activity that is created anew. |
| `MainActivity` | The one activity. It draws its own top line (title, back, menu) and shows one of four screens. It is the `MainWindow` of the shared controllers. |
| `HarpScreen` | The harp with its notes, the note shown large, and the line with key, tuning and playing technique. |
| `Favorites` | The favourites. The menu of the top line lists them, marked with a star, to change to one with a touch; "Manage favorites" opens the one dialog that saves the harp that is set, renames and deletes. |
| `TrainingScreen`, `SettingsScreen`, `AboutScreen` | The other three screens. |
| `NoteView` | One note, drawn by the app itself: a rounded field, the name, and the line that shows the distance from the pitch. |
| `Choice` | A drop-down list that reports only what the user selects, not what the app shows. |
| `Ui` | Small helpers: sizes, texts, the three kinds of buttons, cards, rows. |

The screens are built in Java code; there are no layout files, no fragments and no navigation
graph. A screen is built when it is shown and dropped when another one takes its place; the
controllers then fill it with what is stored, as they did before.

## The look

The theme is the platform's `Theme.Material.Light.NoActionBar` (`Theme.Material.NoActionBar` in the
dark) with the app's own colours (`res/values/colors.xml`, `res/values-night/colors.xml`): a brand
colour, the ground, text, a quieter text, an outline and a soft ground for cards. The colours of
the notes are the same in light and dark. There are three kinds of things to press: a sign in a
circle, one filled button for what a screen is there for, and quiet buttons for the rest.

## Tests

- `./gradlew :android:testDebugUnitTest` runs the screens on the JVM with Robolectric.
- The tests that need a device use the app's own runner (`OnDevice`), so that JUnit is all they
  need. To run them without losing the app's data, install both packages over the existing ones
  instead of using `connectedAndroidTest`, which uninstalls the app:

  ```
  ./gradlew :android:assembleDebug :android:assembleDebugAndroidTest
  adb install -r android/app/build/outputs/apk/debug/android-debug.apk
  adb install -r android/app/build/outputs/apk/androidTest/debug/android-debug-androidTest.apk
  adb shell am instrument -w de.schliweb.bluesharpbendingapp.test/de.schliweb.bluesharpbendingapp.OnDevice
  adb uninstall de.schliweb.bluesharpbendingapp.test
  ```

  `-e class BasicPitchOnDeviceTest` or `-e class AppOnDeviceTest` runs one of the two classes.
  `AppOnDeviceTest` needs an unlocked screen.
