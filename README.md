# Tailbound

A Fabric mod for Minecraft **26.3** that adds playable furry species with blocky accessories layered over the vanilla player model, an in-game appearance editor, and species-specific gameplay traits.

**Version 0.3.0** includes the Dragon, the Fox, and the Protogen alongside the default human species. More species are planned. Each species has its own traits, which are shown in-game in the Tailbound screen.

## Installation

1. Copy the `26.3` instance in PrismLauncher (keep your main world untouched).
2. In the copy, open the `minecraft/mods` folder:
   - put `tailbound-0.3.0.jar` there (download it from the Releases page or build it from source);
   - make sure `fabric-api` **0.170.0+26.3** is installed.
3. Launch the instance. **Tailbound 0.3.0** should appear in the mod list.

Requirements: Minecraft 26.3, Fabric Loader 0.20.1+, Fabric API 0.170.0+26.3, and Java 25.

Cloth Config, ModMenu, EMF, SkinLayers3D, and CreativeCore are optional. The mod was tested alongside them for compatibility.

## Species selection

- A species is chosen **once, on first joining a world** (not when creating the world). About a second after loading, the selection screen opens automatically and cannot be dismissed with `Esc` until a species is confirmed.
- Clicking a card shows its description and traits. The **Choose permanently** button sends the selection to the server. The server accepts a species change only for a player who has not chosen one yet; after that, the choice is locked.
- `/tailbound set <species>` only works while no species is chosen. After that it reports that the species is already locked.
- Appearance remains editable after selection: parts, offsets, scales, and colors. Use `K` to open the editor. A future mechanic may allow changing species later.
- Chosen species and appearance are stored in player data and synced in LAN.

## Tailbound screen (`K`)

- **Species list:** selectable cards with a description and trait list; locked species cards are shown as unavailable. The lower **Coming soon** block lists species planned for later.
- **Live preview:** a rotating 3D preview of your character with part chips for the selected species (for example Horns, Snout, Tail, and Wings for the dragon; Ears, Snout, and Tail for the fox; Visor and Tail for the protogen). The human species has no parts.
  - **LMB + drag** on empty preview space rotates the model; **mouse wheel** zooms from 0.5x to 2.2x.
  - **Move tool:** shows colored X (red), Y (green), and Z (blue) arrows on the selected part. Drag an arrow to move the part along that axis.
  - **Scale tool:** replaces arrows with X/Y/Z square handles. Drag a handle to scale the part along that axis from 50% to 250% in 5% steps.
  - **LMB on a part chip** toggles the part and selects it (the active chip has a golden outline).
  - **RMB + drag** on the preview moves the selected part freely in the X/Y plane; **Ctrl + wheel** moves it along Z.
  - **RMB on a part chip** resets that part's offset and scale.
  - Offsets and scales are stored per player and synced with the rest of the appearance. Current values are shown in a hint above the preview.
- **Description panel:** shows the selected species' description and traits, with green `+` markers for benefits and red `−` markers for drawbacks. A note reminds that racial traits apply on top of armor.
- **Paint bar:** colour slots labelled for the current species (three for the dragon, fox, and human; four for the protogen: Fur, Light fur, Plating, and Glow) and a palette of 24 swatches. Pick a slot, then click a swatch to recolor that part immediately. Exact colors can still be set with `/tailbound color <slot> RRGGBB`.

## Controls

| Key | Action |
|---|---|
| `K` | Open the Tailbound screen |
| `G` | Use your species' context interaction |

Commands do not require operator permissions:

```
/tailbound set dragon
/tailbound set fox
/tailbound set protogen
/tailbound set human
/tailbound part horns|snout|tail|wings|ears|visor true|false
/tailbound color primary|secondary|accent|glow RRGGBB
/tailbound info
/tailbound reload
```

## Configuration

A configuration file is created at `config/tailbound.json` on first launch. After editing it, run `/tailbound reload` to apply changes without restarting the game.

## Building from source

JDK 25 is required.

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk
./gradlew build          # build/libs/tailbound-0.3.0.jar
./gradlew runClient      # launch the development client
./gradlew runServer      # launch the development server (create run/eula.txt with eula=true)
```

The model sources are `model/dragon.bbmodel`, `model/fox.bbmodel`, and `model/protogen.bbmodel` (Blockbench projects; the protogen's pyramidal visor panels were modeled in Blender — see `model/protogen_visor.blend` — and exported into the Blockbench project as rotated panel groups), converted by `tools/bbmodel_to_geometry.py` into the files under `src/client/resources/assets/tailbound/geometry/`.

## Project structure

```
src/main/java/dev/tailbound/          species, player data, networking, traits, commands, config, mixins
src/client/java/dev/tailbound/client/ render layer, textures, screen, keybinds, render-state mixin
src/*/resources/                      fabric.mod.json, translations, damage datapack, geometry, icon
model/*.bbmodel                       Blockbench model sources
tools/bbmodel_to_geometry.py          model converter
docs/TESTING.md                       manual testing checklist
```

## Credits and AI disclosure

- Idea, species/trait requirements, balance, and testing: **KlevVid1**.
- Code, models, texts, and documentation were created together with the AI agent **OpenCode (DeepSeek V4.1 Flash)** under the author's direction. The dragon model was built in Blockbench 5.2.4 via Minecraft-Blockbench-MCP; the fox and protogen models are stored as Blockbench projects as well.
- No third-party models, textures, or sounds were used; all assets are original.
- License: CC0-1.0 (see `LICENSE`).
