# PvP Dimensions

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/pvp-dimensions"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Arenas on demand. Pick a preset from a menu and a fresh piece of ground is made for the fight, floating alone in a dimension made for arenas, with a border round it. Everyone is invited with a button in chat, the empty obsidian frame beside you lights up as a way in, and when the time runs out everybody is sent back to where they came from.

![A square piece of grassy hillside floating alone in an empty sky, cut off clean below the stone, with a lit obsidian portal standing on top](screenshots/arena.jpg)

## The games

Every preset is one of these, in families: *everyone for themselves* (**Deathmatch**, **Last stand**, **King of the hill**, **Race**, **Tag**, **Hide and seek**, **Golf**, **Sky islands** and more), *side against side* (**Team battle**, **Capture the flag**, **Soccer**, **Pool**, **Battleship**, **Cops and robbers**, **Island wars** and many more), *together against the mobs* (**Hunt**, **Big game**, **Hold the line**, **Infection**), and *the rest* (**Pinata party**, **Castaways**, **One chunk**, **Build**, **Blank**). Each starts with the settings that make that game work together, and all of it stays editable. Other mods can bring games and rules of their own, which take their place beside these: Copper Golem Workers' **Golem puzzles**, for one, played alone a level at a time with `/pvp play`.

## Starting one

`/pvp` opens the menu. It shows the arena you are in, the arenas running (with **Join** and, for their host, **End**), and a tile for every preset you may start. Pick a tile and choose:

- **Invite all** or **Invite none**. Everyone online is asked once the arena is ready: a notice with **Join** in Pandorical's tray, or a **[Join]** button in chat for a Bedrock player. The invitation is taken back once they are in, when the arena ends, or when it starts and takes no late arrivals. With none, the lit frame and `/pvp invite` are the only ways in.
- **Light frame**: the empty obsidian frame nearest you, within a dozen blocks, lights up and leads into the arena for as long as it runs. It goes dark again when the arena ends; the obsidian stays. Anyone who walks through it is in.
- Any settings the preset's admin let users change, such as how long it lasts or how big it is: set them for this game; the preset itself stays as it was.

The ground takes a few seconds to make, and you are taken in the moment it is ready.

Pandorical's **Arena** action menu has the everyday ones as buttons: **All arenas** (the menu), **Join**, **Invite**, **Loadout**, **Begin** and **Leave**.

## Who can

- **Admins** do everything: make and edit presets, start any arena, end anyone's. Ops are always admins.
- **Users** start arenas from the presets admins have marked for them, one at a time by default, and end their own.
- **Everyone else** plays: an invitation or a lit frame is the way in, and the way out is open to whoever is inside.

`/pvp grant <player> admin|user` and `/pvp revoke <player>` set the tiers (admins).

## Presets and demos

- **A preset is everything an arena is made from.** Admins make and edit them in an editor that asks five questions, a tab each: **Game**, **Players**, **Arena**, **Timeline**, **Gear**. Each arena keeps its own copy from the moment it starts.
- **Every mod on the server that ships a demo has a small level of its own** showing what it does. `/pvp demos` lists every demo whenever you want it, each ticked once played.
- **The fight is in the top-left corner of the screen**; Bedrock players have the same in words above the hotbar.

## Learn more

- [The games](docs/games.md): every game in each family.
- [Presets](docs/presets.md): the preset list and the editor.
- [The Game tab](docs/preset-game.md): every goal from kill count to minesweeper, lives, rounds, how long it lasts, prizes, and the preset itself.
- [The Players tab](docs/preset-players.md): teams, other teams' chests, fighting, names, game mode, spawns, the waiting room, late arrivals and ways home.
- [The Arena tab](docs/preset-arena.md): ground, size, world, shape, the maze, material, bedrock, team bases, fog, sound, divisions, and saving terrain.
- [The Timeline tab](docs/preset-timeline.md): the closing border, falling walls, game mode changes, mobs steadily or in waves, the giant, weather and pinatas.
- [The Gear tab](docs/preset-gear.md): what you carry arriving, fighting, dying and leaving, and editing item lists.
- [Demos](docs/demos.md): how demos are offered, played, counted and guided.
- [Commands](docs/commands.md): every `/pvp` command, and who may use it.
- [On screen, and going home](docs/playing.md): the scoreboard, moments called out, traps, and how arenas survive a restart and set you down home.
- [Where arenas are made, and preset files](docs/server.md): the arena dimensions, and sharing a preset with another server by copying its file.
- [Extending it](docs/extending.md): what another mod can bring, from a demo to a rule for any arena to a whole game played alone a level at a time.

## For server owners

### Requirements

