package justfatlard.pvp_dimensions.preset;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * A preset written out as the match it makes, in a few plain sentences, and every place the game
 * plays a setting differently from how it reads: made from the preset each time, so it can't
 * drift from it.
 *
 * <p>The overrides are all right in themselves, each there for a reason; what was wrong was the
 * editor showing the setting as chosen while the arena did something else. Each is said here, and
 * again beside the setting it overrules.
 */
public final class Summary {
	private Summary() {}

	/** The match in sentences, then the overrides, each as its own line. */
	public static List<String> sentences(Preset p) {
		List<String> said = new ArrayList<>();
		said.add(who(p) + " " + goal(p) + ".");
		said.add(where(p) + ".");
		said.add(length(p) + ".");
		said.add(deaths(p) + ".");
		String mobs = mobs(p);
		if (mobs != null) said.add(mobs + ".");
		String weather = weather(p);
		if (weather != null) said.add(weather + ".");
		String room = room(p);
		if (room != null) said.add(room + ".");
		said.add(gear(p) + ".");
		said.add(waysHome(p) + ".");
		return said;
	}

	private static @Nullable String room(Preset p) {
		if (p.entityCap < 0 && !p.creative()) return null;
		int limit = p.entityLimit(Preset.GameRule.CREATIVE);
		return limit == 0 ? null : "Room for " + limit + " animals, boats and carts" + (p.entityCap < 0 ? " while it is creative" : "");
	}

	/** Every override that applies to this preset. */
	public static List<String> overrides(Preset p) {
		List<String> all = new ArrayList<>();
		for (String line : new String[] {huntBringsMobs(p), kindsAllOff(p), livesRespawnInside(p), playsInSurvival(p), creativeKeepsApart(p),
				pooledLivesAlone(p), teammateNamesAlone(p), netherKeepsCavern(p), noWayOut(p), hordeNeverRises(p), basesNeedSides(p),
				picksNeedLootEnder(p), noSkyForWeather(p), copsHurtNobody(p), copsDealt(p), chaseHurtsNobody(p), hidersNameless(p), chaseKeepsApart(p)}) {
			if (line != null) all.add(line);
		}
		return all;
	}

	// --- The overrides, each shown beside the setting it overrules ---

	public static @Nullable String huntBringsMobs(Preset p) {
		return p.mobStyle == Preset.MobStyle.STEADY && p.activeGoal() == Preset.Goal.MOBS && p.mobs == Preset.MobTime.OFF
			? "The hunt brings mobs day and night anyway" : null;
	}

	public static @Nullable String kindsAllOff(Preset p) {
		if (p.activeMobs() == Preset.MobTime.OFF || p.anyMobKind()) return null;
		if (p.activeGoal() != Preset.Goal.MOBS) return "Every kind is off, so no mobs will come";
		return p.mobGoalKind.equals("any") ? "Every kind is off: the hunt brings them all anyway" : "Every kind is off: only the hunted kind comes";
	}

	public static @Nullable String livesRespawnInside(Preset p) {
		return p.livesOn() && !p.deathCapture ? "With lives on, deaths come back inside anyway" : null;
	}

	public static @Nullable String playsInSurvival(Preset p) {
		return p.gameMode == Preset.GameRule.ADVENTURE && p.needsSurvival() ? "Plays in survival: this goal needs digging and building" : null;
	}

	public static @Nullable String creativeKeepsApart(Preset p) {
		if (!p.makesItems() || p.traversal == Preset.Traversal.ISOLATED) return null;
		return (p.creative() ? "Creative keeps" : "Endless blocks keep") + " everything apart and let nothing out";
	}

	public static @Nullable String customPlaysSurvival(Preset p) {
		return p.customUsed() && !p.flight && !p.instantBreaking && p.endlessBlocks.isEmpty() ? "With no flying, no instant breaking and no endless blocks, custom plays as survival" : null;
	}

	public static @Nullable String pooledLivesAlone(Preset p) {
		return p.lives == Preset.Lives.TEAM_POOL && !p.teamsOn() ? "Free for all, so each player has their own" : null;
	}

	public static @Nullable String teammateNamesAlone(Preset p) {
		return p.nameTags == Preset.NameTags.TEAMMATES && !p.teamsOn() ? "Free for all, so nobody's name shows" : null;
	}

	public static @Nullable String netherKeepsCavern(Preset p) {
		return p.source == Preset.Source.GENERATE && p.roofed() ? "Natural nether ground keeps its whole cavern, roof to floor" : null;
	}

