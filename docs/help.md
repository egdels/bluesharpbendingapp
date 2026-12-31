# The help

The help of the app is written once and shown in three places: inside the desktop app, inside the
Android app and on the website. All three take the same files, so what a user reads is the same
everywhere and there is only one text to change.

## The files

The files are in the folder `help` of the repository:

| File | Language |
|---|---|
| `HELP.md` | English; also shown for every language that has no file of its own |
| `HELP.de.md`, `HELP.es.md`, `HELP.fr.md`, `HELP.ja.md`, `HELP.zh.md` | the other languages of the app |

A file for a further language is found by its name alone: `HELP.<language>.md`, with the language
as two letters.

They use a small part of Markdown, and nothing else is understood:

- `# ` starts the title, `## ` a heading.
- A line starting with `- ` is a list item. Further lines of an item are indented by two spaces.
- Other lines are paragraphs; an empty line ends one.
- `**words**` are strong.

There are no links, pictures, tables or code. In Japanese and Chinese, write an item or a paragraph
on one line: lines are joined with a space.

Names of things in the app (buttons, settings) are written as the app shows them in that language
and set strong. When a label of the app changes, change it in the help as well.

## How they get into the apps

| Where | How | Shown by |
|---|---|---|
| Desktop | `processResources` in `desktop/build.gradle` copies them to `/help` among the resources | `AboutScreen.showHelp()`, a sheet in the window |
| Android | `prepareHelpAssets` in `android/app/build.gradle` copies them to `help` among the assets | `AboutScreen.showHelp()`, a dialog |
| Website | `processResources` in `webapp/build.gradle` copies them to `/help` among the resources | `WebappController`, at `/doc.html` and `/user-guide` |

`Manual` in the shared code (`base`, package `utils`) reads a file into a title and blocks, tells
which file to take for a language, and turns the blocks into HTML for the website. The apps open
the help from their About screen and need no network for it.

## Tests

- `ManualTest` (base) reads every file of the folder and fails if one is built unlike `HELP.md`:
  the same headings, paragraphs and items in the same order. A section added in English has to be
  added in every language.
- `AboutScreenTest` (desktop), `HelpAssetsTest` (Android) and `WebappControllerTest` (website)
  check that the files are packaged and shown, in the language asked for or in English.
