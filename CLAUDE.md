# wifiaps for Android

Android port of the desktop wifiaps (`../wifiaps`, a Python curses TUI): live BSSID list with user-given names.
User-facing docs are in README.md.

## Layout
- Kotlin + Jetpack Compose, one module `app`, package `app.wifiaps`, minSdk 29, target 35.
- `Mac.kt`: pure helpers ported from the desktop file (`isSibling`, `isCloseSibling`, channels, security labels).
  Keep them in step with `../wifiaps/wifiaps`; their rules are explained in that project's CLAUDE.md. Unit tests in
  `app/src/test`.
- `MainViewModel.kt`: scanning (`WifiManager.startScan` + scan-results broadcast), connected-AP polling every second,
  ingest/expiry like the desktop `Monitor`, names and settings.
- `Rows.kt`: filter, sort and grouping. `Ui.kt`: screens and dialogs. `MainActivity.kt`: permissions, import/export, theme.
- `Store.kt`: names.json (app files dir, same format as desktop), bundled OUI list, settings.

## Decisions
- No automatic naming of BSSIDs that appear later (same as desktop). The sibling picker pre-ticks only close
  siblings without a name and leaves out siblings that already have the new name.
- Scanning only while the activity is started; no background service.
- While Android's scan throttling is on, the interval is at least 30 s (4 scans / 2 min).

## Build & test
- `JAVA_HOME=$(mise where java@temurin-17) QEMU_LD_PREFIX=~/.local/opt/x86_64-sysroot ./gradlew testDebugUnitTest assembleRelease`;
  SDK in `~/Android/Sdk`.
- This machine is aarch64: aapt2 is x86-64 and runs under qemu-user with the x86-64 glibc/libgcc sysroot in
  `~/.local/opt/x86_64-sysroot` (from Arch packages glibc, gcc-libs, libgcc).
- Release signing: `~/.android/wifiaps-release.jks`, password and alias in `~/.gradle/gradle.properties`
  (`WIFIAPS_KEYSTORE*`). Never commit or print them. Releases from v0.2 on must be signed with this key, or
  installs can't update. Bump `versionCode`/`versionName` in `app/build.gradle.kts` for each release.
- There is no emulator here: say what was only built/unit-tested and what still needs trying on a phone.
