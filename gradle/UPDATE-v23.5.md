# BorshVisual v23.5 — Party, key handling & shared waypoints

## Right Shift
- A global `Keyboard.onKey` mixin intercepts the RIGHT_SHIFT press before individual screens and text fields receive it.
- It opens the Borsh menu from gameplay/title and closes all Borsh-owned screens, including Party, Friends, emotes, HUD, settings, notifications and profile.
- The registered menu keybinding queue is drained to avoid duplicate toggles.

## Party
- Added a dedicated Party tab in the in-game visual menu.
- Create or join a six-character `BV-XXXXXX` invite code.
- Party presence, ready state and marker are published through the existing per-server Firebase presence relay.
- Both clients must use the same Firebase Realtime Database URL/API key, have Anonymous Authentication enabled and be connected to the same Minecraft server.
- Joining a Party code groups clients already online on that server; it does not connect players to a server, teleport them or bypass server access controls.
- Party members can see each other's Borsh cosmetic states and animations without needing to add each other to the local friend list.

## Waypoints
- Middle mouse places a waypoint at the targeted block, entity, or the end of the current aim ray when the crosshair points at open space.
- Party waypoints render as animated 3D rings and a vertical beam in the same dimension.
- Markers expire after five minutes. The Party screen has a clear-marker action, including when you have placed a solo marker before creating a Party.

## Party extras
- Ready / not-ready status appears beside member names.
- Copy invite code, join by code, leave Party, clear marker.
- Member list adapts to small window heights to avoid overlapping the action buttons.

## Compatibility / verification
- Minecraft 1.21.4, Yarn `1.21.4+build.8`, Fabric Loader `0.16.10`, Fabric API `0.119.2+1.21.4`, Java 21.
- Source syntax parse, JSON, YAML, Python compile, JavaScript syntax, Party/mixin registration and archive integrity checked.
- Full Gradle compile and a real two-client Firebase session still need verification through GitHub Actions / Windows runtime.