	public static @Nullable String noWayOut(Preset p) {
		if (p.exitPortal || p.exitCommand || !p.sealed) return null;
		return p.respawnsInside() ? "Nobody can leave until it ends" : "Nobody can leave until it ends, but by dying";
	}

	public static @Nullable String hordeNeverRises(Preset p) {
		return p.hordeOn() && !p.canBeOut() ? "Nobody is ever out with deaths coming back and no lives, so nobody rises" : null;
	}

	public static @Nullable String basesNeedSides(Preset p) {
		return p.teamBases != Preset.BaseStyle.NONE && !p.basesOn() ? "Everyone for themselves, fighting: no bases are built" : null;
	}

	public static @Nullable String picksNeedLootEnder(Preset p) {
		return p.chestAccess == Preset.ChestAccess.PICKABLE && !justfatlard.pvp_dimensions.integration.LootEnder.picking()
			? "Loot Ender's lockpicking is off or missing here, so team chests stay open" : null;
	}

	public static @Nullable String noSkyForWeather(Preset p) {
		boolean set = p.weather != Preset.Weather.OUTSIDE || p.weatherLater != Preset.Weather.OUTSIDE;
		return set && p.world != Preset.World.OVERWORLD ? "The nether and the end have no weather" : null;
	}

	public static @Nullable String copsHurtNobody(Preset p) {
		return p.pvp && p.activeGoal() == Preset.Goal.COPS_AND_ROBBERS ? "In cops and robbers nobody is hurt: a cop's hit jails a robber" : null;
	}

	public static @Nullable String copsDealt(Preset p) {
		return p.activeGoal() == Preset.Goal.COPS_AND_ROBBERS && p.waitingRoom
			? "The cops are made a third of everyone as it starts, whatever colours were stood on" : null;
	}

	public static @Nullable String chaseHurtsNobody(Preset p) {
		return p.pvp && p.chases() ? "Nobody is hurt in this game: a hit is a catch" : null;
	}

	public static @Nullable String hidersNameless(Preset p) {
		return p.activeGoal() == Preset.Goal.HIDE_AND_SEEK && p.nameTags != Preset.NameTags.HIDDEN ? "Names are hidden in hide and seek anyway" : null;
	}

	public static @Nullable String chaseKeepsApart(Preset p) {
		return p.chases() && p.traversal == Preset.Traversal.FREE ? "What you carry waits outside anyway: a map would show where everyone is" : null;
	}

	// --- The sentences ---

	private static String who(Preset p) {
		if (p.activeGoal() == Preset.Goal.COPS_AND_ROBBERS) return "Robbers in red and cops in blue, a cop to every two robbers and nobody hurt, play";
		String sides = p.teamsOn() ? teamNames(p) : "Everyone for themselves";
		if (!p.pvp && p.activeGoal() == Preset.Goal.GAME) return p.teamsOn() ? sides + ", side by side," : "Everyone, side by side,";
		if (p.chases()) return "Everyone for themselves, taking turns at being it and nobody hurt, plays";
		if (!p.pvp) return (p.teamsOn() ? sides + ", side by side," : "Everyone, side by side,") + " against the mobs,";
		return sides + (p.teamsOn() ? " fight" : ", fighting,");
	}

	private static String teamNames(Preset p) {
		if (p.teamsBySize()) return p.teamSize == 1 ? "One-player teams" : "Teams of " + Fields.numberWord(p.teamSize);
		if (p.teams > 3) return p.teams + " teams";
		List<String> names = new ArrayList<>();
		for (int i = 0; i < p.teams; i++) names.add(TeamColors.of(i).name());
		return String.join(p.teams == 2 ? " and " : ", ", names);
	}

