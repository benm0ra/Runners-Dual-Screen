**1.14-alpha** is a fan launcher for Night-Runners on AYN Thor. Bring your own copy of Prologue or Private Alpha.

### Install or update
Download `Runners-Dual-Screen.apk` below. If you’re on Runners 1.13, install it over your existing app. **Do not uninstall first.** Export important saves before updating.

This build shares its Android package ID with Winlator Ludashi. If you have Ludashi installed, back up and verify its data before removing it. Uninstalling deletes its private files. Separate-package Runners test builds use a different container and won’t update in place.

### New in 1.14
- Selecting a missing edition now opens import steps, even if the other edition is installed. The launch button starts immediately.
- **Steady 30** uses sharpened 540p with a 30 FPS cap. **High FPS** uses sharpened 480p without a cap. Both turn off frame generation.
- Auto Tune avoids aggressive CPU and memory settings at the 30 FPS target and preserves the last confirmed working tune.
- The second screen slows its capture rate when copying frames is expensive. Returning to the launcher beside a running game keeps its session active.

### Testing
Automated checks and emulator tests passed. The emulator uses a stand-in game. This version’s performance and stability still need confirmation on a physical Thor.

For problems, open **Setup → Help → Copy report** and [file an issue](https://github.com/benm0ra/Runners-Dual-Screen/issues/new).
