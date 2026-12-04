# ShareAdd 1.3.0-preview

Local review branch: codex/shareadd-experimental. The baseline is the 1.2.1 source commit 98c1a93. The two APKs are debug builds intended for a disposable emulator. No release signing, push, or publication was performed.

## What changed

- Places is the default destination and returns matches directly. Events and Statistics are tabs with predictable Back navigation. Filters collapse, empty searches offer a reset, and statistic cards open their corresponding places.
- Place editing shows its three required inputs first and displays validation beside the field. An incoming share asks before replacing a modified draft. Ratings have explicit labels. Category deletion previews the number of places and lets users pick where to move them.
- Group sharing selects places and previews the outgoing text. Invitation options are collapsible, event types wrap in rows, photos require an explicit choice, and event edits have a separate save action.
- PIN verification migrates the old hash after a successful entry. PIN attempts have a temporary pause, and PIN-protected apps can relock on return after two background minutes. Neither control encrypts saved data.
- Backup export explains its contents. PackageInfoCompat covers Android 8. Import matching preserves the case of link identifiers. Backup streams are limited to 1 GiB and deeply nested JSON is rejected. New photos are validated and limited to 32 MiB each. Draft-owned images are cleaned when explicitly removed or discarded. Existing unreferenced images are left alone.
- Unused app network permissions were removed while map links still open in Android's external handlers.

## Builds and evidence

Use the APK named ShareAdd-1.3.0-preview.apk for side-by-side review. Its application ID ends with .preview, so the current installation and the preview use separate storage. The upgrade-debug APK uses the original application ID and the local debug certificate. Keep it for disposable upgrade tests.

Generated APKs, logs and screenshots are in app/build/review in this worktree.

- Build gate: gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
- Side-by-side build: gradlew.bat :app:assembleDebug -PshareaddSideBySide=true
- Unit tests: 108 passed. Android Lint: 0 errors, 43 warnings, 6 hints.
- Android 16.1: compared the published 1.2.1 APK and the preview on the same emulator. At default font size, the add label moved from y=1360 to y=610 on the 1080 × 2400 display. The preview showed validation inline, opened the event editor with all four types visible and returned to Places on Back. The Arabic Places screen retained Add and navigation at 1.5× font scale. English loaded after switching the app language.
- Sharing preview: the chosen test address appeared and its private note was absent. No message was sent.
- Android file picker: wrote a v2 backup to Downloads, validated the file, reopened it, inspected the preview and confirmed import. This UI test used the preview's initial data.
- Android instrumented upgrade: installed a 1.2.1 debug build, wrote synthetic persisted data and installed version code 5 over it without clearing its data. The candidate verified the legacy PIN migration, saved place, private note, photo, category, event, and custom template. It checked skip and merge plans and applied a replace restore through the Android stores and journal, then compared the recovered photo bytes and event attachment.
- The upgrade used identically debug-signed builds. Compatibility with the privately held release signing key and distributable release upgrade remains a release check.

## Review limits

Direct tests on Android 8/8.1, a physical biometric device, TalkBack, small hardware form factors, third-party receiving apps and Google Drive were outside the emulator run. A shell action for entering a test map URL was blocked by automatic review, so the picker and upgrade checks are recorded separately from direct entry of a complete place through the editor. There is no representative performance, memory or battery baseline. CI and any distribution remain separate release work.

## Rollback for review

The side-by-side APK can be uninstalled without touching the published application. Leave the original signed release installed on personal devices. For the disposable upgrade test, reinstall the baseline into a clean test install and re-seed or import its backup. The migrated PIN is intended for the preview and later compatible versions.


## Follow-up audit fixes

- Backup v2 requires the places section. An explicit empty list remains valid. The reader rejects a missing section before planning or writing changes.
- Backup v2 can include an optional eventPhotos section for invitation images whose saved place was deleted or never linked. Restoring those images uses the same validated staging and journal as place images. Existing backups still import. Older ShareAdd versions can read the regular v2 records but do not restore images from the optional section.
- Android 9 and 10 use strong biometrics with a button to return to the app PIN. Other supported versions keep the previous authenticator selection. Selection is unit-tested for API 26–30 and 36. A fingerprint unlock on actual Android 9 or 10 remains unverified because the available emulator runs Android 16.1.
- Verification: 112 unit tests passed. Debug and release lint each reported 0 errors, 43 warnings, and 6 hints. The Android 16.1 instrumentation reran a 1.2.1 debug upgrade and verified both normal restore and restore of a detached invitation photo byte for byte. It also verified that a backup with no places section was rejected while the existing place stayed on disk.


## ShareAdd 1.3.0 release verification

- The side drawer scrolls at default and 150% font size. On the Android 16.1 test emulator, a swipe at default font size reached Lock App and opened the PIN screen.
- The release APK uses application ID com.example.shareadd, version code 5, and the same signing certificate as published 1.2.1.
- Installed the signed 1.3.0 APK over official 1.2.1 on the disposable emulator. The installation timestamp stayed the same. Export comparisons preserved the test address, private note, image bytes, category, settings, invitation link and custom template.
- Download/ShareAdd.apk is the exact APK tested. Its SHA-256 checksum is 3955a7afebc9434fff2fd6badce483b0e82864cabc21902fc82578a56c269224.


## ShareAdd 1.3.1 release verification

- Place and invitation sharing now open with a message preview, an edit action, and a single share button. Available photos are selected by default and can be excluded in the composer. Templates, notices, QR, and invitation date and time options are available on demand.
- The Android 16.1 sharing tests covered photo selection by default, opting out, and handing the edited text to the place-sharing action. All 112 unit tests passed and release lint reported zero errors.
- The signed release uses version code 6 and the 1.3.0 signing certificate. An in-place update over the official 1.3.0 APK kept the original installation timestamp. Exported place data, private notes, photos, settings, categories, linked invitation, and custom template matched before and after.
- The numbered APK and unified download are byte-identical to the APK used for the upgrade test. SHA-256: `e25c0814ba2db67903558c2a587746420e8390cf73e932d18a0f8859e1a79325`.
