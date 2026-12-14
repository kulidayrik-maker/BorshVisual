# BorshVisual v23.2 — Launcher, Worlds & Friends Update

## Launcher input
- Right Shift now toggles BorshVisual screens globally, including Friends, instead of leaving Friends trapped on screen.
- Escape remains available to close the active screen.

## Launcher worlds
- Single-player saves are synchronized between `.minecraft/saves` and `.minecraft/borsh/saves` before launch and after exit.
- The sync copies worlds and never intentionally deletes a world.
- Conflicting target worlds are backed up under `.borsh-backups` before replacement.
- Existing server-list sync remains enabled for `servers.dat`.

## Friends and remote cosmetics
- Added a shared Firebase Realtime Database relay configuration to Friends.
- Presence now advertises selected aura, wings, China Hat, head halo, halo/orbit and emote state.
- Remote 3D cosmetics render for online friends who also have BorshVisual.
- Both players need the same Firebase RTDB URL/API key, Anonymous Authentication enabled, compatible RTDB rules, and each other in their local friend list.
- A normal Minecraft server does not relay arbitrary mod cosmetics between clients; this relay is required.

## Notes
- Firebase API key is a public application identifier. Never enter a Microsoft password or Microsoft access token into the Firebase fields.
- The update was syntax/configuration checked. A full Gradle build and Windows/Minecraft runtime test were not available in the packaging environment.


## v23.2.1 compile fix
- Added the missing LWJGL GLFW import to `MenuScreen.java`, fixing the `GLFW_KEY_ESCAPE` symbol error reported by GitHub Actions.
- Bumped the Fabric mod version to `1.7.3`.