	private static String goal(Preset p) {
		return switch (p.activeGoal()) {
			case TIME -> p.livesOn() ? "until one side is left" : "until time is up";
			case KILLS -> p.killTarget > 0 ? "to " + p.killTarget + " kills" : "for the most kills";
			case MOBS -> "to take down " + p.mobGoalCount + " " + mobWord(p) + (p.mobScope() == Preset.Scope.EVERYONE ? " together"
				: p.mobScope() == Preset.Scope.TEAM ? ", team by team" : ", each for themselves");
			case CTF -> "to capture the flag, " + p.captures + (p.captures == 1 ? " capture" : " captures") + " to win";
			case TAKEOVER -> p.takeoverPercent > 0 ? "to cover " + p.takeoverPercent + "% of the ground in their colour" : "to cover the most ground in their colour";
			case DESTRUCTION -> "to break the other bases and keep theirs";
			case WAVES -> "to survive " + p.waves.size() + (p.waves.size() == 1 ? " wave" : " waves");
			case HILL -> (p.hillTarget > 0 ? "to hold the hill for " + Fields.duration(p.hillTarget).toLowerCase(Locale.ROOT)
				: "to hold the hill longest") + (p.hillMoves > 0 ? ", which moves every " + Fields.duration(p.hillMoves).toLowerCase(Locale.ROOT) : "");
			case BANK -> p.bankTarget > 0 ? "to bank " + p.bankTarget + " points" : "to have the richest bank";
			case RACE -> "to race to the finish" + switch (p.finishStyle) {
				case GROUND -> "";
				case TOWER -> " atop a tower";
				case SKY -> " up in the sky";
				case BURIED -> " buried underground";
				case CROSSING -> " across " + p.crossingLanes + " lanes of rails, minecarts dashing along them";
			};
			case SPY -> "to find the one who was not told where they are";
			case HITS -> p.hitTarget > 0 ? "to land " + p.hitTarget + " hits" : "to land the most hits";
			case SOCCER -> (p.goalTarget > 0 ? "to score " + p.goalTarget + (p.goalTarget == 1 ? " goal" : " goals") : "to score the most goals")
				+ switch (p.goalShape) {
					case NET -> "";
					case LINE -> ", pushed over their line";
				};
			case KEEPAWAY -> p.keepTarget > 0 ? "to keep the ball for " + Fields.duration(p.keepTarget).toLowerCase(Locale.ROOT) : "to keep the ball longest";
			case POTATO -> "to be the last not caught holding the potato when it blows";
			case GUESS_WHO -> "to find the other team's suspect first, a yes-or-no question at a time";
			case BATTLESHIP -> "to sink the other team's fleet first, a square at a time";
			case BOWLING -> "to bowl the highest score over ten frames";
			case CONNECT_FOUR -> "to connect four in a row, " + justfatlard.pvp_dimensions.arena.ConnectFour.TO_WIN + " games first";
			case MASTERMIND -> "to crack " + justfatlard.pvp_dimensions.arena.Mastermind.TO_WIN + " codes of four colours first";
			case MEMORY -> "to find the most pairs among thirty-six cards";
			case MINESWEEPER -> "to clear their minefield first";
			case DAYS -> "to live through " + p.dayGoal + (p.dayGoal == 1 ? " day" : " days") + " together";
			case COPS_AND_ROBBERS -> "for the robbers to bank " + p.heistTarget + " " + justfatlard.pvp_dimensions.arena.CopsRobbers.lootWord(p)
				+ " from the cops' vault, and the cops to have every robber in jail at once";
			case TAG -> "tag, " + switch (p.tagStyle) {
				case SPREADING -> "the tagged joining in";
				case FREEZE -> "the tagged frozen until somebody frees them";
				case PLAIN -> "one of them it at a time";
			} + ", for the most time free";
			case HIDE_AND_SEEK -> "hide and seek, " + Fields.seconds(p.hideSeconds).toLowerCase(Locale.ROOT) + " to hide and "
				+ Fields.seconds(p.seekSeconds).toLowerCase(Locale.ROOT) + " to be found, for the most time hidden";
			case POOL -> "to clear their colour off the pool table, then sink the 8-ball";
			case GOLF -> "to sink the ball in " + p.golfHoles + (p.golfHoles == 1 ? " hole" : " holes") + " in the fewest kicks";
			case GAME -> "playing " + java.util.Objects.requireNonNull(justfatlard.pvp_dimensions.arena.Games.game(p.game)).name();
		};
	}

	private static String mobWord(Preset p) {
		if (p.mobGoalKind.equals("any")) return "mobs";
		String name = MobKinds.name(p.mobGoalKind).toLowerCase(Locale.ROOT);
		return name.endsWith("s") ? name : name + "s";
	}

