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
- Both players need the same Firebase RTDB URL/API key, Anonymous Authentication enabled, compatible RTDB rules, and must be online on the same Minecraft server. A one-way local add is sufficient: the recipient does not need to add the sender back.
- A normal Minecraft server does not relay arbitrary mod cosmetics between clients; this relay is required.

## Notes
- Firebase API key is a public application identifier. Never enter a Microsoft password or Microsoft access token into the Firebase fields.
- The update was syntax/configuration checked. A full Gradle build and Windows/Minecraft runtime test were not available in the packaging environment.


## v23.2.1 compile fix
- Added the missing LWJGL GLFW import to `MenuScreen.java`, fixing the `GLFW_KEY_ESCAPE` symbol error reported by GitHub Actions.
- Bumped the Fabric mod version to `1.7.3` in that intermediate archive; the current Friends fix is `1.7.4`.


### Friends sync correction (v23.2.2)
- Friends list is published in heartbeat field `f`.
- One-way add is sufficient: recipient sees the sender's cosmetics and emotes without adding back.
- Incoming friend list is installed before remote animation visibility checks.
- The UI no longer says both players must manually add one another.
- Firebase setup requires Anonymous Auth and Realtime Database rules documented in `launcher/README.md`.


### v23.2.2 — Friends sharing fix
- Heartbeats now contain the sender's friend nickname list (`f`).
- A one-way add is sufficient for the recipient to see the sender's cosmetics and emotes.
- Remote friend lists are loaded before animations are accepted, fixing the previous ordering problem.
- Friend add/remove triggers an immediate heartbeat.
- See `FRIENDS-SETUP.md` for required Firebase setup, Auth and database rules.
