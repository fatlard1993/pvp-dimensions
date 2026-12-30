# PvP Dimensions - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients
need only Pandorical, and only for the menus. Version targets live in `gradle.properties`
(Minecraft, loader, Fabric API) and `fabric.mod.json` (Java). Pinata is optional: the build
compiles against the sibling checkout's jar, so build `../pinata` first.

## Building

`./gradlew build` leaves the jar in `build/libs`. Pandorical is a subproject pointed at
`../pandorical`, so a change there is compiled straight into this build with nothing published in
between; Pinata is optional and compiled against `../pinata/build/libs`, so build that first (or
`mc-build pinata`) or the build stops and says so. Nothing but this mod's own jar is bundled.

## How an arena is made

The three arena dimensions are ordinary datapack dimensions (`data/pvp-dimensions-justfatlard/dimension`),
made when the world loads, like Amethyst Door's pocket. An arena is a plot in one of them. Its
`Footprint` is published to `Footprints` before any of its chunks is asked for; `ArenaGenerator`
asks `Footprints` for every chunk, builds vanilla noise terrain (or flat layers, or nothing for a
saved terrain to be pasted into) where there is a footprint, and leaves every other chunk empty.
`ArenaBiomes` answers every position in a footprint with the arena's one biome.

`NoiseBasedChunkGenerator` is final, and the game only builds a proper noise state for a
generator of exactly that class, so `ArenaGenerator` wraps one and keeps its own `RandomState`,
made in `createState` from the level's seed, passing it in place of the blank one it is handed.

## Key Files

