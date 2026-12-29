# SavetoAlbum: Technical Requirements Document

**Version:** 0.4 · **Date:** 29 December 2026 · **Platform:** Android
**Use:** Personal, installed directly from a PC
**Status:** The share panel and saving are built and installed. Confirmed on the phone: share from Messenger, save, then find the photo in GCash. Version 1.3, the signed release build, has every feature in section 4.
**Target phone:** realme 8 (RMX3085), Android 13, realme UI 4.0 · **Development PC:** Windows 11
**App ID:** `app.savetoalbum` (must not change after the first install)

Related files: [USE_CASES.md](USE_CASES.md), [CLEANUP.md](CLEANUP.md)

## 1. Problem and goal

Images received or found in one app are hard to find later in another. The user should be able to share an image from any app to SavetoAlbum, pick or create an album, and find it there when any other app asks for an image.

The first test case is a photo shared from Messenger: SavetoAlbum must appear as an option and save it to the chosen album.

## 2. User flow

1. Open an image in any app and tap **Share**.
2. Pick **SavetoAlbum** in the Android share sheet.
3. A bottom panel shows a preview, recent albums and **New album**. If the image contains a QR code, the QR album is suggested.
4. Tap an album, or type a name and confirm.
5. The image is saved, a short confirmation appears, and the user returns to the first app.
6. Later, in any app that asks for an image, the user picks it from the gallery.

**Fallback** if an app does not offer the share sheet: save the image in that app, then share it from the gallery. This leaves two copies.

## 3. Scope

**In (v1):** receive one or several images, create an album, save to an existing album, list recent albums first, warn on duplicates, suggest an album for QR codes, view the app's albums, move and delete photos, open a photo in a bank app, light and night mode.

**Out (v1):** showing albums made by other apps, OCR, cloud sync, accounts, iOS, PDFs, video, editing photos, moving or deleting other apps' photos.

## 4. Functional requirements

| ID | Requirement | Priority |
|---|---|---|
| F1 | Appear in the share sheet for `image/*` | Must |
| F2 | Handle single and multiple images. If some fail, report how many were saved | Must / Should |
| F3 | Preview the incoming image before saving | Must |
| F4 | Create an album with a validated name | Must |
| F5 | Save into `Pictures/<album>/` | Must |
| F6 | List albums the app has saved to, most recent first | Must |
| F7 | Cancel without saving anything | Must |
| F8 | Show success or a readable error | Must |
| F9 | Warn if the same image is already in that album, with Save anyway or Cancel | Should |
| F10 | Detect a QR code in the image and suggest the QR album | Should |
| F11 | Opening the app lists the albums made with it; tapping one shows its photos | Must |
| F12 | Choose System, Light or Night mode in the top bar. System is the default and follows the phone | Must |
| F13 | Move selected photos to another existing or new album | Must |
| F14 | Tap a photo to see it with installed bank apps (GCash, Maya, MariBank, GoTyme, BPI), Share and Gallery | Must |
| F16 | Pin albums so they come first in the app and in the save panel | Should |
| F17 | Send selected photos to installed chat apps (Messenger, Teams, Telegram, Discord and others) | Must |
| F18 | Pack selected photos into a ZIP in Downloads, with progress, then offer to send it | Must |
| F19 | Switch: open the album panel after each screenshot. Falls back to a notification. Off by default | Must |
| F20 | Switch: also offer albums made by other apps when saving or moving. Off by default | Must |
| F21 | Pinch on the home screen to show 2, 4, 8 or 12 albums per row. Fingers together makes them bigger. The size is remembered | Should |
| F22 | Swipe across photos to select them. A selected photo that is swiped or tapped is deselected | Must |
| F23 | Rename an album. Its pin and QR suggestion follow | Must |
| F24 | Move screenshots that already have an exact copy in an album to the phone's trash, and restore them. Android 11 or newer | Should |
| F15 | Hold an album or photo to select several, then move or delete them. Deleting asks first and is permanent. It also offers to move identical originals to the trash (version 1.3) | Must |

**F10 details**

- It only suggests. The user still taps to save.
- It runs offline and does not delay the panel.
- It suggests the album last used for a QR code. If no QR album exists, it offers to create "QR codes".
- When several images are shared, only the first is checked.
- If detection fails or finds nothing, saving works as normal.
- This is QR decoding, not OCR. OCR reads printed text and is not part of v1.

