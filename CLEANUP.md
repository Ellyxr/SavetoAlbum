# SavetoAlbum: Installed Tools and Cleanup

> **Reminder:** when SavetoAlbum is finished, work through this list.

- This is a checklist, not an automatic alert.
- Update the Status column whenever something is installed or removed.
- Last checked: 29 December 2026.

## 1. Before removing anything

- [ ] Back up the source code and the final release APK.
- [ ] Back up the signing key (`%USERPROFILE%\savetoalbum.jks`). Without it, the installed app cannot be updated without uninstalling it first.
- [ ] Check that no other Android or Gradle project uses the SDK or `.gradle` folder.

The app keeps working on the phone after the PC tools are removed.

## 2. Added for this project: remove at the end

| Done | Item | Location | Status |
|---|---|---|---|
| [ ] | Kotlin by JetBrains 0.0.272 | VS Code extension | Installed |
| [ ] | Gradle for Java (optional) | VS Code extension | Not installed |
| [ ] | Android SDK: command-line tools, `adb`, platform, build tools | `%LOCALAPPDATA%\Android\Sdk` | Installed |
| [ ] | Android CLI files, added by the SDK install | `%USERPROFILE%\.android\bin`, `.android\cli` and `.android\analytics.settings` | Installed |
| [ ] | Gradle downloads and cache | `%USERPROFILE%\.gradle` | Created |
| [ ] | `ANDROID_HOME` (`Path` was not changed) | User environment variables | Set |
| [ ] | Build output | `.gradle\`, `.kotlin\`, `build\`, `app\build\` in the project | Created |
| [ ] | Test signing key, made automatically for debug builds | `%USERPROFILE%\.android\debug.keystore` and `debug.keystore.lock` | Created |
| [ ] | Signing key. Back it up first | `%USERPROFILE%\savetoalbum.jks` | Created |

Run these in PowerShell from the project folder, one step at a time. The delete commands are permanent and skip the Recycle Bin.

**VS Code extensions**

```powershell
code --uninstall-extension jetbrains.kotlin-server
code --uninstall-extension vscjava.vscode-gradle   # only if installed
```

**Stop running tools first**

```powershell
.\gradlew.bat --stop
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" kill-server
```

**Build output** (can be rebuilt)

```powershell
Remove-Item -Recurse -Force .gradle, .kotlin, build, app\build -ErrorAction SilentlyContinue
```

**Gradle cache**

```powershell
Remove-Item -Recurse -Force "$HOME\.gradle"
```

**Android SDK**

```powershell
Remove-Item -Recurse -Force "$env:LOCALAPPDATA\Android\Sdk"
```

**Android CLI files and test key** (leaves the older `adbkey` files alone)

```powershell
Remove-Item -Recurse -Force "$HOME\.android\bin", "$HOME\.android\cli", "$HOME\.android\analytics.settings"
Remove-Item -Force "$HOME\.android\debug.keystore*"
```

**Environment variable**

```powershell
[Environment]::SetEnvironmentVariable('ANDROID_HOME', $null, 'User')
```

- If an SDK folder was added to `Path`, remove only that entry: search Windows for "environment variables" and edit the user `Path`.

**Signing key**

- Keep it if the app may ever be updated.
- Otherwise, delete `%USERPROFILE%\savetoalbum.jks` by hand.

## 3. Already on this PC: do not remove

- JDK 25.0.2, VS Code and Git.
- Extensions `redhat.java`, `usernamehw.errorlens` and `mathiasfrohlich.kotlin`.
- `fwcd.kotlin`: disabled for this project. Re-enable it at the end if you still want it, after removing Kotlin by JetBrains.
- `%USERPROFILE%\.android\adbkey` and `adbkey.pub`: created in August 2025, before this project. Review any other files that appear in that folder later.

## 4. On the phone

- [ ] In Developer options, tap Revoke USB debugging authorizations.
- [ ] Turn off USB debugging, then Developer options.
- [ ] Keep the app if you use it. If you uninstall it, the saved photos should stay in the gallery, but back them up first.

## 5. Check afterwards

Open a new terminal:

```powershell
code --list-extensions | Select-String 'jetbrains.kotlin|vscode-gradle'   # shows nothing
Get-Command adb -ErrorAction SilentlyContinue                             # shows nothing
$env:ANDROID_HOME                                                         # shows nothing
Test-Path "$env:LOCALAPPDATA\Android\Sdk", "$HOME\.gradle"                # False, False
```

- Restart VS Code first if `ANDROID_HOME` still shows in its terminal.
