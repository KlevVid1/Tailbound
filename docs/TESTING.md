# Tailbound 0.3.0 — Manual Testing Checklist

Test in a **separate copy of the 26.3 instance** with `tailbound-0.3.0.jar` and Fabric API `0.170.0+26.3`. Other mods can stay enabled to check compatibility.

## 1. Launch

- [ ] The game starts, Tailbound 0.3.0 appears in the mod list, and the log contains `Tailbound loaded: dragon first, humans beware of the bite.`
- [ ] The controls menu has a Tailbound category with bindings for `K` (menu) and `G` (interaction).

## 2. Species and appearance

- [ ] Create a world (or join an existing one): about a second after entering, the species selection screen opens automatically; `Esc` does not close it.
- [ ] Before choosing: `/tailbound info` reports that no species is selected, the paint bar is disabled, and part chips are inactive.
- [ ] Click a species card: its description and traits appear on the right, but nothing is confirmed until **Choose permanently** is pressed.
- [ ] Press **Choose permanently**: the species and its default parts and colors are applied, and the preview and in-world model update.
- [ ] Open `K` again: locked species cards are unavailable and the current species is marked as locked. `Esc` now closes the screen.
- [ ] `/tailbound set <other species>` is rejected and the species does not change.
- [ ] In LAN, a second player gets their own selection screen and their choice does not affect yours.
- [ ] Species accessories render over the player model; the dragon and fox leave the vanilla skin and skin layers visible, while the protogen's full-head visor covers the head and hair layers but not the body.
- [ ] The Tailbound screen shows species cards, live preview, part chips, description/trait panel, paint slots, and the 24-color palette.
- [ ] **Preview rotation:** LMB + drag rotates horizontally and tilts vertically; the mouse wheel changes zoom.
- [ ] **Move tool:** select each part and drag each axis arrow; the part moves only along that axis and the x/y/z hint updates.
- [ ] **Scale tool:** drag each axis handle; scale changes from 50% to 250% in 5% steps and the percentage hint updates.
- [ ] **Free move:** RMB + drag moves the selected part in X/Y; Ctrl + wheel moves it along Z.
- [ ] **Reset:** RMB on a part chip restores its default offset and scale.
- [ ] Toggle each part chip off and on: only that part disappears or returns, in both the preview and the world. Part chips are inactive for the human species.
- [ ] Paint each slot with palette swatches and with `/tailbound color`, and verify the model updates.
- [ ] At your GUI scale/resolution, no text overflows the description or trait panel.
- [ ] Offsets, scales, parts, and colors survive leaving and rejoining a world and sync to a second player.
- [ ] Traits described in-game match expected behavior for the selected species; appearance settings do not change the species or its traits.

## 3. Rendering and animation

- [ ] Head accessories follow head pitch and yaw; body accessories follow the body while sneaking, swimming, or riding.
- [ ] Animated parts move smoothly and respond to movement, turning, jumping, falling, and water without snapping between poses.
- [ ] Accessories remain stable in creative mode, spectator mode, and invisibility (hidden while invisible).
- [ ] With SkinLayers3D, NotEnoughAnimations, EMF/ETF, and similar mods enabled, parts do not disappear, jitter, or break the skin.

## 4. Gameplay traits

- [ ] For each species, compare its in-game trait list with observed behavior in normal play, including relevant edge cases.
- [ ] Trait effects match their in-game descriptions when armor, enchantments, status effects, or other modifiers are involved.
- [ ] Setting the traits toggle to `false` in `config/tailbound.json` and running `/tailbound reload` disables racial gameplay effects while keeping accessories and appearance.

## 5. Species interaction

- [ ] The `G` interaction works only when its requirements are met and respects its cooldown.
- [ ] It has no effect for a species without an interaction, and it cannot target invalid entities or players.
- [ ] Disabling the interaction in the config and running `/tailbound reload` prevents it from working.
- [ ] Messages about cooldowns, targets, and results are clear and localized.

## 6. LAN / multiplayer

- [ ] Open the world to LAN (or use `e4mc`) and join with a second client with the same mod.
- [ ] The second player sees your species, parts, colors, offsets, and scales; later changes sync without rejoining.
- [ ] Species interaction results and messages are delivered to both players.
- [ ] Rejoining restores species and appearance synchronization.

## 7. Config and edge cases

- [ ] Delete `config/tailbound.json`: it is recreated with default values on launch.
- [ ] Invalid command arguments produce clear errors and do not change data.
- [ ] An unknown species name is rejected by `/tailbound set`.
- [ ] Setting a part that the current species does not have is rejected.

## What to include in a bug report

- The checklist item, expected behavior, and actual behavior.
- Lines from `logs/latest.log` containing `tailbound`, `Mixin`, `Exception`, or `ERROR`.
- A screenshot (F2 or window capture) for visual issues.
