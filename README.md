# wifiaps for Android

A phone version of [wifiaps](https://github.com/bartverm/wifiaps): a live list of every WiFi access point (BSSID) in range, where you give
APs your own names, so you see "Living room" and "Office" instead of matching MAC addresses by hand.

- One card per BSSID: your name (or the SSID), SSID, vendor, BSSID, band and channel, security, signal in dBm with
  a coloured bar, a signal history sparkline and how long ago it was seen. Rows not seen for a while are dimmed.
- The card at the top shows the AP you are connected to, updated every second, with its name if you gave it one.
- Tap an AP to name it. Existing names are offered as chips. After naming, wifiaps asks which other BSSIDs look like
  the same device (one AP usually broadcasts several, one per SSID and band): the closest matches are ticked, ones
  that might be a neighbouring AP of the same make are listed unticked. Same rules as the desktop version.
- **Grouped** shows one row per named AP, with its best signal, its SSIDs, bands and vendors. Tap to expand,
  the pencil to rename or remove the name from the whole group.
- **Sort** cycles signal / name / channel; the search icon filters on name, SSID, BSSID or vendor.
- ⋮ → **Import names…** reads the desktop `~/.config/wifiaps/names.json` (merged; imported names win),
  **Export names…** writes the phone's names in the same format.
- ⋮ → **Settings**: scan interval, how long unseen APs stay listed, keep the screen on.

Scanning runs only while the app is on screen.

## Android's limits

- **Permissions.** Android gives apps scan results only with the location permission (and from Android 13 also
  "Nearby Wi-Fi devices"), and only while Location is switched on.
- **Scan throttling.** Apps may start at most 4 scans per 2 minutes. While throttling is on, wifiaps scans every 30 s
  or slower, and the list also picks up scans that other apps or the system make. For a faster list turn on
  Developer options (Settings → About phone → tap Build number 7 times), then turn off
  **Developer options → Wi-Fi scan throttling**. The connected AP's signal updates every second either way.
- iPhones give apps no way to list access points, so there is no iOS version.

## Build

Needs JDK 17 and the Android SDK (platform 35). With `local.properties` pointing at the SDK (`sdk.dir=...`):

```sh
./gradlew testDebugUnitTest      # MAC sibling rules, channels, security labels
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
```

Install the APK by copying it to the phone and opening it (allow installing from that app), or with
`adb install -r app/build/outputs/apk/release/app-release.apk`.

Release builds are signed with the key named in `~/.gradle/gradle.properties` (never in this repo):

```properties
WIFIAPS_KEYSTORE=/path/to/wifiaps-release.jks
WIFIAPS_KEYSTORE_PASSWORD=...
WIFIAPS_KEY_ALIAS=wifiaps
```

Without these, the release build is signed with the debug key, which works for trying it out. An APK only installs
over an existing install when it is signed with the same key.

On an ARM64 Linux machine the SDK's `aapt2` is an x86-64 binary; it runs under qemu-user with an x86-64 glibc
sysroot (`QEMU_LD_PREFIX`).

The vendor list (`app/src/main/assets/oui.bin`, a gzipped TSV) is built from the IEEE OUI list by `tools/make_oui.py`
(needs `hwdata` or `ieee-data`). Run it again to refresh.

## License

MIT
