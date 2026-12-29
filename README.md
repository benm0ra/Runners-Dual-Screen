<img src="docs/icon.png" width="96" alt="">

# Runners Dual Screen

A launcher for playing Night-Runners (Prologue and Private Alpha) on the AYN Thor. One app: import your own copy and play, with a flip phone on the second screen.

**Fan project.** Not made by or connected to PLANET JEM. No game files are included: bring your own copy, and support the developer on [Patreon](https://www.patreon.com/NightRunnersGame), [Steam](https://store.steampowered.com/app/2707900/) or [itch.io](https://planet-jem.itch.io/night-runners-private-alpha).

## Get it

**Alpha.** It passes its automated tests, but nobody has confirmed it on a real Thor yet. Expect problems.

1. Download `Runners-Dual-Screen.apk` from [Releases](https://github.com/benm0ra/runners-dual-screen/releases).
2. Keep Ludashi installed. Close the other app’s game session before launching because both engines use some of the same local ports. Builds using `com.thorgarage.runners` install separately. Older Runners builds (through 1.2-alpha) share Ludashi’s ID. Back up saves and settings before removing any older app. The new install has its own private container and settings, but imported games in shared storage may still be shared. Avoid deleting shared imports from either app.
3. Install the APK, open it and follow the three steps.

Something broke? In the app, open Setup, Help, Copy report, and paste it into a [new issue](https://github.com/benm0ra/runners-dual-screen/issues/new).

## Back up progress

Select the edition, quit the game, then go to **Setup → Saves**. Use **Back up now** to capture the current game folder. **Back up after play** is optional and runs on normal Exit. A crash or force-stop can skip it.

**Export latest** opens Android’s file picker. Choose Google Drive if its provider is installed and signed in, or save the ZIP somewhere outside the app. Wait for uploads to finish. The ZIP contains game data and may include logs or identifiers. Keep it private. There is no automatic cloud upload.

**Restore ZIP** reads an exported Runners archive. **Restore latest** uses the newest local copy. Restoring saves the previous nonempty folder first, so the latest copy can then be the progress you just replaced. Make a fresh backup before exporting the restored game. The app keeps five regular backups per edition plus pre-restore copies. Uninstalling removes them.

The helper looks in the Wine user’s AppData/LocalLow/PLANET JEM SOFTWARE folder for the selected Unity product and checks for Easy Save files. Detection is based on the supplied Windows builds. Check progress in-game after restoring. Backups do not include other apps’ containers, the Windows registry, or game installation files.

**Upgrading from 1.2 or earlier** — keep the old install until you have separately copied and verified its saves. Android isolates its private files from this build. This exporter can only back up progress in its own container.

### Named slots

In **Setup → Saves**, cycle through slots 1–10 and choose **Save to slot** after quitting. Each edition has its own slots. These preserve the last progress written by the game. They cannot capture a live race or unsaved changes. Slots survive rotating backups, but uninstalling removes them. Use **Export slot** to keep a ZIP elsewhere. Restore with the game closed, then launch again. Android may discard a backgrounded game at any time.

## Auto Tune (beta)

In Speed, enable the FPS counter, disable frame generation and select **Test and launch**. Start driving promptly. The first 30 seconds of detected window updates are warmup. The next 60 seconds count updates and when available, intervals longer than 1.5 times the target frame duration. Pauses over three seconds restart warmup. Uncapped runs use 30 as the target.

Quit and check Speed. Below 95% of target, try one lower resolution and repeat the same route. Restore the prior resolution there if needed. The test cannot distinguish menus from driving or verify actual panel FPS. It saves only the latest result per edition and hides results when the detected build changes. A missing sample never changes settings.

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

GPL-3.0, the same as Winlator Ludashi. See `LICENSE` and `THIRD_PARTY_NOTICES.txt`. Fonts are under the SIL Open Font License (`app/src/main/assets/runners/fonts-LICENSE.txt`). If you give someone the APK, you also have to offer them this source.