Fabric, Fabric API and [Pandorical](https://github.com/fatlard1993/pandorical) on the server, at the versions in this mod's `gradle.properties`. No client needs a PvP Dimensions jar.

With Lithium installed, it turns off Lithium's faster portal search (`mixin.ai.poi.fast_portals`), which replaces the search it hooks into and would otherwise stop the server at startup; the rest of Lithium stays on, with nothing to configure.

Where these are installed too, it uses them: [Pinata](https://github.com/fatlard1993/pinata) for pinatas, [Dead Heads](https://github.com/fatlard1993/dead-heads) for its death compasses and each arena's own head lock time, [Chest Utils](https://github.com/fatlard1993/chest-utils) to paint team chests in their colours and keep every chest in an arena unlocked, [Loot Ender](https://github.com/fatlard1993/loot-ender) for lockpicks on another team's chest, [Map++](https://github.com/fatlard1993/map-plus-plus) to draw the goal compass's radar in its compass slot, and [Spawn Lock](https://github.com/fatlard1993/spawn-lock) to keep anyone it holds at the spawn, at its password door or jailed, out of arenas and demos: an invitation or a demo answers "Not while you're held at the spawn", and the offer of demos waits until they're let go. Jailed from inside an arena, a player leaves it with their own things; when the jail lets them go, they're put back where they were before the arena, not on its ground. With [Learning Blocks](https://github.com/fatlard1993/learning-blocks), a child's daily learning time takes them out of an arena the way leaving does, even one with no leave command: their own things back, their game counting them as gone, and home afterwards to where they stood before the arena.

A few more show only in play. An [Amethyst Door](https://github.com/fatlard1993/amethyst-door) put down inside a sealed arena will not open, since the only ways out are the arena's own. With [Player Trade](https://github.com/fatlard1993/player-trade), a demo's guide offers its kit on that mod's trade screen to accept. And **Guess who** draws suspects from other mods while they're on the server: the bears and cubs of [Beets Bears](https://github.com/fatlard1993/beets-bears), the baby skeletons of [Baby Skeletons](https://github.com/fatlard1993/baby-skeletons), blocks such as [Big Boats](https://github.com/fatlard1993/big-boats)' helm, [Let's Cook](https://github.com/fatlard1993/lets-cook)'s cheese wheel and chocolate cake, [More Leather](https://github.com/fatlard1993/more-leather)'s block of leather, the [Player Detector](https://github.com/fatlard1993/player-detector), [Poopsmith](https://github.com/fatlard1993/poopsmith)'s poop and guano blocks, [Village Mail](https://github.com/fatlard1993/village-mail)'s mailbox and [Hopper Upper](https://github.com/fatlard1993/hopper-upper)'s upward hopper, and items such as the [Emerald Tools](https://github.com/fatlard1993/emerald-tools) and [Quartz Tools](https://github.com/fatlard1993/quartz-tools) swords, the [Pale Staff](https://github.com/fatlard1993/pale-staff), the [Magic Egg](https://github.com/fatlard1993/magic-egg), the [Kragle](https://github.com/fatlard1993/kragle), [Spawner Shards](https://github.com/fatlard1993/spawner-shards), Poopsmith's poop and Big Boats' christening bottle. None of them is needed.

### Settings

In `config/pvp-dimensions/server.properties`, and on the mod's page of the Pandorical mod menu for ops: **arenas at once** (`max_arenas`, 4), **arenas each user may run** (`user_arenas`, 1), how many minutes a **waiting room** waits (`lobby_minutes`, 15), whether to **offer mod demos** to players (`onboarding`, 1 for on), and how many **demos at once** (`demo_arenas`, 8). Admins are not counted against the per-user limit.

### Preset files

Presets live in `config/pvp-dimensions/presets/`, one file each, and sharing a game with another server is copying the file; more in [Where arenas are made, and preset files](docs/server.md).

### Permissions

`/pvp grant` and `/pvp revoke` set the tiers in game. A permissions mod can grant the nodes `pvp-dimensions-justfatlard:admin` and `:user` instead.

### Pandorical

Everything this mod draws is drawn by Pandorical: the menu of games and arenas, the preset editor with its tabs and its map and clock, the pick-a-team-and-loadout screen, and the scoreboard in the corner of the screen while a fight is on. Pandorical is required on the server for those to exist at all.

Players need Pandorical on their own game as well: a server running it turns away a Java game without it. A Bedrock player, who plays without it, plays the same game, told rather than drawn: the menu arrives as clickable chat, a preset is edited a section at a time the same way, teams and loadouts are picked from chat buttons or `/pvp team` and `/pvp loadout`, and the scoreboard's lines come as words above the hotbar. Nothing about the arena itself, the walls, the mobs, the flags or the prizes, needs drawing by it.

### Development

Installing, the map of the source and how to test it are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
