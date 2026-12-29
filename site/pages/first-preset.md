# Your first preset

A preset is a game with its settings: what wins it, who fights whom, what ground it is played on and what everybody carries. Start it as often as you like, and each start makes fresh ground. You need to be an [admin](server-owners.md#who-can-do-what) to make one.

## From the menu

Type `/pvp`, press **New**, and pick the kind of match nearest to what you want. It is saved as it is made, with settings that already work together, and opens in the editor: five tabs, each change kept as you make it. **Start it** at the bottom makes an arena from it and takes you in.

![The preset editor on its Arena tab, with a map of the arena from above and its first few settings under it](../pictures/editor.jpg)

Change one thing, start it, see what it did. The bottom of the **Game** tab has the whole match written out in sentences, which is the quickest way to see whether you made the game you meant.

## The same, typed

Everything in the editor is a command too. These make a deathmatch, set it to end at the fifth kill instead of the tenth, and start it:

```text
/pvp preset new kind DEATHMATCH
/pvp preset set deathmatch kill_target 5
/pvp start deathmatch
```

The preset's id comes from its name, in small letters. A second Deathmatch would be `deathmatch_2`.

[Every setting](settings.md) lists each one with the values it takes, for looking up the one you want.

## The smallest whole preset

A preset is also one file, and a file can be written by hand. This is all of one:

`first_to_five.json`:

```json
{
  "name": "First to five",
  "goal": "kills",
  "kill_target": 5
}
```

Save it in the server's `config/pvp-dimensions/presets/` folder and restart the server, which reads that folder only as it starts. The file's name is the preset's id:

```text
/pvp start first_to_five
```

Whatever a file leaves out keeps its default. So this one is a natural patch of plains 6 chunks across, everyone for themselves, with a stone sword, a bow, 16 arrows, some beef and leather armour each. There is a waiting room first, and the fight ends after 30 minutes if nobody has reached five kills. The host opens it with **Fight!** in the menu, or `/pvp begin`.

## A fuller one

Two teams in the Nether, three lives each, with a kit of its own:

`nether_duel.json`:

```json
{
  "name": "Nether duel",
  "icon": "minecraft:netherrack",
  "mode": "teams",
  "teams": 2,
  "spawn": "team",
  "lives": "player",
  "lives_count": 3,
  "last_side": true,
  "life": 15,
  "world": "nether",
  "biome": "minecraft:crimson_forest",
  "size": 5,
  "entry_kit": [
    { "slot": 0, "item": { "id": "minecraft:iron_axe", "count": 1 } },
    { "slot": 1, "item": { "id": "minecraft:cooked_porkchop", "count": 8 } },
    { "slot": 38, "item": { "id": "minecraft:iron_chestplate", "count": 1 } },
    { "slot": 39, "item": { "id": "minecraft:golden_helmet", "count": 1 } }
  ]
}
```

Slots 0 to 8 are the hotbar and 9 to 35 the rest of the pack. Boots go in 36, leggings in 37, a chestplate in 38 and a helmet in 39.

Two things to know when writing a file by hand:

- A misspelt setting is passed over without a word, and so is a choice the game does not know. Look at the preset in the editor once and you will see what it understood.
- Once a preset is changed in the game, its file is written again in full, every setting included, inside a wrapper that says which mods it needs. Both shapes are read.

For kits, prizes and chests, the editor is easier than the file: it takes the items out of your own hands. See [the Gear tab](../../docs/preset-gear.md).

## Sharing one

Copy the file to the other server's presets folder. A preset played on saved ground has a folder beside it ending in `.terrain`; copy that too. More in [where arenas are made, and preset files](../../docs/server.md#preset-files).
