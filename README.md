# Japanese Study

Japanese Study is a Windows desktop app for beginners learning Japanese. You collect words into decks, practice them with flashcards and quizzes, and work through 20 short grammar lessons. It also has an offline dictionary, kana charts, basic translation, and links to real Japanese to read, watch, and listen to, and its menus and lessons are in English or Traditional Chinese.

![The Home page, with tiles for each page, decks with their progress, and words that need practice](docs/screenshot.png)

## Try it

There is no ready-made download yet, so you build it once. You need Windows and [JDK 26](https://jdk.java.net/26/); everything else downloads itself.

1. Download or clone this project and open PowerShell in its folder.
2. Run `.\gradlew installDesktopApp`.
3. Open **Japanese Flashcards**, the app's earlier name, from the new desktop shortcut.

New to Japanese? Follow the **Next step** line on the Home page. To try importing words, use the files in `sample imports`.

Your words and progress stay on your computer, in `.japanese-flashcards` in your home folder. Text you translate is sent to [MyMemory](https://mymemory.translated.net/), a free online service. The 🔊 buttons appear only if Windows has a Japanese voice installed.

## Run it from the code

| What | Command |
| --- | --- |
| Run the app | `.\gradlew run` |
| Run the tests | `.\gradlew test` |

## Built with

- Java 26, JavaFX, and Gradle, with JUnit for the tests
- A dictionary made from [JMdict](https://www.edrdg.org/wiki/index.php/JMdict-EDICT_Dictionary_Project) and [KRADFILE](https://www.edrdg.org/krad/kradinf.html), the property of the Electronic Dictionary Research and Development Group and used under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The bundled dictionary file is under the same license.

## How it was made

I built this app by directing [Claude Code](https://claude.com/claude-code): I decided what to build and tried the results, and Claude wrote the code. The [session logs](.claude-sessions/) are the record of how, cleaned of private details, and [PLAN.md](PLAN.md) lists the decisions along the way.