**Known limit for F6 and F9:** Android ties saved files to the installed app. After a reinstall, old albums are not listed and duplicates of old photos are not detected.

## 5. Non-functional requirements

The app must work reliably and feel seamless: share, open the app, tap an album, and return to the first app.

Proposed targets, to be measured on the realme 8.

- Release APK under 1 MB, including the QR decoder.
- No background service. With F19 on, Android starts the app for a moment when an image is added, then it closes.
- Panel appears within 1 second.
- A 10 MB image saves within 2 seconds.
- Images up to 50 MB each are accepted; larger ones show an error.
- Works offline, with no `INTERNET` permission.
- Saves the received bytes, with no recompression.
- No permission needed for saving, albums, sending or ZIP. F19 and F20 need photo access, F19 also notifications and, to open the panel by itself, "Display over other apps". They are asked for only when switched on.

## 6. Stack

| Part | Choice |
|---|---|
| Language | Kotlin |
| UI | Classic Android Views, no AndroidX, no Compose |
| QR decoding | ZXing core, the only third-party library allowed |
| Shrinking | R8 on for release builds |
| Build | Gradle command line from VS Code |

- Measured on 29 December 2026, version 1.0: signed release APK about 0.2 MB.
- ZXing 3.5.3 is used. It added about 60 KB to the release APK, so the 1 MB limit holds.
- Considered and not chosen: Java, Compose, Rust core, Tauri. They add weight or setup without a benefit for one panel.

## 7. Development setup (no Android Studio)

| Tool | Version or location | State on this PC |
|---|---|---|
| VS Code | Any current version | Installed |
| Kotlin by JetBrains | `jetbrains.kotlin-server` 0.0.272 | Installed; Android Gradle support is experimental |
| JDK | 25.0.2 (Gradle 9.1+ runs on it; the Android plugin needs 17+) | Installed |
| Android command-line tools | 24.0, in `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest\` | Installed |
| SDK packages | `platform-tools` 37.0.3, `platforms/android-36`, `build-tools/36.0.0` | Installed |
| `ANDROID_HOME` | `%LOCALAPPDATA%\Android\Sdk` | Set |
| Android Gradle plugin | 9.4.0, with built-in Kotlin support | Working |
| Gradle | 9.6.0, through the project's wrapper | Working |

The Android tools were installed on 29 December 2026 and need no further action. To reinstall an SDK package later:

```powershell
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
& "$sdk\cmdline-tools\latest\bin\android.exe" --no-metrics "--sdk=$sdk" sdk install platform-tools platforms/android-36 build-tools/36.0.0
```

This is Google's Android CLI, which replaces the deprecated `sdkmanager`. Package names use `/` instead of `;`.

Build and install:

```powershell
.\gradlew.bat assembleRelease  # build and sign
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\release\app-release.apk
```

- Expected disk use: roughly 2 to 4 GB (estimate). The PC has about 422 GB free.
- If the Kotlin extension gives trouble, the terminal build still works; only editor help is affected.
- Record every new tool in [CLEANUP.md](CLEANUP.md).

## 8. Architecture

```
Any app ──share──> Android share sheet
                        │ ACTION_SEND / ACTION_SEND_MULTIPLE
                        ▼
                  ShareActivity (bottom panel) ──> QrDetector
                        │
                  AlbumStore
                        │
                  MediaStore (Pictures/<album>/)
