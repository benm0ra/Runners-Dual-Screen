<img src="docs/icon.png" width="96" alt="">

# Runners Dual Screen

A launcher for playing Night-Runners (Prologue and Private Alpha) on the AYN Thor. One app: import your own copy and play, with a flip phone on the second screen.

**Fan project.** Not made by or connected to PLANET JEM. No game files are included: bring your own copy, and support the developer on [Patreon](https://www.patreon.com/NightRunnersGame), [Steam](https://store.steampowered.com/app/2707900/) or [itch.io](https://planet-jem.itch.io/night-runners-private-alpha).

## How it's put together

This is a modified version of [Winlator Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) (release tag `v5.1-h`, commit `94a4009`), which runs Windows games on Android. Changes from the original:

- `app/src/main/java/com/thorgarage/launcher/`: the launcher, second screen, itch.io, news and car data receiver
- `app/src/main/java/com/thorgarage/launcher/Engine.java`: sets Winlator up without showing its screens
- `app/src/main/assets/runners/`: the interface
- `app/src/main/AndroidManifest.xml` and `app/build.gradle`: app name, icon, start screen, version and signing

Winlator's own README is in `WINLATOR-README.md`.

## Building

Push to `main`, or run the **Build Runners Dual Screen** workflow. The APK appears under the run's artifacts. It needs two repository secrets, `RUNNERS_KEYSTORE_B64` and `RUNNERS_KEY_PASSWORD`.

## License

GPL-3.0, the same as Winlator Ludashi. See `LICENSE` and `THIRD_PARTY_NOTICES.txt`. Fonts are under the SIL Open Font License (`app/src/main/assets/runners/fonts-LICENSE.txt`). If you give someone the APK, you also have to offer them this source.
