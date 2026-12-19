# Vantuz

Client-side Fabric mod for Minecraft Java Edition 1.21.11. No server-side installation required.

## Requirements

- JDK 21
- Minecraft 1.21.11 with Fabric Loader
- Fabric API

## Build

```
gradlew build
```

Output: `build/libs/vantuz-1.1.0.jar` (version from `mod_version` in `gradle.properties`).

## Run (dev)

```
gradlew runClient
```

## Язык интерфейса

Названия модулей, настроек и режимов остаются на английском, как в конфиге.
При наведении на модуль в ClickGUI показывается подсказка на русском с описанием
того, что он делает. Подсказки лежат в `src/main/java/com/he/vantuz/util/Lang.java`
и ни на что, кроме отображения, не влияют.

## Controls

- RightShift: open or close the ClickGUI
- Left click a module: toggle it
- Right click a module: expand its settings
- Left drag a panel header: move the panel
- Right click a panel header: collapse it
- Left drag a slider or colour channel: set the value
- Left click a mode row: next preset, right click: previous
- Left click a bind row: press a key to assign
- `]` / `[`: next / previous config profile (rebindable in the Profiles module)

## Config profiles

On the first launch after the rename, Vantuz moves the previous name's config file,
config directory, favorites, packet log, updater state (`.cheatclient-update` in the
game directory) and the screenshot-gallery index with its recovery files
(`screenshots/.cheatclient-gallery-v1`, `.bak`, `.move`, `.lock`) to the new paths.
An entry is moved only when its new path does not exist yet; if both exist, both are
kept and the new one is never overwritten. A failed move is logged as a warning and
does not stop the client. The exact old `ClientChat` room value in a just-moved
config and its profiles is changed to `vantuz`, so existing and new users stay in
one public room. The previous official update-manifest URL in a migrated config is
accepted as an alias of the current `Kpa6ov/vantuz` feed: checks, downloads and the
changelog use the new feed, so Auto Install is not stuck on the frozen bridge feed.

## Updating from 1.0.98

The old feed (`Kpa6ov/cheatclient`) stays alive and permanently serves only the
bridge build `cheatclient 1.0.99`. A `cheatclient 1.0.98` install updates to that
bridge first; the bridge then updates to Vantuz 1.1.0 from the new feed
(`Kpa6ov/vantuz`). Vantuz 1.1.0 is newer than the bridge (1.1.0 > 1.0.99), and a
migrated config whose `AutoUpdate.Manifest` still names the old URL is redirected to
the new feed by the updater. If automatic installation fails, install
`vantuz-1.1.0.jar` from the new feed manually and remove the old JAR from `mods`.

For maintainers: `Kpa6ov/cheatclient` stays forever as the bridge feed
(`cheatclient 1.0.99`); never rename, delete or publish Vantuz there. Vantuz
releases go to the separate `Kpa6ov/vantuz` repository. Switch the working copy's
`origin` to `Kpa6ov/vantuz` before publishing; `publish.ps1` refuses a legacy
origin and refuses to publish with uncommitted sources.

`-cfg` commands are handled locally and never reach the server:

- `-cfg save <name>` snapshots every module and setting into `config/vantuz/profiles/<name>.json`
- `-cfg load <name>` restores that snapshot; `-cfg next` / `-cfg prev` cycle through profiles
- `-cfg list`, `-cfg delete <name>`, `-cfg status`

Profiles are applied only by hand: left-click a card in the Configs tab or use `-cfg load`.
Joining a world or a server never loads or changes anything; settings are universal.
Profile files contain only module state, so friends, theme and panel positions stay global.

## Features

- ClickGUI with draggable panels, per-category collapse, module search, sliders, mode
  cycling, RGBA picker, keybind capture.
- Combat: KillAura, AutoClicker, Reach, Criticals, Velocity.
- Movement: Sprint, Fly, Speed, NoFall, Step, Jesus, Spider.
- Render: PlayerESP, ChestESP, StorageESP, Tracers, Freecam, Fullbright, HUD.
- World: Scaffold, AutoTool, Nuker, FastPlace, Timer, XRay.
- Misc: AntiAFK, AutoRespawn, ChatSpammer, NameProtect, PacketLogger, Profiles.

## Module reference

