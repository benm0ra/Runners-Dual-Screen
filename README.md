<img src="docs/icon.png" width="96" alt="">

# Runners Dual Screen

A launcher for playing Night-Runners (Prologue and Private Alpha) on the AYN Thor. One app: import your own copy and play, with a flip phone on the second screen.

**Fan project.** Not made by or connected to PLANET JEM. No game files are included: bring your own copy, and support the developer on [Patreon](https://www.patreon.com/NightRunnersGame), [Steam](https://store.steampowered.com/app/2707900/) or [itch.io](https://planet-jem.itch.io/night-runners-private-alpha).

## Get it

**Alpha.** It plays on a real Thor Max at a steady 30 FPS. Expect rough edges.

1. Download `Runners-Dual-Screen.apk` from [Releases](https://github.com/benm0ra/runners-dual-screen/releases).
2. Updating Runners 1.13? Install over it to keep your saves. This build uses `com.winlator.cmod`, the same ID as Winlator Ludashi. If you have Ludashi, keep it installed until you have exported and verified your data. The separate `com.thorgarage.runners` test builds use their own container and do not update this version.
3. Install the APK, open it and follow the three steps.

Start with **Steady 30** for sharpened 540p, or select **High FPS** for uncapped 480p. Both start with the intermediate CPU preset and frame generation off. For a sharper picture, run Auto Tune at 30 FPS on the same route. A short test cannot guarantee long-session stability.

Something broke? In the app, open Setup, Help, Copy report, and paste it into a [new issue](https://github.com/benm0ra/runners-dual-screen/issues/new).

## How it's put together

This is a modified version of [Winlator Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) (release tag `v5.1-h`, commit `94a4009`), which runs Windows games on Android. Changes from the original:

- `app/src/main/java/com/thorgarage/launcher/`: the launcher, second screen, itch.io, news and car data receiver
- `app/src/main/java/com/thorgarage/launcher/Engine.java`: sets Winlator up without showing its screens
- `app/src/main/assets/runners/`: the interface
- `app/src/main/AndroidManifest.xml` and `app/build.gradle`: app name, icon, start screen, version and signing

Winlator's own README is in `WINLATOR-README.md`.

## Building

Push to `main`, or run the **Build Runners Dual Screen** workflow. The APK appears under the run's artifacts. To publish a release, run the workflow by hand with **Publish** ticked. The version comes from `app/build.gradle`, and alpha or beta versions are marked as pre-releases. It needs two repository secrets, `RUNNERS_KEYSTORE_B64` and `RUNNERS_KEY_PASSWORD`.

## License

GPL-3.0, the same as Winlator Ludashi. See `LICENSE` and `THIRD_PARTY_NOTICES.txt`. Fonts are under the SIL Open Font License (`app/src/main/assets/runners/fonts-LICENSE.txt`). The garage and icon are original, drawn by `tools/car/car.py`. The menu music and sounds were made with ElevenLabs. If you give someone the APK, you also have to offer them this source.