```

| Component | Responsibility |
|---|---|
| `ShareActivity` | Read the intent, show the panel, finish after saving |
| `MainActivity` | List the app's albums, switch light and night mode |
| `AlbumActivity` | Show one album's photos, select and move them |
| `PhotoActivity` | Show one photo with bank apps, Share and Gallery |
| `PhotoActions` | The move and delete cards, shared by albums and photos |
| `SendCard`, `ZipMaker` | Send photos to chat apps, and make the ZIP |
| `Flow` | Short visual steps and coloured points used instead of long text |
| `Screenshots` | Find screenshots, including locked ones, and wait until they can be read |
| `HomeGrid` | Album sizes on the home screen and the pinch that changes them |
| `PillSwitch` | The on/off switch with a wide knob |
| `SwipeSelect` | Selecting photos by swiping, with scrolling at the edges |
| `RenameCard` | The card for renaming an album |
| `Originals`, `Cleanup` | Find screenshots with an identical copy, and trash or restore them |
| `HomeToggles` | The two switches and their permissions |
| `ScreenshotJob`, `ScreenshotNotice` | Notice new screenshots, then open the panel or show the notification |
| `AlbumPicker` | The album choice card, shared by saving and moving |
| `AlbumStore` | Validate names, save, move, list albums and photos, find duplicates |
| `QrDetector` | Report whether a scaled-down copy of the image contains a QR code |

There is no database. The album list comes from querying the app's own MediaStore entries. Duplicates are found by comparing file size, then SHA-256.

## 9. Implementation notes

**Manifest**

```xml
<activity android:name=".ShareActivity" android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.SEND" />
        <action android:name="android.intent.action.SEND_MULTIPLE" />
        <category android:name="android.intent.category.DEFAULT" />
        <data android:mimeType="image/*" />
    </intent-filter>
