# Opick

**Your phone's file picker, in black and white.** When an app asks you to open, attach, import or save a file, Opick answers: recent files first, your folders one tap away, and only the files that app can use. Open it on its own to browse your phone. No internet.

<p align="center">
  <a href="https://github.com/Nyakito/opick/releases/latest/download/Opick.apk"><b>Download Opick (APK)</b></a> · <a href="https://github.com/Nyakito/opick/releases/latest">What's new</a>
</p>

<p align="center">
  <img src="docs/screenshots/recent.png" width="30%" alt="Recent files from across the phone" />
  <img src="docs/screenshots/pick.png" width="30%" alt="Picking a contacts file for OhanContacts: other files are dimmed" />
  <img src="docs/screenshots/photos.png" width="30%" alt="Picking several photos from a grid" />
</p>
<p align="center">
  <img src="docs/screenshots/save.png" width="30%" alt="Saving a file: choose the folder and the name" />
  <img src="docs/screenshots/search.png" width="30%" alt="Search across the phone" />
  <img src="docs/screenshots/info.png" width="30%" alt="Long-press a file to see what it is and open or share it" />
</p>

**Status: Phase 1 is out.** [Download the latest release](https://github.com/Nyakito/opick/releases/latest).

Many phones ship a file picker that only shows photos, or none at all, so "Import" and "Export" buttons in apps fail. Opick fills that gap. It works with every app that uses Android's standard file requests, including the rest of the Ohan family.

## What it does

- **Picks files for other apps.** "Attach", "Import", "Open file" and "Choose" in any app open Opick, and the file you tap goes back to that app. Opick shows only the kinds of file the app asked for, and lets you pick several when the app allows it.
- **Saves files for other apps.** "Export" and "Save as" open Opick to choose a folder and a name.
- **Gives apps a whole folder.** When an app asks for a folder to keep its files in (OhanPass's sync, for one), Opick lets you choose it. The app reaches that folder and what's in it, never anything above it, and keeps it after a restart.
- **Browses your phone.** Recent files, Downloads, Documents, Pictures, Music, Movies and Recordings, or every folder from the top.

## How to use it

- **In another app**, tap Attach, Import, Open or Choose. Opick opens and says who's asking and for what ("Pick a file for OhanContacts · Contacts"). Files that app can't use are dimmed. Tap a file to send it back. If the app takes several, tap each one, then **Use**.
- **To save**, tap Export or Save as in an app. Opick opens in the folder you last saved into for that app, with the name the app suggested. Edit the name, move to another folder if you like, and tap **Save here**. If a file of that name is already there, you choose **Keep both** or **Replace**.
- **When an app asks for a folder**, go into the one you want and tap **Use this folder**. Files show but can't be picked, and the whole phone can't be given.
- **Places** along the top jump to Recent, Downloads, Documents, Pictures, Camera, Music, Movies, Recordings or the whole phone. The path under them goes back up in one tap.
- **The search button** finds files by name in the folder you're in and everything below it. Every word you type must be in the name, so "trip pdf" finds "Trip to Mombasa.pdf". Accents and case don't matter.
- **The slider button** sorts by name ("Photo 2" before "Photo 10"), newest or largest. It also switches between list and grid and shows hidden files. Picking photos opens in a grid.
- **Long-press** a file to see its size, date and folder, and to open or share it.
- **Opened on its own**, Opick is a file browser: tap a file to open it in the app that handles it.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: pick and save

- [x] Answers apps that ask for a file (`GET_CONTENT` and `OPEN_DOCUMENT`), one or many, filtered by type.
- [x] Answers apps that save a file (`CREATE_DOCUMENT`): choose the folder and the name.
- [x] Recent files, and quick places: Downloads, Documents, Pictures, Music, Movies, Recordings and the whole phone.
- [x] Folders with a tappable path, sorted by name, date or size.
- [x] Search in the folder you're in and everything below it.
- [x] Photo and video thumbnails; dot-matrix badges for every other kind of file.
- [x] On its own: browse, open a file in another app, or share it.

### Phase 2: look after files

- [x] Give apps a whole folder (`OPEN_DOCUMENT_TREE`).
- [x] An app that opens a file (`OPEN_DOCUMENT`) may change or delete it too, as with Android's own picker, so it can tidy up an import after reading it.
- [ ] New folder, rename, copy, move and delete.
- [ ] Select many at once, with a drag.
- [ ] Pin the folders you use most.
- [ ] Storage at a glance: what takes the space, as a dot chart.

### Phase 3: further

- [ ] Trash: deleted files wait 30 days, and can come back.
- [ ] Look inside `.zip` files and extract them.
- [ ] SD cards and USB drives.
- [ ] Find large and duplicate files.
- [ ] Quick Settings tile and a shortcut to Downloads.

## Privacy

Opick has no internet permission. To show every file, not only photos and music, it needs Android's **All files access**, which you grant in Settings the first time. An app that asks Opick for a file gets that file and nothing else.

## Install

You need an Android phone running **Android 10 or newer**.

1. On your phone, tap **[Download Opick.apk](https://github.com/Nyakito/opick/releases/latest/download/Opick.apk)**. It's always the newest version.
2. Open it, allow installs from your browser or file manager when Android asks, and tap **Install**.
3. Open Opick and tap **Allow access to files**, then turn on **Allow access to manage all files**.
4. The first time an app asks for a file, Android may ask which app to use. Choose **Opick**, then **Always**.

## Build

You need JDK 17 or newer and the Android SDK with platform 37.1.

```bash
./gradlew :core:test            # file types, matching, sorting, search, paths, names and request tests
./gradlew :app:installDebug     # to a phone connected by USB
./gradlew :app:assembleRelease  # app/build/outputs/apk/release/app-release.apk
```

`MainActivity.kt` reads what the asking app wants (`GET_CONTENT`, `OPEN_DOCUMENT` or `CREATE_DOCUMENT`, with their types, whether several files are allowed and the suggested name). It answers with links from `FilesProvider.kt`, a `DocumentsProvider` whose document ids are file paths inside shared storage. Each link is granted to that app alone, for reading, or for writing when it's saving, and can be kept across restarts. When an app finishes writing a file, Opick tells the phone's media index, so the file shows in Recent at once. Recent and search come from that index. Folders are read directly. Thumbnails are made on the phone and kept in memory. Types, matching, sorting, search, paths and names live in `core/` as plain Kotlin with tests. Debug builds have a made-up demo phone for screenshots (`--ez demo true`).

## License

[GNU General Public License v3.0](LICENSE).
