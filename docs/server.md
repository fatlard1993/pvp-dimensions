# Where arenas are made, and preset files

### Where arenas are made

Every arena is a plot in one of three dimensions made for them, an overworld, a nether and an end, a couple of thousand blocks from the next. Outside every arena those dimensions generate nothing at all. A finished arena's plot is deleted the next time the server starts. Saved terrain is kept with the world, in `pvp-dimensions/terrain/`.

### Preset files

Presets live in `config/pvp-dimensions/presets/`, one file each. A preset's file names its mood in `mood` (`tense`, or another mod's `mymod:eerie`), and can name any mod's sounds in `ambience_play` and `ambience_mute`; they show among the pictures to be clicked away.

**Sharing a game with another server**: copy the file. Every preset is one file in `config/pvp-dimensions/presets/`, and that file is already the shareable one: it carries the mods its game needs on the front: every item, block, mob, biome and enchantment it names that isn't the game's own, and Pinata if it has pinatas. A preset on saved ground keeps the ground in a folder beside it, and copying the pair brings the map too. Drop a file into the other server's presets folder and it is in the list from that server's next start, with nothing to import and no command to run; take one out and it is gone from it. The folder is read at startup and not watched after. A preset naming a mod the server hasn't got is listed in red saying which, and won't start: a kit or a prize missing its modded half would be a different game.