</activity>
```

**Saving**

1. Read the URI from `EXTRA_STREAM` using `ContentResolver`.
2. Insert into `MediaStore.Images` with `DISPLAY_NAME`, `MIME_TYPE`, `RELATIVE_PATH = Pictures/<album>` and `IS_PENDING = 1`.
3. Copy the bytes off the main thread while the activity is alive.
4. Set `IS_PENDING = 0`. If copying fails, delete the pending entry.

**QR suggestion:** show the panel first, then decode off the main thread and update the suggestion when ready. Do not open links or act on the QR contents.

**Versions:** `minSdk 29` (Android 10; the realme 8 launched with Android 11), `compileSdk` and `targetSdk` 36. An app [needs no storage permission for media it owns](https://developer.android.com/training/data-storage/shared/media).

**Input safety:** the activity is exported, so any app can send to it. Accept only decodable images, enforce the 50 MB cap, and strip `/`, `\`, `..` and control characters from album names.

**Signing key:** `%USERPROFILE%\savetoalbum.jks`, outside the project. It is a copy of the test key, so version 1.0 installed as an update and kept the albums, pins and settings. Its password is Android's public default, so keep the file itself private.

- Use the same key for every build. Without it, the installed app must be uninstalled before updating.
- Back up the file. Never commit or share it.

**Installing:** Android developer verification is expanding beyond its first four countries from 2027. Installing with `adb` [remains available without it](https://developer.android.com/blog/posts/android-developer-verification-rolling-out-to-all-developers-on-play-console-and-android-developer-console).

## 10. Limitations and risks

| Risk | Impact | Response |
|---|---|---|
| Messenger's Share button shows other apps (checked); ours is untested | First test case fails if ours is missing | Test with the first share-target build; use the fallback |
| Empty albums don't appear | New album shows after first save | Create it on first save |
| Reinstall loses ownership of earlier files | Old albums and duplicates not recognised | Typing the same name should save into the same folder; test it |
| QR code is small, blurred or stylised | No suggestion | Album choice still works manually |
| None of the five bank apps accepts shared images (checked 29 December 2026) | The photo cannot be sent to their QR screen | Open the app and name the album to upload from. If an app starts accepting images, the photo is sent to it |
| Android delays wake-ups for apps not used lately (tested: seconds when recently used, otherwise late) | The screenshot question comes late | Offer Android's battery exemption when F19 is switched on. Tested: woken in about 1 second |
| realme releases a screenshot about when its small preview closes, 2 to 5 seconds after it is taken | The panel cannot open at once | After waking, check every 0.15 seconds for up to 2 seconds (8 on Android 10). Open the panel while the picture is still locked, let the user pick an album, and save once it is released |
| Swiping the app away stops a running check, and Android then waits 30 seconds | The question comes late | Set up the next check before starting the current one |
| The phone may block a panel that opens by itself, or be locked | No question appears | If the panel is not on screen within 2 seconds, show the notification |
| Photo permission lets the app see every photo | It could list or delete other photos | Lists, moves and deletes are limited to images this app saved |
| Android does not let an app silently move another app's photo | The original screenshot stays in Screenshots | Save a copy, then offer to move saved originals to the trash (F24). Android asks the user each time |
| Signing key lost | Cannot update the installed app | Back up the key file |

## 11. Acceptance criteria

- [ ] F1: The app appears when sharing an image from the gallery.
- [x] F1: Sharing from Messenger works, or the fallback does.
- [x] F2: Several images save to one album, and a partial failure reports the count saved.
- [x] F3: The preview matches the shared image.
- [x] F4, F5: A new album appears in the gallery with the photo inside. Invalid names are rejected.
- [x] F5: Saving to an existing album overwrites nothing.
- [x] F5: The saved file's SHA-256 matches the bytes the app received. (Android may remove location data when an app shares a photo, so the original can differ.)
- [x] F6: The last used album is listed first.
- [x] F7: Cancel leaves no file behind.
- [x] F8: Success and failure both show a clear message, and failure leaves no partial file.
- [x] F9: Saving the same image twice to one album shows a warning.
- [x] F10: A clear QR image suggests the QR album; an ordinary photo does not.
- [x] F11, F12: Albums, photos and the light/night switch work from the app icon.
- [x] F13: Moved photos appear in the new album and are gone from the old one.
- [x] F16: A pinned album comes first in both places until it is unpinned.
- [ ] F14: Tapping a bank app opens it.
- [x] F15: Several albums or photos can be moved or deleted, and Cancel deletes nothing.
- [ ] F17, F18: Photos and a ZIP can be sent to a chat app. Closing the progress card leaves no file.
- [x] F19: With the app closed, a screenshot opens the panel, and tapping an album saves it. Without the permission, the notification does the same.
- [x] F21: Pinching steps through 2, 4, 8 and 12 per row both ways, and the size stays after reopening.
- [x] F22: Swiping selects, swiping again deselects, and up or down still scrolls.
- [x] F23: A renamed album keeps its photos and pin. A name already in use is refused.
- [ ] F15: Delete both removes the album copy and moves the original to the trash. Refusing Android's question deletes nothing. (Version 1.3: passed on the phone with made-up pictures. Android's real question is still to be tried.)
- [ ] F24: Only screenshots with an identical copy are offered (tested). Clearing and restoring through Android's question works.
- [ ] F20: Other albums are offered only while the switch is on. They never appear on the home screen.
- [x] No permission prompts appear while both switches are off.
- [x] Release APK is under 1 MB.

Ticked items passed on the phone, by hand or in automatic tests with made-up images. The others still need a try by hand.

## 12. Milestones

| # | Milestone | Done when |
|---|---|---|
| 1 | Toolchain and empty app (done, 29 December 2026) | Installs on the phone from VS Code |
| 2 | Share target with preview | Image appears from gallery share |
| 3 | Create album and save | Visible in gallery |
| 4 | Recent albums and duplicates | F1 to F9 acceptance criteria pass |
| 5 | QR suggestion | F10 passes and the APK size is measured |
| 6 | Clean up the PC | [CLEANUP.md](CLEANUP.md) is completed |

## 13. After v1

- See the feature expansions in [USE_CASES.md](USE_CASES.md).
- Saved photos are visible to the gallery, apps with photo access and possibly cloud backup.

## 14. Open items

1. Try the unticked items in section 11 by hand, and F19 after a phone restart.

## 15. Handoff summary

**Objective:** save images shared from any app into user-chosen gallery albums, for personal use.
**Decided:** name SavetoAlbum; Kotlin with classic Views; ZXing for QR suggestions; VS Code and Gradle on Windows; realme 8.
**Done:** research, the documents, the Messenger share check, the Kotlin extension, the Android SDK install, and signed release 1.3 with saving, album screens, moving and deleting photos, bank app shortcuts and light/night mode. The duplicate warning, QR suggestion and pinned albums are included.
**Next:** back up the signing key and project, then work through [CLEANUP.md](CLEANUP.md).

## 16. Changes from 0.3

- Renamed from "Share to Album" and widened from Messenger and GCash to any app.
- Added F10, `QrDetector` and one allowed library.
- Set a 50 MB image cap and exact tool versions.
- Clarified partial failures, reinstall limits and the SHA-256 check.
- Added the signing key command, milestones 5 and 6, and the cleanup file.
