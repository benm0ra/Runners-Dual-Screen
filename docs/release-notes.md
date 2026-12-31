**This is an alpha.** It passes its automated tests, including setup and a launch on a two-screen Android emulator, and on a real AYN Thor Max the Private Alpha starts and gets into a car. It drives at about 30 FPS at 540p. It has crashed there twice, and this version should fix the likely cause.

Runners Dual Screen is a launcher for playing Night-Runners on the AYN Thor, with a flip phone on the second screen. **It doesn't include the game.** Bring your own copy of the Prologue or Private Alpha.

### Install
1. Download `Runners-Dual-Screen.apk` below (about 557 MB).
2. If Winlator Ludashi is installed, uninstall it first, because both use the same app ID. That deletes its games and settings, so back up what you need.
3. Install the APK, open it and follow the three steps. The first launch takes a few minutes to set up.

### New in 1.13
- **A real garage.** The menu has a new, original car: red for the Private Alpha, silver for the Prologue. Its headlights start up when the game is ready. The app icon matches.
- **Menu music,** a new drum and bass track, and new sound effects to go with it.
- **The game's map and gauges on the bottom screen while you drive.** Nothing to set up. Tap to switch between both, map or gauges.
- **Fixed: the crash when you quit.** 1.12 added the missing Windows function in a place that can't run. If the game ever crashes, the app now closes it and goes back to the launcher (with the FPS counter on).
- **Patreon sign-in opens in your own browser,** on the other screen, while the game keeps running. Before, the page stayed blank.
- **Less clutter.** Fewer settings, pages and words. A run of ten minutes or more counts as good, so the app no longer asks.
- **Better logs.** They show when something crashed, and keep the game's log from the run before.

### New in 1.12
- **A likely fix for the crash while driving.** The game crashed twice on a real Thor, after 11 minutes and after one, both on Max FPS. The Extreme CPU mode turned off a protection that keeps the processor cores in step, and so did Fast, which four of the five old profiles used. Both new modes keep it on. With it on, the same game ran for over 17 minutes without a crash, about four of them driving and the rest parked on the road.
- **Two modes instead of five profiles.** Steady 30 (540p sharpened, held at 30) and High FPS (480p sharpened, no cap). Resolution, frame cap and the FPS counter sit right below, and everything else is under More settings. Your own settings and saved tunes stay.
- **The mouse arrow hides itself** when nobody moves it.
- **Fixed: the game crashed on a missing Windows function,** which it seems to call when it closes. The app adds that function to its own Wine. Your game files aren't changed.
- **The run log shows the real speed.** With the FPS counter on, it writes the average and lowest FPS every minute, and keeps the game's own log and graphics options next to it.

**How fast is it?** Measured on a Thor Max: 30 FPS at 540p, with the graphics chip 64 to 88% busy. The graphics chip is the limit, so lowering the graphics in the game's own settings helps most.

### New in 1.11
- **Cluster and map on the phone, if you want them.** Turn it on in Setup, Screens. While you drive, open Live on the phone, drag a box around the game's cluster or map, and that part shows large on the second screen. It's off by default and only works while Live is open, because copying takes a little speed. Not yet tried on a real Thor.
- **Reports are quicker and safer to make.** The app no longer searches the Thor's whole storage for the game's log.

### New in 1.10
- **Menu sounds.** Moving, picking, switching tabs, the phone's keys and launching all have their own. They never play over a running game.
- **One button for quiet.** The speaker next to the clock, or Y on the controller: once stops the music, twice silences everything, three times brings it back.
- **Open on a computer.** Setup, Help shows a short address. Open it on a computer on the same Wi-Fi and copy the report there. Reports now also include Unity's own crash report and the run before.
- **Max FPS no longer uses Extreme CPU mode.** The first crash on a real Thor happened with it. You can still pick Extreme under Speed.

### New in 1.9
- **Fixed: the game ran, but "Starting up…" never went away.** The loading screen didn't recognise the window the game draws in, so it stayed on top of a running game. It now goes away as soon as the game draws.

### New in 1.8
- **Uninstalling no longer deletes your progress.** Slots, backups, tunes, run log and notes are also kept in `RunnersDualScreen/backup`. After a reinstall the app finds them, and your games, and offers to bring everything back. Your itch.io key is never copied there.
- **Share report** sends the report as a file to Discord, mail or anything else. Look in Setup, Help.

### New in 1.7
- **Updates inside the app.** It checks this page for new versions, then downloads, checks and installs them. Your games, tunes and saves stay. Look in Setup.

- **Find settings that work.** If the game doesn't start, the app can try up to eight sets of drivers and settings by itself, and keeps the first one that runs. Your own settings are kept, and Copy report lists every try. You can also start it from Setup, Help.
- Pressing Launch twice no longer starts two runs, and Launch goes back to a game that is still open. Less work goes on in the background while you play.

### New in 1.6
- **Auto Tune** (Speed): drive a few short tests and the app finds the best settings. Each test changes one thing, measures a minute of driving, and keeps only what helps. Start and results are on the phone screen.
- **Save slots** (Setup, Saves): ten named copies of your progress for each build, a backup after every run, and export to a file.

### New in 1.5
- Every launch now keeps a log. If the game gets stuck on "Starting up", the app says so after 90 seconds, and Setup, Help, Copy report explains what happened.

### New in 1.2
- Fixed the controller going dead, and the app closing, when the phone opened on the second screen. **If you have 1.1, replace it.**
- A graphics driver that won't load no longer crashes the game. The app uses AYN's own driver instead.
- Closing the game from Recents no longer blocks the next launch.
- Downloads from itch.io survive low storage and short network drops.
- Setup repairs itself if it was cut off or ran out of space.

### Known limits
- The Extreme CPU mode and other options under More settings can crash the game. Start with Steady 30.

### Something broke?
In the app, open Setup, Help, Copy report, and paste it into a [new issue](https://github.com/benm0ra/runners-dual-screen/issues/new).

This is a fan project, not made by or connected to PLANET JEM. Support them on [Patreon](https://www.patreon.com/NightRunnersGame), [Steam](https://store.steampowered.com/app/2707900/) or [itch.io](https://planet-jem.itch.io/night-runners-private-alpha).

It's based on [Winlator Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) and licensed under GPL-3.0. The source for this version is this tag. Clone it with `--recurse-submodules` to get everything.
