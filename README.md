![UI Preview](images/ui1.4.jpg)

# OyVey 1.4

OyVey is a Fabric client for Minecraft 1.21.11 with ports from Meteor Client and its add-ons and a configurable enabled-module list.

## What's new in 1.4

- Added **ElytraFly** to **Movement**, ported from Meteor Client with four modes: **Vanilla** (default), **Packet**, **Pitch40**, and **Bounce**.
- Right-click **ElytraFly** to find all 35 original settings under **General**, **Inventory**, and **Autopilot**. Scroll to reach the lower settings.

## What's new in 1.3

- **SpearAura (Combat):** Right-click the module to configure Swap, Lunge Boost, Reach, One Shot, Cooldown, Velocity, and Range Preview. Each feature can be toggled independently.
- **SpearStatus (HUD):** Shows attack charge, current range, and Lunge enchantment level. Enable and position it in the HUD Editor.
- **Scaffold:** Uses the block in your main hand first if it passes the block filter and placement checks. Switch to another valid block to build with it immediately. With a sword or other non-block item in your main hand, Scaffold keeps its existing offhand and hotbar fallback, respecting **AutoSwitch**.
- **One Shot:** Supports a minimum attack-damage value or a damage multiplier. It uses Spear Tech's attack-damage attribute hook for the local player in singleplayer and multiplayer. On remote servers, the server still determines the damage dealt.
- **Watermark:** Defaults to `OyVey Keplerqq 1.3`. The **Text** setting changes the `OyVey` part; `Keplerqq` stays visible.

## Modules

| Category | Module | Description |
| --- | --- | --- |
| Misc | AntiVanish | Reports when someone disappears from the visible player list without a standard leave message. This is a local observation, not proof that the player used vanish. |
| Player | AutoExtinguish | Puts out nearby fires and can optionally place and recover water to extinguish the player. |
| Misc | AutoSign | Fills normal and hanging signs with editable templates. Supports separate front and rear text, optional placement and nearby-sign editing, and automatic dye or glow ink. Rear editing still requires access to the other side of the sign. |
| Misc | AutoWither | Assembles a wither from soul sand or soul soil and wither skeleton skulls, with configurable placement delays and a build preview. |
| Render | NewChunks | Highlights potentially new chunks based on observed fluid flow. Can show chunks with pre-existing flow or ordinary block updates separately and play an optional alert. Markers are estimates and are kept in memory for the current world. |
| Player | Scaffold | Places blocks below the player with optional tower movement, hotbar swapping, a block filter and placement highlights. Enter comma-separated block IDs in `Blocks` to use the whitelist or blacklist. |
| Misc | TreeAura | Plants nearby saplings and applies bone meal, with separate delays and nearest/farthest targeting. |
| Player | Velocity | Replaces the old implementation with separate horizontal and vertical controls for knockback, explosions and fluid currents, plus settings for entity collisions, block push, sinking and fishing pulls. |

### ArrayList HUD

Open **HUD Editor** and enable **ArrayList** in the **Hud** panel. Drag the list to move it. Right-click the list itself to open its settings in the editor. Use **Alignment** to align text left or right, **Order** to sort by displayed name width, and **Background** to switch between shaded rows and text only. A module only appears while it is enabled and its **Drawn** setting is on.

### Building

Use Java 21 and run `.\gradlew-safe.bat remapJar` on Windows. The installable mod is `build/libs/oyvey-1.4.jar`.

## Credits

- Base client: [OyVey Ported](https://github.com/mioclient/oyvey-ported).
- Velocity, Scaffold, and ElytraFly: [Meteor Client](https://github.com/MeteorDevelopment/meteor-client), copyright Meteor Development. ElytraFly's Bounce mode is based on [Elytra Recast](https://github.com/InLieuOfLuna/elytra-recast) by Luna.
- AntiVanish, AutoExtinguish, AutoWither and TreeAura: [Meteor Rejects](https://github.com/AntiCope/meteor-rejects).
- AutoSign and NewChunks: [Trouser Streak](https://github.com/etianl/Trouser-Streak), with upstream work from [Meteor Tweaks](https://github.com/Declipsonator/Meteor-Tweaks) (AutoSign, copyright 2022 Meteor Tweaks) and [BleachHack](https://github.com/BleachDrinker420/BleachHack) (NewChunks).
- SpearAura and SpearStatus: [Spear Tech](Spear/README.md).
- Module porting and integration: keplerqq.