	private static String where(Preset p) {
		if (p.source == Preset.Source.SAVED) return "On saved ground" + (p.saved.isEmpty() ? "" : ", " + p.saved);
		String world = switch (p.world) {
			case OVERWORLD -> "";
			case NETHER -> " nether";
			case END -> " end";
		};
		String laid = p.groundWorld() == p.world ? "" : switch (p.groundWorld()) {
			case OVERWORLD -> " of overworld blocks";
			case NETHER -> " of nether blocks";
			case END -> " of end blocks";
		};
		String shape = switch (p.shape) {
			case NATURAL -> "Natural" + world + " ground";
			case FLAT -> "Flat" + world + " ground";
			case MAZE -> (p.mazeLayout == justfatlard.pvp_dimensions.world.Maze.Layout.ROUND ? "A round" : "A") + world + " maze"
				+ ", paths " + Math.max(p.mazeLayout == justfatlard.pvp_dimensions.world.Maze.Layout.ROUND ? 2 : 1, p.mazePath) + " wide"
				+ " between walls " + p.mazeHeight + " high" + (p.mazeLoops == 0 ? ", one way through" : p.mazeLoops >= 100 ? ", no dead ends" : "")
				+ (p.mazeRoof == Preset.MazeRoof.NONE ? "" : p.mazeRoof == Preset.MazeRoof.GLASS ? " under glass" : ", roofed over")
				+ (p.mazeHolds ? "" : " that can be broken through");
			case ISLANDS -> (p.teamsOn() ? "One" + world + " island a team" : p.islands + world + " islands")
				+ " in the void, " + (p.islandSize * 2 + 1) + " blocks across"
				+ (p.islandMiddle ? ", a bigger one in the middle" : "")
				+ (p.islandStart ? ", each with a tree and a chest" : "");
		};
		String ground = shape + laid
			+ " (" + Fields.biomeName(p.biome) + "), " + p.size + " chunks across";
		if (p.patched()) ground += ", only " + (p.groundChunks == 1 ? "one chunk" : p.groundChunks + " by " + p.groundChunks + " chunks")
			+ " of it in the middle" + (p.depth == 0 && !p.roofed() ? " all the way down" : "") + ", the void round it out to the border";
		if (p.divided()) {
			String cut = p.divisionShape == Preset.DivisionShape.PIE && p.dividedPastTwo() ? " slices" : " parts";
			ground += p.divideBy == Preset.DivideBy.SIDES ? ", cut into" + cut + ", one " + (p.teamsOn() ? "a team" : "a player")
				: ", cut into " + p.divisions + cut;
			if (p.wallsFall > 0) ground += " whose walls fall after " + Fields.duration(p.wallsFall).toLowerCase(Locale.ROOT)
				+ (p.wallsHold ? " and hold till then" : "");
		}
		if (p.basesOn()) {
			String style = p.teamBases.name().toLowerCase(Locale.ROOT);
			ground += p.teamsOn() ? ", each team starting in a " + style : ", with a " + style + " in the middle for everyone";
		}
		if (p.fog > 0) ground += ", in " + Fields.fogWords(p.fog).toLowerCase(Locale.ROOT);
		String sounds = Sounds.words(p);
		if (sounds != null) ground += ", " + sounds;
		return ground;
	}

	private static String length(Preset p) {
		// Said first, because how long one round lasts means something different once there are
		// several of them: an hour each is not an hour.
		String series = p.rounds > 1 ? "Best of " + p.rounds + ". " : "";
		if (p.chases() && p.lifeMinutes <= 0) return series + "Over when everyone has started a turn as it";
		if (p.lifeMinutes <= 0) return series + (series.isEmpty() ? "No time limit" : "No time limit per round");
		String line = series + (series.isEmpty() ? "Lasts " : "Each round lasts ")
			+ Fields.duration(p.lifeMinutes).toLowerCase(Locale.ROOT);
		if (p.activeGoal() == Preset.Goal.COPS_AND_ROBBERS) line += "; a robber still free then wins it for the robbers";
		else if (p.activeGoal() != Preset.Goal.TIME && p.activeGoal() != Preset.Goal.WAVES) line += "; the leader then wins";
		if (p.borderShrink > 0) line += ", the border closing in as it goes";
		if (!p.modeChanges.isEmpty()) {
			List<String> changes = new ArrayList<>();
			for (Preset.ModeChange change : p.modeChanges.stream().sorted(java.util.Comparator.comparingInt(c -> c.minute)).toList()) {
				changes.add(modeWord(change.mode).toLowerCase(Locale.ROOT) + " after " + Fields.duration(change.minute).toLowerCase(Locale.ROOT)
					+ (change.kits ? " with fresh kits" : ""));
			}
			line += "; starts in " + modeWord(p.gameMode).toLowerCase(Locale.ROOT) + ", then " + String.join(", then ", changes);
		}
		return line;
	}

