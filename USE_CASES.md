# SavetoAlbum: Use Cases

Based on [TRD.md](TRD.md) version 0.4. IDs in brackets are TRD requirements.

## 1. Understanding

- Problem: images received or found in one app are hard to find later in another.
- Solution: share the image to SavetoAlbum and choose an album for it.
- Opening the app shows the albums made with it. Albums from other apps are not shown.
- User: one person, on a realme 8. Not on the Play Store.

## 2. Primary use case

**UC1: Save a shared image to an album and use it later** (F1, F3, F5, F6, F8)

- Before: the app is installed and an image is open in any app that can share.
- Steps:
  - Tap Share and pick SavetoAlbum.
  - The panel shows a preview, existing albums with cover photos, and New album below them.
  - Tap an album.
  - The image is saved unchanged to `Pictures/<album>/`.
  - A confirmation appears and the user returns to the first app.
  - Later, any app that asks for an image can pick it from the gallery.
- Result: the image is in the chosen album.
- First test: a photo shared from Messenger.
- Confirmed on the phone: shared from Messenger, saved, and found in GCash.

## 3. Other use cases

- **UC2: Create an album while saving** (F4)
  - Tap New album, type a name and confirm.
  - Invalid names are rejected with a reason.
  - The album is created with its first image.
- **UC3: QR code suggestion** (F10)
  - The app detects a QR code and suggests the album last used for one.
  - If there is none, it offers to create "QR codes".
  - The user can ignore it and pick another album.
- **UC4: Save several images** (F2)
  - Share multiple images and save them all to one album.
  - If some fail, the app says how many were saved.
- **UC5: Duplicate image** (F9)
  - If the image is already in that album, warn and offer Save anyway or Cancel.
  - If only some of several images are duplicates, offer to save only the new ones.
  - Only exact copies count. A resized or recompressed copy is treated as new.
- **UC6: Share is unavailable** (F1)
  - Save the image in the first app, then share it from the gallery.
  - This leaves two copies.
- **UC7: Cancel** (F7)
  - Close the panel. Nothing is saved.
- **UC8: Save fails** (F8)
  - Causes: unreadable image, over 50 MB, or storage full.
  - Show a readable error and leave no partial file.
- **UC9: Reinstall** (F6, F9)
  - Saved photos stay in the gallery.
  - Old albums are not listed, and duplicates of old photos are not detected.
  - Typing an old album name should reuse its folder (to be tested).

- **UC10: View albums** (F11)
  - Open the app to see its albums. Tap one to see its photos, and tap a photo to open it (UC13).
- **UC11: Move or delete several** (F13, F15)
  - Hold an album or a photo, then tap others to select them.
  - Tap Move and pick an existing album or type a new one. Moving albums merges their photos into it.
  - Tap Delete. If an identical original is still in the gallery, choose Delete both or Delete only from the album.
  - The album copy is deleted for good. The original goes to the phone's trash, after Android asks. Refusing deletes nothing.
  - An album disappears from the app when its last photo is moved out.
- **UC13: Use a photo in a bank app** (F14)
  - Tap a photo, then GCash, Maya, MariBank, GoTyme or BPI. Only installed apps are shown.
  - The bank app opens, and a message names the album to upload from. These apps do not accept shared images, so the photo cannot be sent directly.
  - Share and Gallery are also offered.
- **UC14: Pin albums** (F16)
  - Hold an album and tap Pin. Pinned albums come first in the app and in the save panel.
  - Do the same and tap Unpin to undo it.
- **UC15: Send photos to a chat app** (F17)
  - Select photos, tap Send, then pick an installed app such as Messenger, Teams, Telegram or Discord. More opens Android's full list.
- **UC16: Make a ZIP** (F18)
  - Select photos and tap ZIP. A progress card is shown, then Done with apps to send it to.
  - The ZIP is kept in Downloads. Closing the progress card cancels it.
