# The help and the privacy policy

The help of the app and the privacy policy of the apps are each written once and shown in three
places: inside the desktop app, inside the Android app and on the website. All three take the same
files, so what a user reads is the same everywhere and there is only one text to change.

## The files

The files are in the folder `help` of the repository:

| File | Language |
|---|---|
| `HELP.md`, `PRIVACY.md` | English; also shown for every language that has no file of its own |
| `HELP.<language>.md`, `PRIVACY.<language>.md` for de, es, fr, ja, zh | the other languages of the app |

`HELP` is the help. `PRIVACY` is the privacy policy of the apps; the website has a policy of its
own for itself, which is among the texts of the website (`datenschutz.content`) and shown above
the one of the apps on the same page.

They use a small part of Markdown, and nothing else is understood:

- `# ` starts the title, `## ` a heading.
- A line starting with `- ` is a list item. Further lines of an item are indented by two spaces.
- Other lines are paragraphs; an empty line ends one.
- `**words**` are strong.

There are no pictures, tables or code. An address is written out (`https://…`); the website makes
a link of it, the Android app lets the user select it, and it must be the same in every language.
In Japanese and Chinese, write an item or a paragraph on one line: lines are joined with a space.

The privacy policy says what the apps do with data. When that changes (a permission, a request to
a server, something stored), change the policy in every language and the day named at its end.

Names of things in the app (buttons, settings) are written as the app shows them in that language
and set strong. When a label of the app changes, change it in the help as well.

## How they get into the apps

| Where | How | Shown by |
|---|---|---|
| Desktop | `processResources` in `desktop/build.gradle` copies them to `/help` among the resources | `AboutScreen.showHelp()` and `showPrivacy()`, sheets in the window |
| Android | `prepareHelpAssets` in `android/app/build.gradle` copies them to `help` among the assets | `AboutScreen.show()`, a dialog; the privacy policy also from the question for the microphone |
| Website | `processResources` in `webapp/build.gradle` copies them to `/help` among the resources | `WebappController`: the help at `/doc.html` and `/user-guide`, the privacy policy at `/datenschutz.html` |

`Manual` in the shared code (`base`, package `utils`) reads a file into a title and blocks, tells
which file to take for a language, and turns the blocks into HTML for the website. The apps open
both texts from their About screen and need no network for them.

## Tests

- `ManualTest` (base) reads every file of the folder and fails if one is built unlike the English
  one of its name: the same headings, paragraphs and items in the same order, and the same
  addresses. A section added in English has to be added in every language.
- `AboutScreenTest` (desktop), `HelpAssetsTest` (Android) and `WebappControllerTest` (website)
  check that the files are packaged and shown, in the language asked for or in English.