	private static String deaths(Preset p) {
		String lives = p.livesOn() ? "; " + p.livesCount + (p.livesCount == 1 ? " life" : " lives") + (p.pooledLives() ? " per team" : " each") : "";
		if (p.hordeOn() && p.canBeOut()) lives += "; the fallen rise as zombies to hunt the rest";
		if (Fields.DEAD_HEADS_INSTALLED && p.headLock >= 0) {
			lives += p.headLock == 0 ? "; what the dead leave is anyone's at once"
				: "; what the dead leave is theirs for " + Fields.duration(p.headLock).toLowerCase(Locale.ROOT);
		}
		if (!p.respawnsInside()) return "A death goes home" + lives;
		String kit = switch (p.respawnKit) {
			case NONE -> "with nothing";
			case ENTRY -> "with the entry kit";
			case CUSTOM -> "with a respawn kit";
		};
		return "Deaths come back inside " + kit + lives;
	}

	private static @Nullable String mobs(Preset p) {
		String when = p.mobStyle == Preset.MobStyle.VANILLA ? "Mobs spawn as the world spawns them, wherever it is dark enough"
			: p.mobStyle == Preset.MobStyle.WAVES
			? "Mobs in " + p.waves.size() + (p.waves.size() == 1 ? " wave" : " waves")
				+ (p.waveDelay == 0 ? ", the first at once" : ", the first after " + p.waveDelay + " seconds")
				+ (p.waves.size() > 1 ? ", then " + p.waveBreak + " seconds apart" : "")
			: switch (p.activeMobs()) {
				case OFF -> null;
				case NIGHT -> "Mobs at night";
				case ALWAYS -> "Mobs day and night";
			};
		if (when == null || !p.zombiesBreak) return when;
		return when + "; zombies break through doors and walls to get at you";
	}

	private static @Nullable String weather(Preset p) {
		if (p.world != Preset.World.OVERWORLD) return null;
		boolean changes = p.weatherLater != Preset.Weather.OUTSIDE && p.weatherLater != p.weather;
		if (p.weather == Preset.Weather.OUTSIDE && !changes) return null;
		String first = p.weather == Preset.Weather.OUTSIDE ? "The weather outside" : weatherWord(p.weather);
		if (!changes) return first + " throughout";
		return first + ", turning to " + weatherWord(p.weatherLater).toLowerCase(Locale.ROOT) + " after " + Fields.duration(p.weatherAfter).toLowerCase(Locale.ROOT);
	}

	private static String modeWord(Preset.GameRule mode) {
		return switch (mode) {
			case SURVIVAL -> "Survival";
			case ADVENTURE -> "Adventure";
			case CREATIVE -> "Creative";
			case CUSTOM -> "Custom";
		};
	}

	private static String weatherWord(Preset.Weather weather) {
		return switch (weather) {
			case OUTSIDE -> "The weather outside";
			case CLEAR -> "Clear skies";
			case RAIN -> "Rain";
			case THUNDER -> "Thunderstorms";
		};
	}

	private static String gear(Preset p) {
		String carried = switch (p.makesItems() || p.chases() && p.traversal == Preset.Traversal.FREE ? Preset.Traversal.ISOLATED : p.traversal) {
			case FREE -> "Everyone keeps their own things";
			case ISOLATED -> "What you carry waits outside";
			case REWARDS -> "What you carry waits outside; a shortlist comes home";
		};
		int prizes = (int) p.prizes.stream().filter(prize -> !prize.isEmpty()).count();
		if (prizes > 0) carried += prizes == 1 ? "; winners take a prize" : "; winners take one of " + prizes + " prizes";
		if (p.picksLoadout()) carried += "; players pick from " + p.loadoutCount() + " loadouts";
		if (!p.entryFee.isEmpty()) carried += "; it costs " + p.entryFee.describe(3) + " to come in" + (p.feesToWinners ? ", the winners sharing the pot" : "");
		return carried;
	}

	private static String waysHome(Preset p) {
		String built = p.sealed ? "" : "; a portal built inside leads out too";
		if (p.exitPortal && p.exitCommand) return "Leave through an exit portal or with /pvp leave" + built;
		if (p.exitPortal) return "Leave through an exit portal" + built;
		if (p.exitCommand) return "Leave with /pvp leave" + built;
		return p.sealed ? "No way out until it ends" : "No way out until it ends, but through a portal built inside";
	}
}
