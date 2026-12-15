# BorshVisual v23.5 — matched launcher and mod build

## v23.5 note
The matched launcher bundle now reports launcher `1.8.2-v23.5` and embedded Fabric mod `1.7.6-v23.5`. The in-game Party tab, global Right Shift shortcut and middle-click waypoint feature are included in this mod build.

## Why the launcher could run an older mod
The mod JAR is bundled into `BorshLauncher.exe` during the Windows packaging job. Downloading a JAR from a newer GitHub Actions run while keeping an older EXE leaves the launcher's embedded JAR unchanged. The launcher installs its embedded JAR to `.minecraft/borsh/mods` each time it launches.

## Fixes
- One build version across Gradle and Fabric metadata.
- Launcher reads the real version from `fabric.mod.json`.
- SHA-256 comparison detects stale/modified installed JARs even when file sizes match.
- Old renamed copies of Borsh Visual are backed up outside `/mods`; unrelated mods are untouched.
- GitHub Actions provides a single `BorshVisual-Windows-Complete` artifact. Download that artifact from the latest successful workflow run so EXE and embedded JAR always match.

## Install
1. Push the updated source to GitHub.
2. Wait for the `build` workflow to finish successfully.
3. In that exact successful run, download `BorshVisual-Windows-Complete`.
4. Replace the old `BorshLauncher.exe` with the EXE from that package.
5. Start the new launcher and check the home-screen Borsh Visual version. It should show `1.7.6-v23.5`; installation will update the mod in `.minecraft/borsh/mods`.

Do not use an EXE from an older Actions run or copy an old mod JAR into the Borsh instance.
