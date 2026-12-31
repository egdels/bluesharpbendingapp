# The desktop interface

The desktop app is one JavaFX window, built in Java code from plain JavaFX parts. It has no FXML,
no dependency injection framework, no logging library and no JSON library: the only things that
get into the app are JavaFX (`javafx.controls`, `javafx.graphics`) and the shared code of `:base`.
The build checks this (`:desktop:onlyJavaFx`, part of `check` and of `jar`) and fails if anything
else would be packaged.

## The parts

Everything is in `desktop/src/main/java/de/schliweb/bluesharpbendingapp/app`.

| Class | What it is |
|---|---|
| `Launcher` | Where the app starts: sets up the log and hands over to `MainDesktop`. |
| `MainDesktop` | The JavaFX application: builds the window, follows the system between light and dark, stops listening while the window is minimised. |
| `AppGraph` | The parts of the app wired by hand: model, storage, controllers of the shared code, favourites. |
| `AppWindow` | The window: a top line with the four screens and the favourites, the chosen screen below. Implements `MainWindow` of the shared code. |
| `HarpScreen` | The harp: ten channels with their notes; a click shows a note large. |
| `TrainingScreen` | The training: the note to play, progress, scale and precision, start and stop. |
| `SettingsScreen` | Harp, microphone and detection settings, what the microphone hears, reset. |
| `AboutScreen` | Version, links, the check for a newer version and the licence texts. |
| `Favorites` | The favourites. The menu of the top line lists them to change to one with a click; "Manage favorites" opens the one sheet that saves the harp that is set, renames and deletes. |
| `Sheet` | A dialog inside the window: a sheet over the dimmed screen, closed with Escape or a click beside it. There are no dialog windows. |
| `NoteView` | A note: a rounded field with its name and, while it sounds, a line that shows how far it is from its pitch. |
| `Choice`, `Ui`, `Texts` | A choice from a list, the parts the screens are built from, and the texts in the system's language. |

How it looks is in three style sheets beside the classes: `light.css` and `dark.css` hold the
colours, `app.css` draws with them. The texts are in `desktop/src/main/resources/i18n`.

## The log

The shared code logs through `java.util.logging` where SLF4J is missing (see
[logging.md](logging.md)). `Launcher` writes that log to a few files of limited size
(`letsbend.0.log` …) in the log directory of the system. Started with `--logging.profile=PROD`, as
the packages are, the app logs what matters; without it everything, to the console as well.

## Tests

`./gradlew :desktop:test` builds the screens in memory, presses their buttons and checks what
happens, with the real controllers of the shared code, a microphone that hears nothing and
settings in a temporary folder. No window is shown and the mouse is not used, so the tests can run
beside other work. They need a display to start JavaFX: on a Linux machine without one, run them
under `xvfb-run`.

`./gradlew :desktop:test --tests '*AppTrial' -Ptrial=<folder> [-Ptrial.language=de]` walks through
the whole app and leaves a picture of every screen and sheet, light and dark, in the folder.
