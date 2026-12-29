# Find a setting

Every setting a preset has, by the name its commands and its file use, with what it takes and what it starts as.

<div id="find"></div>

Change one with `/pvp preset set <preset> <setting> <value>`, or in [the editor](../../docs/presets.md), where each is under the tab it is listed in here. The tabs' own pages say how the settings play together: [Game](../../docs/preset-game.md), [Players](../../docs/preset-players.md), [Arena](../../docs/preset-arena.md), [Timeline](../../docs/preset-timeline.md), [Gear](../../docs/preset-gear.md).

- **Not every preset has every setting.** One that needs something else first says so under **Appears with**: the way to it that starts from a new preset. Set the other thing and it is there.
- **In a file**, most settings go by the same name; the ones that don't say so. Choices are written in quotes, and numbers, `true` and `false` without. [Your first preset](first-preset.md#the-smallest-whole-preset) has a file to start from.
- **An `N` in a name** is a row of a list, counted from 0: the first layer's block is `layer.0.block`.
- **Other mods add their own.** A game from another mod is written as `"goal": "game"` with that game's id under `game`, and has settings of its own that aren't listed here: the editor shows them, and `/pvp preset set` offers them. Where a mod adds ground of its own, the Arena tab has `shaper` too, to choose it by.
- **Items in a file** are lists of `{ "id": "minecraft:arrow", "count": 16 }`. The kits (`entry_kit`, `respawn_custom`, `horde_kit` and each loadout's own) say which slot each is in as well, as in [this one](first-preset.md#a-fuller-one).

## Game

<!-- SETTINGS: Game -->

## Players

<!-- SETTINGS: Players -->

## Arena

<!-- SETTINGS: Arena -->

## Timeline

<!-- SETTINGS: Timeline -->

## Gear

<!-- SETTINGS: Gear -->
