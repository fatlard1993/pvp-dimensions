# Extending PvP Dimensions

What another mod can bring to the arenas, from the least to the most. Everything here is server-side, and a mod that brings any of it still loads without PvP Dimensions.

| Brings | How | Needs code |
|---|---|---|
| Its mobs in a fight | named in a preset's `mob_levels` or `mob_goal_kind` | no |
| A demo of itself | `pvp-dimensions/demo.json` in its resources | no |
| A demo that reacts | `DemoHook`, under the `pvp-dimensions-demo` entrypoint | yes |
| A rule for any arena | `ArenaRule`, under `pvp-dimensions-rule` | yes |
| A whole game | `ArenaGame`, under `pvp-dimensions-game`, with a starting preset in its resources | yes |
| Ground to play on | a saved terrain folder in `pvp-dimensions/ground/<name>/` in its resources | no |
| Ground it shapes | `ArenaGround`, under `pvp-dimensions-ground` | yes |
| Its worldgen structures | nothing: any structure the server has can be chosen under "Villages and ruins" | no |
| Taking a player out | Pandorical's `visits().leave(player, OUTRANKED)` | yes |

Demos are in [Demos](demos.md) and the mod's DEVELOPMENT.md; the rest is here.

## Compiling against it

Compile against PvP Dimensions' jar `compileOnly`, list it under `suggests` rather than `depends`, and declare the class as an entrypoint. Fabric loads an entrypoint's class only for the mod that asks for it, so the class naming PvP Dimensions' types is never loaded where PvP Dimensions is not:

```json
"entrypoints": {
  "pvp-dimensions-game": ["com.example.mymod.MyGame"],
  "pvp-dimensions-rule": ["com.example.mymod.LowGravity"]
},
"suggests": { "pvp-dimensions-justfatlard": "*" }
```

An id is the declaring mod's own: `<mod id>:<name>`. One in another namespace, or declared twice, is left out, and the log says why.

## Rules

An `ArenaRule` is layered onto an arena whatever its game: a preset turns it on by id in its `rules` list, and the editor shows each rule on the server as a switch on the Game tab, with its `about` as the help. It hears the arena's moments, each with the arena's `GameRun`. PvP Dimensions brings one of its own the same way, **The floor is lava** (`justfatlard.pvp_dimensions.rules.FloorIsLava`), a short example to read:

| Method | When |
|---|---|
| `begin` | the fight begins: the ground is made and nobody is on it yet |
| `tick` | once a second while the arena is live |
| `joined` | a player is set down on the ground, as it begins or arriving after |
| `left` | a player is out, their own things already back |
| `useBlock` | a player right-clicks a block in the arena; anything but PASS answers the click, and since placing a block is this click, FAIL keeps one from being placed |
| `hit` | a player inside hits a mob, a player or any other entity, before it lands; anything but PASS answers it, and FAIL lands no blow |
| `protects` | whether a block is kept from being broken, by a player or by a blast |
| `died` | a player inside died, already counted, with who gets the kill or null |
| `respawned` | a player who died is back on the ground, set down and kitted out again |
| `mobDied` | a mob on the ground died, the arena's own or any other, with who gets the kill or null |
| `chat` | a player inside says something; true keeps it from being heard, a guess the others must not see |
| `end` | the arena is ending, by a win, by time or by its host |

### Settings of its own

A rule or game lists settings from `settings()`: a `Setting.Toggle`, `Setting.Number` or `Setting.Choice`, each with a key namespaced by the mod (`mymod:rise_every`), a label, a line of help and a default. The editor shows them on the Game tab while the rule is on or the game chosen, the chat menus and `/pvp preset set` offer them like any built-in setting, and the preset file keeps them under `settings`. In play, `run.toggle(setting)`, `run.number(setting)` and `run.choice(setting)` read this arena's value, the default where the preset says nothing.

Everything runs on the server thread. A rule or game that throws is logged and stepped over; the arena goes on.

## Games

An `ArenaGame` is a rule that is also what the arena is played for. It is offered under **Played for** in the editor beside capture the flag and the rest, and among the kinds of match under **From other mods**. Beyond a rule's moments it has:

- `about`: said to everyone inside as it begins.
- `status`: the player's line in the corner scoreboard, or above the hotbar for a Bedrock player.
- `hint`: what the player is to do now, in one short line of about sixty characters, kept under the status the whole time. Say what the game wants here, and leave a guide's dialog for players who click the guide: one that opens by itself is in the way of the game.
- `timeUp`: the time ran out with nobody having won. Crown somebody and say true, or say false to end with no clear winner.
- `home`: where this player starts and comes back to, beside their side's own piece of the game: a pen, a board, a lane. Asked as they are set down, join late and respawn; somewhere to stand is found near it. Null leaves it to the preset's spawn.
- `icon`, `name`: how the menus show it.
- `hidesNames`: true for a game where who's who is the point. Names over heads are hidden in its arenas whatever the preset says.

A preset plays it with `"goal": "game"` and `"game": "<its id>"`. On a server without the game's mod, the preset reads as lasting till time's up, and since its id names the mod, the preset list shows what it needs and keeps it from being started.

