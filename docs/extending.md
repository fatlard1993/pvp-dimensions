# Extending PvP Dimensions

What another mod can bring to the arenas, from the least to the most. Everything here is server-side, and a mod that brings any of it still loads without PvP Dimensions.

| Brings | How | Needs code |
|---|---|---|
| Its mobs in a fight | named in a preset's `mob_levels` or `mob_goal_kind` | no |
| A demo of itself | `pvp-dimensions/demo.json` in its resources | no |
| A demo that reacts | `DemoHook`, under the `pvp-dimensions-demo` entrypoint | yes |
| A rule for any arena | `ArenaRule`, under `pvp-dimensions-rule` | yes |
| A whole game | `ArenaGame`, under `pvp-dimensions-game`, with a starting preset in its resources | yes |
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

An `ArenaRule` is layered onto an arena whatever its game: a preset turns it on by id in its `rules` list, and the editor shows each rule on the server as a switch on the Game tab, with its `about` as the help. It hears the arena's moments, each with the arena's `GameRun`:

| Method | When |
|---|---|
| `begin` | the fight begins: the ground is made and nobody is on it yet |
| `tick` | once a second while the arena is live |
| `joined` | a player is set down on the ground, as it begins or arriving after |
| `left` | a player is out, their own things already back |
| `useBlock` | a player right-clicks a block in the arena; anything but PASS answers the click |
| `protects` | whether a block is kept from being broken, by a player or by a blast |
| `end` | the arena is ending, by a win, by time or by its host |

Everything runs on the server thread. A rule or game that throws is logged and stepped over; the arena goes on.

## Games

An `ArenaGame` is a rule that is also what the arena is played for. It is offered under **Played for** in the editor beside capture the flag and the rest, and among the kinds of match under **From other mods**. Beyond a rule's moments it has:

- `about`: said to everyone inside as it begins.
- `status`: the player's line in the corner scoreboard, or above the hotbar without Pandorical.
- `timeUp`: the time ran out with nobody having won. Crown somebody and say true, or say false to end with no clear winner.
- `icon`, `name`: how the menus show it.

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
| `center`, `at`, `width` | where its ground is: the middle at standing height, or a spot from the north-west corner |
| `alone`, `firstLevel` | whether it is a game played alone, and the level it started at |
| `data` | a compound saved with the arena, for whatever has to outlast a restart; rules and games share it, each to keys of its own |
| `tell` | said to everyone inside |
| `winPlayer`, `winTeam`, `winTogether` | a win: the title, the prize and the pot, and a few seconds before the arena closes, as every built-in game wins |
| `end` | over, with no winner |
| `solved`, `solve` | how many levels of this game a player has solved, kept across visits |
| `guide` | someone to stand in the arena and talk: one of Pandorical's NPCs, drawn as a mob where given one |

A guide `say`s to one player at a time, on Pandorical's dialog with a button for each choice, or in chat with a button for each for a player without Pandorical's screens; either way the choice comes back to the game. It goes when the arena ends or the server stops, so a game that stands one keeps checking `here()` and stands a new one when it is gone.

A game keeps what it knows between seconds by `run.id()`. What it keeps in memory is gone after a restart; the arena, its ground and `data` are not, so a game reads itself back from those the first time it is asked about a run it has not seen.

## The example

[Copper Golem Workers](https://github.com/fatlard1993/copper-golem-workers) brings *Golem puzzles*: eight rooms, each with a job a copper golem has to be programmed to do, and a foreman with hints. It is a game with levels, played alone or from a preset, and uses a guide, `data`, `solve`, `useBlock` to keep the player's hands off the job, and its own starting preset.
