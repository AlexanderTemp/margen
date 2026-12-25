<p align="center"><img src="docs/logo.svg" width="96" alt=""></p>
<h1 align="center">Margen</h1>
<p align="center">
  A quiet EPUB reader for Android that keeps your books, highlights and notes in a folder you own.<br>
  No account, no server of its own, in Spanish and English.
</p>

*Margen* is Spanish for "margin": the blank edge of a page, where readers write their notes.

<p align="center">
  <img src="docs/screenshots/library.webp" width="24%" alt="Library with the current book and the covers">
  <img src="docs/screenshots/marked.webp" width="24%" alt="A highlighted word with its note">
  <img src="docs/screenshots/sepia.webp" width="24%" alt="Reader in the sepia theme">
  <img src="docs/screenshots/library-dark.webp" width="24%" alt="Library in the dark theme">
</p>

> **Experimental beta.** Margen may have bugs and may still change: keep a copy of your notes. The version history is
> in [CHANGELOG.md](CHANGELOG.md).

## Features

### Your folder is the library

Choose a folder, and every `.epub` in it and its subfolders appears in the library, sorted by author, title or last
read. Search ignores accents, and the book you are reading stays at the top.

Highlights, notes and reading positions are saved in that same folder, in `margen/<device>.json`.

### Read, highlight and write notes

<p>
  <img src="docs/screenshots/zen.webp" width="24%" alt="Zen reading: only the text is on the screen">
  <img src="docs/screenshots/note.webp" width="24%" alt="Writing a note about a highlighted word">
  <img src="docs/screenshots/contents.webp" width="24%" alt="Table of contents of a book">
</p>

- **Zen mode.** Start scrolling and everything except the text disappears, including the phone's top bar. Tap the page
  to bring the controls back.
- **Highlights and notes.** Press and hold a word, adjust the selection, then choose one of four colours or write a
  note.
- **Hide the highlights** with the eye button when you want a clean page. Nothing is deleted.

### Find free books

<p>
  <img src="docs/screenshots/browser.webp" width="24%" alt="Built-in browser showing Standard Ebooks">
</p>

**Find books** opens a small browser limited to three libraries:
[Elejandría](https://www.elejandria.com) (Spanish), [Project Gutenberg](https://www.gutenberg.org) and
[Standard Ebooks](https://standardebooks.org) (English). An EPUB downloaded there goes straight into your folder.

Whether a book is in the public domain depends on your country, so check before downloading.

### Sync by Wi-Fi

<p>
  <img src="docs/screenshots/sync.webp" width="24%" alt="Creating or typing the sync code">
</p>

1. On the first device, open **Menu → Sync by Wi-Fi** and create a code.
2. On the other device, open the same screen and type that code. You only do this once.
3. Keep both screens open. Each device ends up with the books and notes of both.

If both devices edited the same note, the most recent edit wins. Deleting a book on one device does not delete it on the
other: the next sync brings it back. A tool that syncs folders, such as Syncthing, should also work, because each device
writes only its own notes file.

### Make it yours

<p>
  <img src="docs/screenshots/appearance.webp" width="24%" alt="Theme, style, colour, text size and language">
  <img src="docs/screenshots/menu.webp" width="24%" alt="Menu of the library">
  <img src="docs/screenshots/about.webp" width="24%" alt="About Margen: version, developer and credits">
</p>

Light, sepia and dark themes, two visual styles, five colours, adjustable text size, and the language of the app.
Before Android 13, the app follows the language of the phone.

## Privacy and security

| Topic | What Margen does |
|---|---|
| Your data | It stays in your folder and in the app. There is no account, analytics or advertising of its own. |
| Sync | It is encrypted with a key derived from your code (AES-256-GCM). The port is open only while the sync screen is visible, and only local addresses can connect. |
| Browser | Pages and downloads stay on the three sites, over HTTPS. Cookies and site data are erased on leaving. Those sites load their own ads and analytics. |
| Downloads | Only a file that opens as an EPUB is saved. |

Someone who recorded a sync and later obtained the code could read that recording, so treat the code like a password.

## Known limits

- Tables, footnote links and the book's own fonts are not shown.
- A highlight cannot cross from one paragraph to the next.
- Notes belong to one edition: another edition of the same title counts as a different book.
- Elejandría shows adverts that imitate download buttons. Use its yellow buttons; Margen does not open other sites.

## Build it

You need Java 21, the Android SDK and a device with Android 8 or later.

```bash
./gradlew :app:installDebug                                              # install on a connected device
./gradlew ktfmtCheck :core:test :app:lintDebug :app:assembleDebug        # every check
./gradlew :core:test -Dbooks=/folder/with/epubs --info                   # also opens real books
```

| Module | Contents |
|---|---|
| `core` | EPUB parsing, library order, note merging, allowed sites and the encrypted sync. Plain Kotlin without Android, ready for a desktop app. |
| `app` | The Android app, in Jetpack Compose. |

- **Add a language:** create `app/src/main/res/values-xx/strings.xml` and add its name to `Languages()` in
  `Appearance.kt`.
- **Add a library:** add it to `Site` in `Sites.kt`. Do not add automatic searches or bulk downloads: Project Gutenberg
  blocks automated tools.

## License

The code of Margen is under the [MIT License](LICENSE). Third-party material keeps its own license, and the book covers
in the screenshots are not included.

## Credits

Made by **AttemptZ** (Alexander Nina) in Bolivia. The fonts, icons and libraries are listed in
[THIRD_PARTY.md](THIRD_PARTY.md). The book covers belong to their publishers.