### Its starting preset

A new preset of the game starts from `pvp-dimensions/games/<name>.json` in the mod's resources, where `<name>` is the part of the id after the colon: a preset file like any other, `{"pvp_preset": 1, "preset": {...}}`, its goal the game. Without one, it starts from the defaults. The ground, size, game mode, kit and time are all said there.

### Playing alone, a level at a time

A game whose `levels()` is more than nought is also played alone, by anyone, whatever their tier: `/pvp play <id>`, or **Play** on the mod's page of the mod menu. It is made from the starting preset made safe the way a demo's is (alone, straight onto the ground, always leavable, nothing carried home) and takes one of the spaces the demos use. A player may start any level up to one past the last they have solved; `/pvp play <id> levels` lists them, and `/pvp play <id> <level>` starts one. The game goes from level to level in the one arena itself, and says each solved with `GameRun.solve`, which is kept with the player.

## What a game is built from

`GameRun` is one running arena, the same object for every call about it:

| | |
|---|---|
| `id`, `level`, `players`, `team` | which arena, its world, who is in it and on which side |
| `teams`, `teamName`, `start` | how many teams, what each is called, and the middle of each team's own ground: all known by `begin`, before anyone is set down, so a game builds each team's piece there |
| `center`, `at`, `width` | where its ground is: the middle at standing height, or a spot from the north-west corner |
| `alone`, `firstLevel` | whether it is a game played alone, and the level it started at |
| `data` | a compound saved with the arena, for whatever has to outlast a restart; rules and games share it, each to keys of its own |
| `tell`, `title` | said to everyone inside; a title across one player's screen |
| `secondsLeft` | the arena's clock, or -1 with no time limit; when it runs out the game hears `timeUp` |
| `watch` | a player set to watching for the rest of their time in the arena, as one out of lives is: for a late arrival the game won't seat mid-round |
| `keep` | a mob the game brings, kept on the ground: a monster the arena did not spawn or the game did not keep is taken away as it loads, so keep one before adding it |
| `winPlayer`, `winTeam`, `winTogether` | a win: the title, the prize and the pot, and a few seconds before the arena closes, as every built-in game wins |
| `end` | over, with no winner |
| `solved`, `solve` | how many levels of this game a player has solved, kept across visits |
| `guide` | someone to stand in the arena and talk: one of Pandorical's NPCs, drawn as a mob where given one |
| `place` | room on the ground for something it builds: the free square nearest where it asks, clear of every base, board, structure and other mod's piece, its land levelled and open water left as water, and put back between rounds; guarded, nobody breaks it, though a block a player puts down on it is theirs to break |
| `placed`, `release` | a piece found by its name; a piece taken up mid-round, its ground put back and its room free again, for something that moves |
| `toggle`, `number`, `choice` | this arena's value of one of its own settings |

A guide `say`s to one player at a time, on Pandorical's dialog with a button for each choice, or in chat with a button for each for a player without Pandorical's screens; either way the choice comes back to the game. It goes when the arena ends or the server stops, so a game that stands one keeps checking `here()` and stands a new one when it is gone.

`GameRun.of(player)` is the run of the arena a player is playing in, for a game's own listeners on events the arena does not pass on.

A game keeps what it knows between seconds by `run.id()`. What it keeps in memory is gone after a restart; the arena, its ground and `data` are not, so a game reads itself back from those the first time it is asked about a run it has not seen.

## Ground

Everything put on an arena's ground stands on a square of its own: the team bases, the flag bases, every board, the hill and the finish, the golf cups, the jail, the ways out, the wall down the middle, worldgen's structures, and any piece another mod's game asks for with `place`. A piece asks for the spot it would like and gets the nearest square nothing else holds, so two never stand one through the other, and between rounds each comes up with the ground under it put back.

A mod brings ground three ways:

- **Saved ground.** Stand in an arena, `/pvp terrain save <name>`, and copy the folder it writes (`<world>/pvp-dimensions/terrain/<name>/`) into the mod's resources as `pvp-dimensions/ground/<name>/`. Every server with the mod then offers it among the saved terrains as `<modid>-<name>`, and puts the newer copy in place when the mod updates. A game's starting preset names its own ground by the folder's name alone (`"source": "saved", "saved": "<name>"`).
- **Shaped ground.** An `ArenaGround` works on the ground once it is made, a slice a tick, before anyone is let in: chosen under "Shaped by" on the Arena tab. One that says `onNothing()` starts from an empty plot at the height flat ground stands.
- **Structures.** "Villages and ruins" lists every structure the server knows, other mods' included. Scattered, worldgen spaces them as it always does, which on a few chunks of ground is often none; placed, each one chosen stands on the ground once, whatever the biome. A preset names them by id or `#tag` in `structure_list`.

## The example

[Copper Golem Workers](https://github.com/fatlard1993/copper-golem-workers) brings *Golem puzzles*: eight rooms, each with a job a copper golem has to be programmed to do, and a foreman with hints. It is a game with levels, played alone or from a preset, and uses a guide, `data`, `solve`, `useBlock` to keep the player's hands off the job, and its own starting preset.
