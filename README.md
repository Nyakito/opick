# Opick

**Your phone's file picker, in black and white.** When an app asks you to open, attach, import or save a file, Opick answers: recent files first, your folders one tap away, and only the files that app can use. Open it on its own to browse your phone. No internet.

**Status: planned.** Phase 1 is being built.

## What it does

- **Picks files for other apps.** "Attach", "Import", "Open file" and "Choose" in any app open Opick, and the file you tap goes back to that app. Opick shows only the kinds of file the app asked for, and lets you pick several when the app allows it.
- **Saves files for other apps.** "Export" and "Save as" open Opick to choose a folder and a name.
- **Browses your phone.** Recent files, Downloads, Documents, Pictures, Music, Movies and Recordings, or every folder from the top.

## Roadmap

Each phase ships as its own release, and each item is ticked off as it lands.

### Phase 1: pick and save

- [ ] Answers apps that ask for a file (`GET_CONTENT` and `OPEN_DOCUMENT`), one or many, filtered by type.
- [ ] Answers apps that save a file (`CREATE_DOCUMENT`): choose the folder and the name.
- [ ] Recent files, and quick places: Downloads, Documents, Pictures, Music, Movies, Recordings and the whole phone.
- [ ] Folders with a tappable path, sorted by name, date or size.
- [ ] Search in the folder you're in and everything below it.
- [ ] Photo and video thumbnails; dot-matrix badges for every other kind of file.
- [ ] On its own: browse, open a file in another app, or share it.

### Phase 2: look after files

- [ ] Give apps a whole folder (`OPEN_DOCUMENT_TREE`).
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

## License

[GNU General Public License v3.0](LICENSE).