| Module | Category | What it does | Key settings |
| --- | --- | --- | --- |
| KillAura | Combat | Rotates to and attacks nearby entities | Range, Trigger (Auto/Click), Profile, Rotate, Smoothness, CPS, Reaction, Sort |
| AutoClicker | Combat | Attacks the crosshair target at a set rate | CPSMin, CPSMax, Hold/Click |
| Reach | Combat | Raises block and entity interaction range | BlockReach, EntityReach |
| Criticals | Combat | Pre-attack position spoof or legit jump | Packet/Legit, Cooldown |
| Velocity | Combat | Scales incoming knockback | Horizontal, Vertical, Chance |
| Sprint | Movement | Keeps sprinting while moving | AllDirections, FoodThreshold |
| Fly | Movement | Glide or creative flight | Speed, Vertical, Glide/Vanilla |
| Speed | Movement | Multiplies ground velocity | Multiplier, Delay |
| NoFall | Movement | Spoofs onGround in move packets | MinFall |
| Step | Movement | Raises the step-height attribute | Height |
| Jesus | Movement | Holds you on liquid surfaces | Solid/Bobbing |
| Spider | Movement | Climbs while pressed against walls | ClimbSpeed |
| HUD | Render | Watermark and enabled module list | Watermark, ArrayList, Color |
| PlayerESP | Render | Boxes, health, names, distance | Range, Box, Outline, Health, Nametags, Colors |
| ChestESP | Render | Chest, barrel, shulker and item highlights | Range, per-type toggles, Items |
| StorageESP | Render | Hopper, furnace and dispenser highlights | Range, Color |
| Tracers | Render | Lines from the camera to players | Range, Color |
| Freecam | Render | Camera detached from the body | Speed |
| Fullbright | Render | Raises gamma | Gamma |
| Scaffold | Render -> World | Places blocks under or ahead of you | Delay, Rotation, Tower/Bridge |
| AutoTool | World | Switches to the best tool on attack | none |
| Nuker | World | Breaks blocks in radius | Range, Delay |
| FastPlace | World | Zeroes the item use cooldown | none |
| Timer | World | Scales the client render tick | Speed |
| XRay | World | Renders only listed blocks | Blocks (config file) |
| AntiAFK | Misc | Periodic rotation and hop | Interval |
| AutoRespawn | Misc | Skips the death screen | none |
| ChatSpammer | Misc | Sends configured messages | Messages (config file), Delay, Random |
| NameProtect | Misc | Replaces your name in entity labels | Name |
| PacketLogger | Misc | Logs packets to config/vantuz-packets.log | Direction, ToChat |
| Profiles | Misc | Named module snapshots applied by hand | Next, Previous |

## Implementation notes

- Central `ModuleManager` owns module instances, key dispatch and the `Settings`
  registry. `EventBus` carries `PacketEvent`; Fabric callbacks carry tick, frame and
  world-render events.
- Config lives at `config/vantuz.json` and stores enable state, every setting,
  ClickGUI panel positions and the active profile label. Named snapshots live in
  `config/vantuz/profiles/<name>.json`. List settings are edited in those files.
- Keybinds are per-module, stored as the `Bind` setting. RightShift is reserved
  for the GUI.
- Rotations are real (the player yaw and pitch are driven), so aim follows the target.

## Version caveats

- Dependency versions in `gradle.properties` are the closest 1.21.11 values at the
  time of writing. Verify them on https://fabricmc.net/develop before the first build.
- Mixin targets use 1.21.x Yarn names. The most likely places to need a one-line
  adjustment on a different 1.21.11 build: `ClientPlayerEntity.setVelocityClient`,
  `PlayerMoveC2SPacket.isOnGround`, `MinecraftClient.doAttack`, `GameRenderer.render`,
  `RenderTickCounter.Dynamic.beginRenderTick`, `EntityRenderDispatcher.render`,
  `AbstractBlock.AbstractBlockState.isOpaque`, and `Camera.getPos`. Each is isolated
  in its own mixin class and only that module is affected.
- Timer scales render tick only; it does not speed up the server tick.
- NameProtect covers rendered entity labels, not chat lines or the tab list.
- Scaffold supports tower and bridge placement; safe-walk is not implemented.
- `ItemStack.getMiningSpeedMultiplier`, `EntityAttributes.BLOCK_INTERACTION_RANGE`
  and `EntityAttributes.STEP_HEIGHT` are the 1.20.5+ names; older mappings differ.