- **UC17: Ask after screenshots** (F19)
  - Turn on the switch on the home screen and allow photos and notifications.
  - After a screenshot, the album panel opens by itself. This needs "Display over other apps", which the app asks for once.
  - The panel can open while the phone still shows its small preview. Pick an album right away, and it is saved once the phone releases the picture.
  - Without it, or while the phone is locked, a notification offers up to three albums. Tapping it opens the panel.
  - A copy is saved. The original stays in Screenshots.
- **UC18: Include other albums** (F20)
  - Turn on the switch to also offer albums made by the camera and other apps, when saving or moving.
- **UC19: Change the album size** (F21)
  - On the home screen, move two fingers together for bigger albums, or apart for smaller ones: 2, 4, 8 or 12 per row.
  - Names are hidden at 8 and 12 per row, because there is no room for them.
- **UC20: Select by swiping** (F22)
  - Tap Select, then swipe sideways across photos. Or hold a photo and keep dragging in any direction.
  - Swiping or tapping a selected photo deselects it. Swiping up or down still scrolls.
- **UC21: Rename an album** (F23)
  - Tap the pencil inside an album, or hold an album on the home screen and tap Rename.
  - Changing only capital letters is not possible. To combine two albums, use Move.
- **UC22: Clear saved screenshots** (F24)
  - The home screen shows how many screenshots already have an exact copy in an album, and their size.
  - Tap it, then Continue, then allow it in Android's question. The originals go to the phone's trash.
  - Tap the row again within a day to restore them.
- **UC12: System, Light or Night mode** (F12)
  - Tap the mode icon in the top bar and pick System, Light or Night. The save panel follows the same choice.

Status in version 1.3:

- Built: UC1 to UC8 and UC10 to UC22.
- UC17 works on the phone. UC18 still needs a try by hand.
- UC9 (reinstall) needs no feature. Reusing an old album name is not tested.

Everyday examples:

- Payment QR codes
- Receipts and proof of payment
- Tickets and booking screenshots
- IDs and documents (visible to any app with photo access)
- Recipes
- School or work photos

## 4. Feature expansions (after v1)

- Small:
  - One-tap albums in the share sheet.
  - Undo after saving.
  - Custom file name when saving.
- Medium:
  - PDFs, saved to Documents instead of the gallery.
  - Videos.
  - Home screen shortcut to an album.
  - Show up as a source in Android's file picker. Only helps in apps that use that picker.
- Larger:
  - OCR: read text in receipts and suggest an album. Separate from QR detection, and needs a much larger library.
  - Private album hidden from the gallery. Other apps' gallery pickers would not see it either.
- Suggested first: one-tap albums.

## 5. Extension requirements

- VS Code extensions:
  - Needed to build: none. Gradle runs in the terminal.
  - [x] Kotlin by JetBrains (`jetbrains.kotlin-server`), for completion and errors. Installed, 0.0.272. Android Gradle support is experimental.
  - [x] `fwcd.kotlin` disabled. Two Kotlin language servers can clash.
  - [x] `redhat.java` and `usernamehw.errorlens`. Already installed and useful, not required.
  - [ ] Optional: Gradle for Java (`vscjava.vscode-gradle`), to run builds from a side panel.
- PC tools:
  - [x] JDK 25.0.2. Includes `keytool` for the signing key.
  - [x] Android command-line tools 24.0, in `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest\`.
  - [x] SDK packages: `platform-tools` (has `adb`), `platforms/android-36`, `build-tools/36.0.0`.
  - [x] `ANDROID_HOME` set to `%LOCALAPPDATA%\Android\Sdk`.
  - [x] Gradle 9.6.0 and Android Gradle plugin 9.4.0. Downloaded by the project; no separate install.
  - [x] Signing key. See [TRD.md](TRD.md) section 9.
  - Disk space: roughly 2 to 4 GB (estimate). The PC has about 422 GB free.
- Phone:
  - [x] Android 10 or newer. The phone has Android 13.
  - [x] Developer options and USB debugging on.
  - [x] USB data cable. No extra Windows driver was needed.
- Not needed: Android Studio, a Play Store account, GitHub.
- When the project is finished, follow [CLEANUP.md](CLEANUP.md).