| File | Responsibility |
|------|---------------|
| `PvpDimensions.java` | Entry point: codecs, events, commands, the ender chest rule |
| `PandoricalVersion.java` | Whether the running Pandorical has a feature newer than the oldest this loads with |
| `Access.java` | Admin and user tiers: ops, granted players, permission nodes |
| `preset/Preset.java` | Every setting, as plain fields |
| `preset/Fields.java`, `preset/Field.java` | The settings' names, labels, limits, tab and when each shows; the menus and commands both read these |
| `preset/Summary.java` | A preset written out as sentences, and every place the game plays a setting differently from how it reads |
| `preset/Pictures.java` | The editor's arena map and match clock, drawn from a preset |
| `preset/Kinds.java` | The kinds of match a new preset starts from, in families |
| `preset/Presets.java` | Presets on disk, one JSON file each, items through the game's codec |
| `preset/Kit.java`, `preset/ItemList.java` | Item lists laid out by slot, and plain |
| `world/ArenaGenerator.java`, `world/ArenaBiomes.java` | Ground only inside arenas |
| `world/Shaper.java`, `world/Terrain.java` | Depth, material, bedrock, divisions, applied while a chunk generates |
| `world/Maze.java` | A maze carved from the middle, square or in rings, as the walls on flat ground a column at a time |
| `world/Divisions.java` | How walls cut a square up, grid or pie slices of equal ground, for the arena and the editor's map alike |
| `world/SavedTerrains.java` | Saving an arena block for block, a chunk a file, and pasting it back |
| `arena/Arenas.java` | Starting, generating, the waiting room, going live, the tick, ending |
| `arena/Travel.java` | Every way in and out: stash, kit, team, game mode, home |
| `arena/Landing.java` | Setting a player down safely at home, and catching a fall out of the world just after |
| `arena/Visit.java` | The player attachment that holds home and the stashed Pandorical `Pack` |
| `arena/Combat.java` | PvP rules, kills and their rewards, respawning inside |
| `arena/Portals.java`, `arena/Gateways.java` | Lit frames in the world, exit portals inside; what may cross an arena edge, and pets home when one ends |
| `arena/PortalViews.java` | What an exit shows through immersive portals; its own class, loaded only beside Pandorical 15.24.1 or newer |
| `arena/Borders.java` | Each arena's edge as a per-player world border, and the server's own check of it |
| `arena/Lobby.java`, `arena/Teams.java`, `arena/Spawns.java` | Waiting room, scoreboard teams, where people are put down |
| `arena/Goals.java` | What an arena is won by: kills and lives, mob hunts, capture the flag, colour takeover, base destruction; the win |
| `arena/Mobs.java`, `preset/MobKinds.java` | The arena's own hostile mobs, and the game's kept out; the kinds made from the game's own (babies, riders, angry neutrals, the giant) |
| `arena/TeamBases.java`, `arena/Builds.java` | Each team's building, in four styles: the world's materials in the team's colour, ground levelled under it |
| `arena/Markers.java`, `arena/Hill.java`, `arena/Race.java` | The beacon pad a goal is played on; king of the hill; the race and its start ring |
| `arena/Crossing.java`, `arena/CrossingLanes.java`, `arena/CrossingCart.java` | A race across rails: laying the course, hits, dispensers; the lanes and their timetable, with no world in them; a minecart that keeps to it and is never saved |
| `arena/Balls.java`, `mixin/SulfurCubeMixin.java` | The sulfur cube balls the ball games are played with: finding them, who touched each last, fetching one back, who may hit which, and the balls knocking into each other every tick |
| `arena/Soccer.java`, `arena/KeepAway.java`, `arena/HotPotato.java`, `arena/Golf.java`, `arena/Pool.java`, `arena/Battleship.java`, `arena/GuessWho.java`, `arena/Dodgeball.java`, `arena/Bowling.java` | The ball games: goals as nets or lines, one ball or several; the ball held; the fuse; the course; the table and its turns; the hidden fleets and the boards fired from; the galleries of suspects, their levers and the accusation; a ball as a hit; the lanes, the pins and the score sheet |
| `arena/ConnectFour.java`, `arena/Mastermind.java`, `arena/Memory.java`, `arena/Minesweeper.java`, `arena/Turns.java`, `arena/Boards.java` | The board games played by right-clicking blocks: the frame and four in a row; the code boards and their pegs; the cards; the minefields and the numbers lying on them; whose turn it is, shared by every game taken in turns; where a board goes and its signs |
| `arena/Spies.java`, `arena/Asks.java` | The odd one out: the cards, the seats, a name put up and backed, the scramble; Asks is the tray or chat question for a name, and for an invitation |
| `arena/Hits.java` | Landing hits: a blow counted, not its harm |
| `arena/Rounds.java` | Best of several: wiping a round, the series score, a takeover's paint taken up |
| `arena/CopsRobbers.java` | Cops and robbers: the cops a third of the players, the jail and springing it, the vault, the hideout and the gold kept in play |
| `arena/Chase.java`, `arena/Blackout.java` | Tag's three ways and hide and seek: turns, who is it, catching and thawing, coming and going mid-turn, the points and what each role wears; the box seekers count in |
| `arena/Banks.java`, `arena/TeamChests.java` | Banking's scores; who may open a team's chest, lockpicks and all |
| `arena/Fees.java` | What it costs to join, the pot, and handing it out or back |
| `arena/Horde.java` | The fallen as zombies on the mobs' side |
| `arena/Weather.java`, `arena/Fog.java` | Each arena's own weather, told to its players; fog by how far the server lets a client draw |
| `integration/ChestUtils.java`, `integration/LootEnder.java`, `integration/DeadHeads.java`, `integration/SpawnLock.java` | Painted team chests and no locking in arenas; picking a team's chest; each arena's head lock time; nobody held at the spawn let into an arena or demo. By reflection |
| `arena/Scoreboard.java`, `ui/GameHud.java` | The fight as a few lines for one player; drawn in the corner with Pandorical's HUD |
| `arena/Loadouts.java`, `ui/PickScreen.java` | Kits to pick from, caps, swapping just after a spawn; the screen for a loadout and a late joiner's team |
| `arena/GoalCompass.java` | A compass pointed at the goal, into Map++'s slot where it can go |
| `arena/Curtain.java` | Division walls coming down from the top, a layer a tick |
| `arena/ModeChanges.java` | The game mode switching partway through |
| `arena/Powers.java` | Custom's flight and endless blocks, given on top of survival |
| `arena/Traps.java` | Who put each block down, for crediting a trap's kill |
| `arena/Moments.java` | The moments worth a cheer: kill bursts, long shots, assists, avenging, captures, the hill, waves, big game, surviving |
| `preset/Needs.java` | The mods a preset names beyond the game, and whether this server has them; sharing is copying the file |
| `arena/EntityCap.java`, `integration/BetterCompanions.java` | How many animals, boats and carts an arena holds: counted as they load and unload, turned away as they are added, and cleared on request; whose a companion is |
| `arena/GiantSmash.java` | The giant's one attack: a marked spot, cracking, then the smash that breaks it |
| `arena/ZombieBreaks.java` | A stuck zombie banging through what's in its way, doors and trapdoors first, where the preset allows |
| `arena/Waves.java` | Mobs in waves: sending each, counting what is left, what comes after the last |
| `preset/Loot.java` | The templates behind each item list's random fill |
| `arena/Pinatas.java`, `arena/PinataHook.java` | Pinatas, the hook loaded only when Pinata is |
| `arena/ArenaKeeper.java` | The arena realm and visit keeper, told to Pandorical: its guard, the way out other mods ask for |
| `arena/DeathCompasses.java` | Dead Heads' compasses taken back where a preset turns them off |
| `ui/MainScreen.java`, `ui/KindScreen.java`, `ui/EditorScreen.java` | The Pandorical menus: what is running and what to start, where a new preset comes from, and a preset a tab at a time |
| `ui/ChatMenus.java` | The same, as clickable chat |
| `ui/ItemSessions.java` | Editing an item list by holding it |
| `command/PvpCommands.java` | `/pvp` |
| `onboarding/Demos.java` | Demos played as one-player arenas: making a copy, going from one to the next, asking players, calling hooks |
| `onboarding/DemoFiles.java`, `onboarding/Demo.java` | Every mod's demo read out of its jar, its ground installed, its preset made safe |
| `onboarding/Progress.java` | The player attachment: demos offered, stepped into, finished |
| `api/DemoHook.java`, `api/DemoRun.java` | What another mod compiles against for a scripted demo |
| `api/ArenaRule.java`, `api/ArenaGame.java`, `api/GameRun.java` | What another mod compiles against for a rule, a whole game, and the arena each is handed |
| `arena/Games.java` | Other mods' games and rules: found, offered, called at the arena's moments beside the built-in goals, played alone a level at a time; each running one's `GameRun` and its guides |
| `arena/Levels.java` | The player attachment: levels solved of each game |
| `api/Leaving.java` | Shim: another mod taking a player out of their arena the way `/pvp leave` does |
| `ui/DemoScreen.java` | The demo list |
| `mixin/PortalProcessorMixin.java` | Gates lead in, exits lead home, nothing else in a sealed arena leads anywhere, whichever mod answers for the portal |
| `mixin/PortalForcerMixin.java` | Nether trips never come out in a lit gate |
| `mixin/ServerPlayerMixin.java` | Respawning inside; the arena's own PvP rule, and the horde's |
| `mixin/PlayerListMixin.java` | The arena's border sent after the dimension's |
| `mixin/EntityMixin.java` | No pet or mob carried across a kept-apart arena's edge, or from one arena plot to another |
| `mixin/NaturalSpawnerMixin.java` | No hostile mob spawns by darkness in an arena, and nothing at all in a full one |
| `mixin/ServerLevelMixin.java`, `mixin/LevelMixin.java` | No world weather in arena worlds; rain there falls by each arena's own. Nothing newly made is added to a full arena |
| `mixin/SpawnEggItemMixin.java`, `mixin/BucketItemMixin.java`, `mixin/BoatItemMixin.java`, `mixin/MinecartItemMixin.java`, `mixin/DispenserBlockMixin.java`, `mixin/AnimalMixin.java`, `mixin/CarvedPumpkinBlockMixin.java`, `mixin/WitherSkullBlockMixin.java` | A full arena refusing before anything is used up, and saying why |
| `mixin/SummonCommandMixin.java`, `mixin/MobMixin.java` | What a full arena never refuses: a command's, and one creature turning into another |
| `mixin/ItemEntityMixin.java` | The horde picks nothing up |
| `mixin/ServerExplosionMixin.java` | Blasts leave standing what may not be broken |
| `mixin/BlockItemMixin.java`, `mixin/PrimedTntAccessor.java` | Remembering who placed a block, and not using up custom's endless blocks; lighting TNT in its placer's name |
| `mixin/MobMixin.java`, `mixin/MobAccessor.java` | The arena's mobs never target each other; a giant given the goals the game leaves it without |

## Adding a demo to a mod

A demo is an arena preset the mod ships in its own resources, found by PvP Dimensions in every
loaded jar at startup; the mod needs no code and no dependency for one.

1. On a dev server with the mod and PvP Dimensions, start an arena, build the level on its ground
   with the mod's blocks, and `/pvp terrain save <name>`. Skip this for a demo on generated ground.
2. Make a preset that plays on it (Ground: saved): the kit, the goal, the time. Any goal works; a
   goal is how a demo with a finish is finished.
3. Copy `config/pvp-dimensions/presets/<id>.json` to `src/main/resources/pvp-dimensions/demo.json`
   and, for saved ground, the `<id>.terrain` folder beside it to `pvp-dimensions/demo.terrain`.
4. Add a `demo` block to the top of the file: `name` and `icon` for the list (the mod's name and the
   preset's icon otherwise), `about`, a line or two said on arrival, and `"finish": true` if the
   demo should only count as played once its goal is won or its hook finishes it.
5. Optionally, a `guide` block inside it, for who meets the player, one of Pandorical's NPCs: `name`,
   and for the look `disguise` (a mob it is drawn as, `minecraft:pillager`), or `slim`, `model` and
   `texture` (a Pandorical entity model) and `scale`, with a 64x64 skin beside the file as
   `pvp-dimensions/demo-guide.png`. The disguise wins over a model, and the skin is what players
   without Pandorical see. The guide explains the demo from
   `about` on Pandorical's dialog and hands the kit over itself (`integration/Guides`). Without the
   block a demo still gets a guide, called after the mod, in an NPC's default look.

A demo can bring the mod's own creatures, or animals: name them in the preset's `mob_levels` (with
`"mob_default": "off"` for only them), and a `mob_goal_kind` may name one too. Ones the editor does not
offer are left to behave as themselves rather than made angry at the player, and a water creature is
put in water. Monsters the arena did not spawn itself, from a spawner, an egg or the mod's own doing,
are kept in a demo, though an ordinary arena sends them away.

Whatever the preset says, a demo is played alone, with no waiting room, always leavable by command,
with the player's pack put aside and nothing let out: rewards, prizes and fees are cleared. Its ground
is installed among the world's saved terrains as `demo-<mod id>` and replaced whenever the mod's
version changes. `src/main/resources/pvp-dimensions/demo.json` here is a working example on
generated ground.

For a demo that has to react, a sign that changes or a finish no goal describes, implement
`api/DemoHook` and declare it as the `pvp-dimensions-demo` entrypoint, compiling against this jar
`compileOnly` and listing PvP Dimensions under `suggests`. It hears `arrived`, `tick` once a second
and `left`, each with a `DemoRun`: the player, the level, `at(east, y, south)` for a spot measured
the way the ground was built, and `finish()`.

## Games and rules from another mod

`docs/extending.md` is the reference. Built-in goals are dispatched by `Preset.Goal` in `Goals`, and
`Goal.GAME` hands each of those moments to `Games`, which calls the game the preset names and every rule
it turns on. A game played alone rides the demos' path (`Demos.playAlone`): `Arena.solo` is the game's id
where for a demo it is the mod's, which is what keeps it off the arena list and in the demo spaces.

## Taking a player out from another mod

The arena dimensions are one Pandorical realm (`arena/ArenaKeeper`: `HOLDS_PACK`, `DOORS_ONLY`,
`EPHEMERAL`), and a visit is held by its keeper. A mod whose reason outranks a game (Learning Blocks'
learning time) asks `PandoricalApi.visits().leave(player, VisitApi.Reason.OUTRANKED)`, which runs the
keeper's `leave`: the whole of `/pvp leave`, leave command or not, the player's own things (pointer,
crafting grid and added slots included), experience, game mode and team back, prizes and fees settled,
the early exit counted, and the player set down where they stood before going in. It says nothing to
the player. `api/Leaving` (`inArena`, `takeOut`) is kept as a thin shim over the same, for builds that
reach it by reflection.

Pandorical's crossing guard keeps the edge: no teleport crosses into or out of arena ground except this
mod's own doors (`Travel.door`, inside `visits().throughDoor`). The keeper's `refuseTeleport` answers
only for coming in uninvited (`Travel.refuseEntry`); `mayCross` lets in a player whose visit is for
that arena (a lit gate's trip), an admin, and lets out someone on ground with no visit.
A teleport out is offered to the player as leaving (Pandorical's leave dialog) where the keeper's
`mayLeave(player, PLAYER)` (`Travel.mayLeaveByChoice`: the preset has a leave command or an exit
portal) lets them go, and refused where it does not. Another mod's world that
holds the player's things is `realms().has(level, HOLDS_PACK)`, not a list of namespaces.

## Testing

`./gradlew runServer` starts a dev server with `-Dpvpdimensions.debug=true`, which adds
`/pvp debug <arena>`: the arena drawn from above and from the side to `run/pvp-debug/`, for
checking terrain without a client. `./gradlew runTestClient` starts a client that joins the dev
server by itself as Tester, `./gradlew runSecondClient` a second as Tester2, for what takes
two: teams, the horde, a race, and `./gradlew runThirdClient` a third as Tester3, for what takes
three: an assist, a teammate avenged. Start them after the server, from an up-to-date build: a
build while the server runs replaces jars it is still reading classes from.

`./gradlew runClientGameTest` runs the client gametests in `src/gametest`, listed in its
`fabric.mod.json`: the ball and board games played through, the demos, saved ground, going home. The
setup is Pandorical's shared `gametest.gradle`.

Each table game's test leaves a frame of its board in the run folder (`Tables.shoot`). Eight of
them, guess who, connect four, minesweeper, memory, bowling's pins, cops and robbers' jail, tag
and hide and seek, are also the pictures on the games page (`Tables.picture`), and the README's
`arena` is Showcase's. `-Ppictures -Ptest.level=full` writes them to `screenshots/` with no HUD,
hand or toasts.

`site/shots/take [group...]` retakes any of them in a copy of the checkout, cuts them and puts them
where the docs name them; the crops are in it.

## The docs site

https://fatlard1993.github.io/pvp-dimensions/ is this README, `docs/` and `site/pages`, built by
`.github/workflows/site.yml`. Its packages stay in `site/`, away from the mod's build: `bun install`,
`bun run build` and `bun test` there. `docs/` goes in the jar and is shown in the game, so a page
only the site needs goes in `site/pages`, and its pictures in `site/pictures`.

`site/settings.json`, which its page of every setting is made from, is written by the running mod
(`SiteFacts`). After adding or changing a setting, write it again with `site/shots/take facts`; the
site's tests fail on a setting it does not have. The same run takes the presets and commands off
`site/pages/first-preset.md` and plays them as they are written.

## Art

`generate_icon.py` cuts the icon out of the vanilla jar: two swords crossed in front of a lit
frame. Deterministic; re-run it after a Minecraft version bump.
