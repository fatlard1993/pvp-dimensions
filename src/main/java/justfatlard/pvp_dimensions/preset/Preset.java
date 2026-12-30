package justfatlard.pvp_dimensions.preset;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import justfatlard.pvp_dimensions.world.Maze;

/**
 * Everything an arena is made from. Admins save these; users start from them; an arena keeps its
 * own copy from the moment it starts, so editing a preset never changes a game already running.
 *
 * <p>Plain fields, read and written through {@link Fields}, which is the one place that knows a
 * setting's name, limits and label: the menu, the commands and the saved file all go through it.
 */
public final class Preset {
	public enum Traversal { FREE, ISOLATED, REWARDS }
	public enum RespawnKit { NONE, ENTRY, CUSTOM }
	public enum Mode { FFA, TEAMS }
	public enum LateJoin { ALLOW, SPECTATE, DENY }
	/** Custom is survival with the powers the preset gives it: flight, instant breaking, and blocks that never run out. */
	public enum GameRule { SURVIVAL, ADVENTURE, CREATIVE, CUSTOM }
	public enum Spawn { RANDOM, TEAM, CENTER }
	public enum NameTags { SHOWN, TEAMMATES, HIDDEN }
	public enum Source { GENERATE, SAVED }
	public enum World { OVERWORLD, NETHER, END }
	public enum Shape { NATURAL, FLAT, MAZE, ISLANDS }
	public enum MazeRoof { NONE, GLASS, SOLID }
	public enum Material { NATURAL, SINGLE, SWAP, LAYERS }
	/** Whose ground an arena is made of: its own world's, or another's laid on its shape. */
	public enum Ground { OWN, OVERWORLD, NETHER, END }
	/** Divisions as slices of a pie, all meeting in the middle, or as a grid of cells. */
	public enum DivisionShape { PIE, GRID }
	/** A set number of parts, or a part for each side: each team, or each player without teams. */
	public enum DivideBy { COUNT, SIDES }
	public enum Bedrock { OFF, BOTTOM, BOTTOM_WALLS, SHELL }
	public enum PinataMode { OFF, ONCE, EVERY, AFTER_BREAK }
	public enum PinataPlace { CENTER, RANDOM, ROAMING }
	public enum MobTime { OFF, NIGHT, ALWAYS }
	public enum Rarity { RARE, NORMAL, COMMON, SWARM }
	/** How often one kind of mob turns up among the rest; any kind not given one is normal. */
	public enum MobLevel { OFF, RARE, NORMAL, COMMON }
	public enum Goal { TIME, KILLS, MOBS, CTF, TAKEOVER, DESTRUCTION, WAVES, HILL, BANK, RACE, SPY, HITS, SOCCER, KEEPAWAY, POTATO, GOLF, POOL, BATTLESHIP, GUESS_WHO,
		BOWLING, CONNECT_FOUR, MASTERMIND, MEMORY, MINESWEEPER, COPS_AND_ROBBERS, TAG, HIDE_AND_SEEK,
		/** Live through so many days, together: won at the dawn that ends the last. */
		DAYS,
		/** Another mod's game, the one {@link #game} names. */
		GAME }
	/**
	 * What lands a hit, where hits are what the arena is played for.
	 *
	 * <p>The goal counts a hit and nothing about how it arrived, so the only thing left to choose
	 * is which arrivals it is willing to count. Thrown is a snowball fight, an egg fight or a poop
	 * fight, depending on what the kit hands out; melee is a boxing match; either is a fight where
	 * both count and what you bring is your own business.
	 */
	public enum HitKind { THROWN, MELEE, ANY, BALL }
	/** What being tagged does: joins you in with whoever is it, freezes you until a friend hits you, or makes you it alone. */
	public enum TagStyle { SPREADING, FREEZE, PLAIN }
	/** What a team's goal is: a net on the ground, or a line to push the ball over. */
	public enum GoalShape { NET, LINE }
	/** Vanilla leaves it to the game: monsters spawn by darkness as anywhere else, and the arena sends none of its own. */
	public enum MobStyle { STEADY, WAVES, VANILLA }
	/** How fast the mobs grow harder as the days go by, for the fights that last for days. */
	public enum Grows { OFF, SLOWLY, QUICKLY }
	public enum AfterWaves { REPEAT_LAST, START_OVER, STOP }
	public enum Scope { PLAYER, TEAM, EVERYONE }
	public enum Lives { OFF, PLAYER, TEAM_POOL }
	/** What each team is given to start from: nothing, or a building in one of a few styles. */
	public enum BaseStyle { NONE, CAMP, FORT, TOWER, BUNKER }
	/** Who may open a team's chest besides its own team: anyone, nobody, or whoever picks its lock. */
	public enum ChestAccess { OPEN, SHUT, PICKABLE }
	/** Where the hill, or a race's finish, is put: the middle, or anywhere. */
	public enum MarkerPlace { CENTER, RANDOM }
	/** An arena's own weather, or the world outside's. */
	public enum Weather { OUTSIDE, CLEAR, RAIN, THUNDER }
	/** How a race's finish is got to: walked up to, climbed, built up to, dug down to, or across rails with carts dashing along them. */
	public enum FinishStyle { GROUND, TOWER, SKY, BURIED, CROSSING }
	/** How fast a crossing's carts go, in blocks a tick: on its first lane, and on its last. */
	public enum CrossingPace {
		GENTLE(0.16, 0.30), BRISK(0.22, 0.45), WILD(0.30, 0.60);

		public final double slowest;
		public final double fastest;

		CrossingPace(double slowest, double fastest) {
			this.slowest = slowest;
			this.fastest = fastest;
		}
	}
	/** What being run over costs: back to the last safe strip, thrown along the rails, or thrown and hurt. */
	public enum CrossingHit { BACK, KNOCKED, HURT }
	/** Which potions the dispenser carts throw. */
	public enum CrossingThrows { BOTH, HELPFUL, NASTY }

	/** A kill that earns something on top of the plain kill reward. */
	public enum KillType {
		FIRST_BLOOD, MELEE, RANGED, KNOCKOUT, REVENGE, SHUTDOWN, STREAK_3, STREAK_5, STREAK_10,
		DOUBLE_KILL, TRIPLE_KILL, LONG_SHOT, TRAP, AVENGER, CARRIER
	}

	/** Something done besides a kill, announced, and paid for where the preset says. */
	public enum Feat {
		ASSIST, CAPTURE, HILL_TAKEN, HILL_MINUTE, WAVE_CLEARED, FLAWLESS_WAVE, BIG_GAME, SURVIVOR
	}

	public record Layer(String block, int percent) {}

	/** One kind in a wave, and how many come for each player fighting, in tenths of a mob. */
	public record WaveMob(String kind, int tenths) {}

	/** One wave: the kinds in it and how many of each. */
	public static final class Wave {
		public List<WaveMob> mobs = new ArrayList<>();

		static Wave of(WaveMob... mobs) {
			Wave wave = new Wave();
			wave.mobs.addAll(List.of(mobs));
			return wave;
		}
	}

	/**
	 * A kit a player can pick instead of the entry kit, with what it respawns with: nothing, the
	 * same kit, or a respawn pack of its own.
	 */
	public static final class Loadout {
		public String name = "Loadout";
		public Kit kit = new Kit();
		public RespawnKit respawn = RespawnKit.ENTRY;
		public Kit respawnCustom = new Kit();
		/** How many may have it at once, each team its own where there are teams; 0 for as many as like. */
		public int cap = 0;

		public Loadout copy() {
			Loadout copy = new Loadout();
			copy.name = name;
			copy.cap = cap;
			copy.kit = kit.copy();
			copy.respawn = respawn;
			copy.respawnCustom = respawnCustom.copy();
			return copy;
		}
	}

	/** The game mode switching partway through: to what, when, with a minute's warning, and fresh kits. */
	public static final class ModeChange {
		public int minute = 5;
		public GameRule mode = GameRule.SURVIVAL;
		public boolean warn = true;
		/** Whether everyone's pack is emptied and their kit handed out again as it switches. */
		public boolean kits = true;

		public ModeChange copy() {
			ModeChange copy = new ModeChange();
			copy.minute = minute;
			copy.mode = mode;
			copy.warn = warn;
			copy.kits = kits;
			return copy;
		}
	}

	public static final class PinataLoot {
		public int hits = 10;
		public ItemList items = new ItemList();

		public PinataLoot copy() {
			PinataLoot copy = new PinataLoot();
			copy.hits = hits;
			copy.items = items.copy();
			return copy;
		}
	}

	// --- General ---
	public String name = "New preset";
	public String icon = "minecraft:iron_sword";
	public boolean forUsers = true;
	/** Settings, by key, a user may change for their own game when they start this preset. */
	public java.util.Set<String> adjustable = new java.util.TreeSet<>();

	// --- Items ---
	public Traversal traversal = Traversal.ISOLATED;
	public ItemList rewards = new ItemList();
	public Kit entryKit = Kit.starter();
	public boolean deathCapture = true;
	/** Whether Dead Heads hands out a compass pointing at a death in this arena. */
	public boolean deathCompasses = true;
	/** Minutes a Dead Heads head stays its owner's in this arena; 0 for anyone's at once, -1 for the server's. */
	public int headLock = -1;
	public RespawnKit respawnKit = RespawnKit.ENTRY;
	public Kit respawnCustom = new Kit();
	/** What the entry kit is called where there are loadouts to pick from. */
	public String firstLoadout = "Standard";
	/** More kits to pick from besides the entry kit, each with its own respawn. */
	public List<Loadout> loadouts = new ArrayList<>();
	/** Whether players pick again each time they come back from a death. */
	public boolean loadoutRepick = false;
	/** Whether a loadout's cap counts each team apart, each seeing only its own picks, or the whole match, all seeing all. */
	public boolean capsPerTeam = true;
	public ItemList killReward = ItemList.of("minecraft:golden_apple", 1);
	/** Given for each of the arena's own mobs a player takes down. */
	public ItemList mobKillReward = new ItemList();
	public Map<KillType, ItemList> killBonus = new EnumMap<>(KillType.class);
	/** What each feat pays, where it pays anything. */
	public Map<Feat, ItemList> featRewards = new EnumMap<>(Feat.class);

	// --- Rules ---
	public Mode mode = Mode.FFA;
	public int teams = 2;
	/** Players a team, the teams counted from who is expected when an arena starts; 0 for {@link #teams} as set. */
	public int teamSize = 0;
	public boolean friendlyFire = false;
	/** Off makes it players against the arena's mobs: nobody can hurt anybody else. */
	public boolean pvp = true;
	public boolean waitingRoom = true;
	public LateJoin lateJoin = LateJoin.ALLOW;
	public GameRule gameMode = GameRule.SURVIVAL;
	/** Whether players can fly while the arena is in custom. */
	public boolean flight = true;
	/** Whether players break blocks at a touch, as in creative, while the arena is in custom. */
	public boolean instantBreaking = true;
	/** Blocks that putting down never uses up while the arena is in custom. */
	public ItemList endlessBlocks = new ItemList();
	public Spawn spawn = Spawn.RANDOM;
	/** The names over players' heads: everyone's, only teammates', or nobody's. */
	public NameTags nameTags = NameTags.SHOWN;
	public boolean exitPortal = true;
	public boolean exitCommand = true;
	/** On, a portal built or a door to a geode put down inside goes nowhere: the ways home are the only ways out. */
	public boolean sealed = true;
	public boolean endWhenOneSideLeft = false;

	// --- Goal ---
	public Goal goal = Goal.TIME;
	/** The id of another mod's game, played where the goal is {@link Goal#GAME}. */
	public String game = "";
	/** Other mods' rules turned on, by id, whatever the goal. */
	public List<String> rules = new ArrayList<>();
	/** Other mods' own settings, by each setting's key, as text: read through Games, which knows each one's kind and default. */
	public Map<String, String> settings = new java.util.TreeMap<>();
	public int killTarget = 0;
	public Lives lives = Lives.OFF;
	public int livesCount = 3;
	/** "any" for any hostile mob, or the id of the one kind that counts. */
	public String mobGoalKind = "any";
	public int mobGoalCount = 20;
	/** How many days are to be lived through, for a goal of days. */
	public int dayGoal = 7;
	public Scope mobGoalScope = Scope.EVERYONE;
	public int captures = 1;
	public int takeoverPercent = 0;
	public int baseSize = 3;
	/** What a win can pay; one is drawn for each win. Empty lists are never drawn. */
	public List<ItemList> prizes = new ArrayList<>();
	/** Whether a winner also takes home what they carried inside, from an arena that keeps things apart. */
	public boolean winnersKeepPack = false;
	public MarkerPlace hillPlace = MarkerPlace.CENTER;
	/** Minutes between the hill moving somewhere new; 0 leaves it where it is. */
	public int hillMoves = 0;
	/** Minutes on the hill that win; 0 for whoever held it longest when time is up. */
	public int hillTarget = 0;
	/** What a bank counts: each stack's size is what one of that item scores. */
	public ItemList bankValues = defaultBankValues();
	/** Points that win; 0 for the richest bank when time is up. */
	public int bankTarget = 0;
	public MarkerPlace finishPlace = MarkerPlace.CENTER;
	public FinishStyle finishStyle = FinishStyle.GROUND;
	public int crossingLanes = 10;
	public CrossingPace crossingPace = CrossingPace.BRISK;
	public CrossingHit crossingHit = CrossingHit.BACK;
	/** How many of a crossing's carts carry a dispenser. */
	public int crossingDispensers = 4;
	public CrossingThrows crossingThrows = CrossingThrows.BOTH;
	/** Paid out of what each player brings, on the way in. */
	/**
	 * How many rounds the match is played over; 1 is a single game, the way it always was.
	 *
	 * <p>Rounds are played until one side cannot be caught, so a best of three stops at two-nil
	 * rather than playing a dead rubber. Each round is scored the way the goal says; the series is
	 * scored in rounds won, and a series that ends level is a draw.
	 */
	public int rounds = 1;

	/** Hits to win; nought for the most hits when time is up. */
	public int hitTarget = 50;
	/** What counts as a hit: thrown makes it a snowball fight, melee makes it a boxing match. */
	public HitKind hitKind = HitKind.THROWN;

	/** Goals that win a soccer match; nought for the most goals when time is up. */
	public int goalTarget = 5;
	/**
	 * The block the ball has swallowed. A sulfur cube takes on the feel of what it holds, so this
	 * is how the ball plays: planks bounce, ice slides, iron hardly moves.
	 */
	public String ballBlock = "minecraft:dirt";
	public GoalShape goalShape = GoalShape.NET;
	/** Minutes with the ball that win keep-away; nought for whoever had it longest when time is up. */
	public int keepTarget = 3;
	public int golfHoles = 5;
	/** Balls in play for dodgeball. */
	public int ballCount = 3;
	/** Balls in play at once for soccer: one, or a scramble of more that knock into each other. */
	public int soccerBalls = 1;
	/** What cops and robbers is played for: the item in the cops' vault. */
	public String heistItem = "minecraft:gold_ingot";
	/** How many of it the robbers must bank in their hideout to win. */
	public int heistTarget = 15;
	public TagStyle tagStyle = TagStyle.SPREADING;
	/** How long a turn of tag goes on, and in hide and seek the hiding and then the seeking, in seconds. */
	public int tagSeconds = 90;
	public int hideSeconds = 30;
	public int seekSeconds = 120;

	public ItemList entryFee = new ItemList();
	/** Whether everyone is handed a compass pointed at the goal: the hill, the finish, the other team's base. */
	public boolean goalCompass = false;
	/** Whether the fees paid are shared among the winners, or simply spent. */
	public boolean feesToWinners = true;
	/** Players fighting the mobs who are out come back as zombies, on the mobs' side, instead of watching. */
	public boolean horde = false;
	/** What the horde rises with, besides a zombie's head and the rags it can't take off. */
	public Kit hordeKit = Kit.zombie();

	// --- Mobs ---
	public MobTime mobs = MobTime.OFF;
	public Rarity mobRarity = Rarity.NORMAL;
	public Grows difficultyGrows = Grows.OFF;
	/** Steadily, by time of day and how many, or in waves, one after another. */
	public MobStyle mobStyle = MobStyle.STEADY;
	public List<Wave> waves = new ArrayList<>(List.of(
		Wave.of(new WaveMob("minecraft:zombie", 20)),
		Wave.of(new WaveMob("minecraft:zombie", 20), new WaveMob("minecraft:skeleton", 10)),
		Wave.of(new WaveMob("minecraft:zombie", 20), new WaveMob("minecraft:skeleton", 20), new WaveMob("minecraft:creeper", 10))));
	/** Seconds from the fight starting to the first wave. */
	public int waveDelay = 10;
	/** Seconds between one wave cleared and the next coming. */
	public int waveBreak = 15;
	/** Minutes a wave is given before the next comes anyway; 0 waits for it to be cleared. */
	public int waveLimit = 3;
	public AfterWaves afterWaves = AfterWaves.REPEAT_LAST;
	/** How often a kind turns up unless {@link #mobLevels} says otherwise: off, in a new preset. */
	public MobLevel mobDefault = MobLevel.OFF;
	/** Zombies stuck short of a player bang on what is in the way till it breaks, doors and trapdoors first. */
	public boolean zombiesBreak = false;
	/** How often each kind turns up, by id, for the kinds not at {@link #mobDefault}. */
	public Map<String, MobLevel> mobLevels = new java.util.TreeMap<>();

	// --- Life ---
	public int lifeMinutes = 30;
	public int borderShrink = 0;
	public Weather weather = Weather.OUTSIDE;
	/** What the weather turns to after {@link #weatherAfter} minutes; outside, for no change. */
	public Weather weatherLater = Weather.OUTSIDE;
	public int weatherAfter = 10;

	// --- Terrain ---
	public Source source = Source.GENERATE;
	public String saved = "";
	public int size = 6;
	public World world = World.OVERWORLD;
	public Shape shape = Shape.NATURAL;
	public Maze.Layout mazeLayout = Maze.Layout.SQUARE;
	/** Blocks across a path, and a wall's thickness and height. */
	public int mazePath = 3;
	public int mazeWall = 1;
	public int mazeHeight = 4;
	/** Of the dead ends, the share knocked through, in percent: none leaves one way between any two places. */
	public int mazeLoops = 10;
	/** Empty for the ground's own: stone bricks, nether bricks, purpur. */
	public String mazeBlock = "";
	public MazeRoof mazeRoof = MazeRoof.NONE;
	/** Whether the maze's walls and roof can't be broken or blown through. */
	public boolean mazeHolds = true;
	/** Islands round the ring without teams, one a player; with teams there is one a team. */
	public int islands = 8;
	/** How far an island reaches from its middle, in blocks, before it is shrunk to fit. */
	public int islandSize = 6;
	/** A bigger island in the middle, shared. */
	public boolean islandMiddle = true;
	/** A tree and a chest on each island round the ring. */
	public boolean islandStart = true;
	/** What each island's chest starts with: enough to grow and to make cobblestone. */
	public ItemList islandChest = islandStarter();
	/** What the middle island's chest starts with: worth the trip. */
	public ItemList middleChest = middleLoot();
	public String biome = "minecraft:plains";
	public Ground ground = Ground.OWN;
	public int depth = 24;
	/** Chunks across of ground kept in the middle, the void round it out to the border; 0 for ground right across. */
	public int groundChunks = 0;
	public Material material = Material.NATURAL;
	public String single = "minecraft:stone";
	public Map<String, String> swaps = new LinkedHashMap<>();
	public List<Layer> layers = new ArrayList<>(List.of(
		new Layer("minecraft:grass_block", 5), new Layer("minecraft:dirt", 20), new Layer("minecraft:stone", 75)));
	public Bedrock bedrock = Bedrock.BOTTOM;
	/** Worldgen's structures on generated ground: none, scattered as worldgen spaces them, or each chosen one placed. */
	public justfatlard.pvp_dimensions.world.Structures.Mode structures = justfatlard.pvp_dimensions.world.Structures.Mode.OFF;
	/** Another mod's ground that works on the arena's ground once it is made, by id; empty for none. */
	public String shaper = "";
	/** Which structures, by id or {@code #tag}; scattering with none named scatters whatever fits the biome. */
	public List<String> structureList = new ArrayList<>();
	public boolean flatFeatures = true;
	public int divisions = 1;
	public DivideBy divideBy = DivideBy.COUNT;
	public DivisionShape divisionShape = DivisionShape.PIE;
	public String divisionBlock = "minecraft:glass";
	public boolean teamWalls = true;
	public BaseStyle teamBases = BaseStyle.NONE;
	/** How far anyone inside can see, in chunks, before the fog; 0 for as far as their own settings let them. */
	public int fog = 0;
	/** Room in a creative arena whose preset names no number. */
	public static final int CREATIVE_ENTITIES = 150;
	/** How many creatures, boats and minecarts the arena holds; 0 for no limit, -1 for {@link #CREATIVE_ENTITIES} while it is creative and no limit otherwise. */
	public int entityCap = -1;
	/** One of Pandorical's shared ambience moods, by id ({@code pandorical:tense}); empty for none, the calm. */
	public String mood = "";
	/** How far nature's sounds are quieted inside, in percent, for players with Pandorical's richer ambience; 0 leaves it to the mood. */
	public int hush = 0;
	/** Ambience strands, by id, played inside whatever the place would say. */
	public List<String> ambiencePlay = new ArrayList<>();
	/** Ambience strands, by id, kept silent inside. */
	public List<String> ambienceMute = new ArrayList<>();
	public ChestAccess chestAccess = ChestAccess.OPEN;
	public Map<Integer, String> teamWallBlocks = new LinkedHashMap<>();
	public int wallsFall = 0;
	/** Whether division walls can't be broken or blown through until they fall. */
	public boolean wallsHold = false;
	/** The game mode changing partway through, soonest first once sorted. */
	public List<ModeChange> modeChanges = new ArrayList<>();

	// --- Pinata ---
	public PinataMode pinata = PinataMode.OFF;
	public int pinataMinutes = 5;
	public boolean pinataRegardless = false;
	/** How many stand at once. */
	public int pinataCount = 1;
	public PinataPlace pinataPlace = PinataPlace.CENTER;
	public List<PinataLoot> pinataLoot = new ArrayList<>(List.of(defaultLoot()));

	private static PinataLoot defaultLoot() {
		PinataLoot loot = new PinataLoot();
		loot.items = ItemList.of("minecraft:golden_apple", 2);
		loot.items.add("minecraft:ender_pearl", 4);
		loot.items.add("minecraft:arrow", 16);
		return loot;
	}

	private static ItemList defaultBankValues() {
		ItemList values = ItemList.of("minecraft:diamond", 10);
		values.add("minecraft:emerald", 8);
		values.add("minecraft:gold_ingot", 5);
		values.add("minecraft:iron_ingot", 3);
		values.add("minecraft:copper_ingot", 1);
		values.add("minecraft:coal", 1);
		return values;
	}

	/** Whether there is more than one loadout, so players pick. */
	public boolean picksLoadout() {
		return !loadouts.isEmpty();
	}

	public int loadoutCount() {
		return 1 + loadouts.size();
	}

	/** A loadout's name, by index: 0 is the entry kit. */
	public String loadoutName(int index) {
		return index <= 0 || index > loadouts.size() ? firstLoadout : loadouts.get(index - 1).name;
	}

	public Kit loadoutKit(int index) {
		return index <= 0 || index > loadouts.size() ? entryKit : loadouts.get(index - 1).kit;
	}

	public RespawnKit loadoutRespawn(int index) {
		return index <= 0 || index > loadouts.size() ? respawnKit : loadouts.get(index - 1).respawn;
	}

	/** How many may have a loadout at once; the entry kit, which anyone can fall back on, has no cap. */
	public int loadoutCap(int index) {
		return index <= 0 || index > loadouts.size() ? 0 : loadouts.get(index - 1).cap;
	}

	public Kit loadoutRespawnCustom(int index) {
		return index <= 0 || index > loadouts.size() ? respawnCustom : loadouts.get(index - 1).respawnCustom;
	}

	public boolean teamsOn() {
		return mode == Mode.TEAMS;
	}

	/** The goals that need sides to score for. */
	public boolean teamGoal() {
		return goal == Goal.CTF || goal == Goal.TAKEOVER || goal == Goal.DESTRUCTION || goal == Goal.BANK || goal == Goal.SOCCER
			|| goal == Goal.POOL || goal == Goal.BATTLESHIP
			|| goal == Goal.GUESS_WHO || goal == Goal.BOWLING || goal == Goal.CONNECT_FOUR || goal == Goal.MASTERMIND
			|| goal == Goal.MEMORY || goal == Goal.MINESWEEPER || goal == Goal.COPS_AND_ROBBERS;
	}

	/** The goals played by everyone for themselves, whose sides change with every catch. */
	public boolean soloGoal() {
		return goal == Goal.TAG || goal == Goal.HIDE_AND_SEEK;
	}

	/** Whether what is played is tag or hide and seek. */
	public boolean chases() {
		Goal active = activeGoal();
		return active == Goal.TAG || active == Goal.HIDE_AND_SEEK;
	}

	/** Whether the arena is played with a sulfur cube ball whose block the preset picks; hot potato's is always TNT. */
	public boolean playsBall() {
		Goal active = activeGoal();
		return active == Goal.SOCCER || active == Goal.KEEPAWAY || active == Goal.GOLF || active == Goal.HITS && hitKind == HitKind.BALL;
	}

	/** How far from the middle a pitch's goals stand, as a share of the arena's width. */
	public static final double GOAL_RING = 0.4;

	/**
	 * Where round the middle a team's ground lies: the teams spaced evenly, a quarter turn off the
	 * axes, except on a pitch, where the goals are end to end along one.
	 */
	public double ringAngle(int team) {
		Goal active = activeGoal();
		return Math.PI * 2 * team / Math.max(1, teams) + (active == Goal.SOCCER || active == Goal.BATTLESHIP || active == Goal.GUESS_WHO
			|| active == Goal.COPS_AND_ROBBERS ? 0 : Math.PI / 4);
	}

	/** The goals played between exactly two sides, whose team count no team size can change. */
	public boolean twoSided() {
		return goal == Goal.BATTLESHIP || goal == Goal.GUESS_WHO || goal == Goal.CONNECT_FOUR || goal == Goal.COPS_AND_ROBBERS;
	}

	/** Whether the teams are counted from the players when an arena starts rather than set. */
	public boolean teamsBySize() {
		return teamsOn() && teamSize > 0 && !twoSided();
	}

	/** Whether generated ground stands only in the middle, as a patch of whole chunks over the void. */
	public boolean patched() {
		return source == Source.GENERATE && shape != Shape.ISLANDS && groundChunks > 0 && groundChunks < size;
	}

	/** Whether the ground is cut at all, a part a side always being two or more once settled. */
	public boolean divided() {
		if (patched()) return false;
		return divideBy == DivideBy.SIDES || divisions > 1;
	}

	/** Whether the cut may come to more than two parts, where slices and a grid differ. */
	public boolean dividedPastTwo() {
		if (divideBy == DivideBy.COUNT) return divisions > 2;
		return !teamsOn() || teamsBySize() || teams > 2;
	}

	/** The most teams it can be played by, which a team size leaves to the players. */
	public int mostTeams() {
		return teamsBySize() ? TeamColors.MAX : teams;
	}

	/** Players a preview counts on where the arena would count who is invited. */
	public static final int PREVIEW_PLAYERS = 8;

	/** The most parts the ground can be cut into. */
	public static final int MAX_DIVISIONS = 9;

	/**
	 * The counts that hang on how many play, fixed for one arena from the players it expects: the
	 * ground is cut and the teams made before anybody is inside, so this is a forecast, and anyone
	 * past it joins the smallest team.
	 */
	public void settle(int players) {
		if (teamsBySize()) teams = Math.clamp((players + teamSize - 1) / teamSize, 2, TeamColors.MAX);
		teamSize = 0;
		if (divideBy == DivideBy.SIDES) divisions = teamsOn() ? teams : Math.clamp(players, 1, MAX_DIVISIONS);
		divideBy = DivideBy.COUNT;
	}

	/** What the arena is actually played for: a team goal only counts with teams, a kill count only with fighting. */
	public Goal activeGoal() {
		if (teamGoal() && !teamsOn() || soloGoal() && teamsOn()) return Goal.TIME;
		// Two fleets, each firing at the other, and two suspects, each hunted by the other side:
		// there is no third side to aim at. Cops and robbers are two sides by name.
		if (twoSided() && teams != 2) return Goal.TIME;
		if (goal == Goal.KILLS && !pvp) return Goal.TIME;
		if (goal == Goal.WAVES && mobStyle != MobStyle.WAVES) return Goal.TIME;
		if (goal == Goal.GAME && justfatlard.pvp_dimensions.arena.Games.game(game) == null) return Goal.TIME;
		return goal;
	}

	/** Whether deaths are counted against lives, whatever the goal. */
	public boolean livesOn() {
		return lives != Lives.OFF;
	}

	/** Lives shared by a team, which needs teams: a free for all counts each player's own. */
	public boolean pooledLives() {
		return lives == Lives.TEAM_POOL && teamsOn();
	}

	/** Lives only matter where a death comes back, so lives bring their players back inside, and so does the horde. */
	public boolean respawnsInside() {
		return deathCapture || livesOn() || hordeOn();
	}

	/** The horde only where it's everyone against the mobs. */
	public boolean hordeOn() {
		return horde && !pvp;
	}

	/** Whether a player can be out of the fight at all: out of lives, or dead where nobody comes back. */
	public boolean canBeOut() {
		return livesOn() || !deathCapture;
	}

	/**
	 * When mobs come steadily: never while they come in waves, and day and night for a goal of mob
	 * kills even if the preset left them off, since there must be something to hunt.
	 */
	public MobTime activeMobs() {
		if (mobStyle != MobStyle.STEADY) return MobTime.OFF;
		return mobs == MobTime.OFF && activeGoal() == Goal.MOBS ? MobTime.ALWAYS : mobs;
	}

	/** How mob kills are counted: each team's only where there are teams. */
	public Scope mobScope() {
		return mobGoalScope == Scope.TEAM && !teamsOn() ? Scope.EVERYONE : mobGoalScope;
	}

	/** Placing and breaking are what some goals are, and adventure mode allows neither. */
	public boolean needsSurvival() {
		Goal active = activeGoal();
		return active == Goal.TAKEOVER || active == Goal.DESTRUCTION || active == Goal.BANK
			|| active == Goal.RACE && (finishStyle == FinishStyle.SKY || finishStyle == FinishStyle.BURIED);
	}

	/**
	 * Whether what a player carries is put aside on the way in. Always, in an arena that makes
	 * things, whatever the preset says, so nothing made there may be carried out; and in tag and hide
	 * and seek, where a map of your own shows where everyone is and an ender pearl outruns them.
	 */
	public boolean isolated() {
		return traversal != Traversal.FREE || makesItems() || chases();
	}

	private static ItemList islandStarter() {
		ItemList list = new ItemList();
		list.add("minecraft:water_bucket", 1);
		list.add("minecraft:lava_bucket", 1);
		list.add("minecraft:oak_sapling", 2);
		list.add("minecraft:bone_meal", 6);
		list.add("minecraft:wheat_seeds", 4);
		list.add("minecraft:bread", 6);
		return list;
	}

	private static ItemList middleLoot() {
		ItemList list = new ItemList();
		list.add("minecraft:iron_sword", 1);
		list.add("minecraft:iron_chestplate", 1);
		list.add("minecraft:bow", 1);
		list.add("minecraft:arrow", 16);
		list.add("minecraft:golden_apple", 2);
		list.add("minecraft:ender_pearl", 2);
		list.add("minecraft:oak_planks", 32);
		return list;
	}

	/** Islands round the ring: one a team, or the preset's count without teams. */
	public int islandCount() {
		return teamsOn() ? teams : Math.max(1, islands);
	}

	/** Where round the ring island {@code i} sits: a team's island where its ground is. */
	public double islandAngle(int i) {
		return teamsOn() ? ringAngle(i) : Math.PI * 2 * i / islandCount() + Math.PI / 4;
	}

	/** Level ground: flat, a maze laid on flat, or islands cut from it. */
	public boolean levelGround() {
		return shape != Shape.NATURAL;
	}

	/** What the maze is walled with: the chosen block, or the ground's own. */
	public String mazeWallBlock() {
		if (!mazeBlock.isEmpty()) return mazeBlock;
		return switch (groundWorld()) {
			case OVERWORLD -> "minecraft:stone_bricks";
			case NETHER -> "minecraft:nether_bricks";
			case END -> "minecraft:purpur_block";
		};
	}

	/** The world whose stone, fluid and surface blocks the ground is made of. */
	public World groundWorld() {
		return switch (ground) {
			case OWN -> world;
			case OVERWORLD -> World.OVERWORLD;
			case NETHER -> World.NETHER;
			case END -> World.END;
		};
	}

	/** Natural Nether ground: a cave under a roof, found and stood on differently from open ground. */
	public boolean roofed() {
		return world == World.NETHER && shape == Shape.NATURAL;
	}

	public MobLevel mobLevel(String kind) {
		return mobLevels.getOrDefault(kind, mobDefault);
	}

	public void setMobLevel(String kind, MobLevel level) {
		if (level == mobDefault) mobLevels.remove(kind);
		else mobLevels.put(kind, level);
	}

	/** Every kind at one level. */
	public void setAllMobs(MobLevel level) {
		mobDefault = level;
		mobLevels.clear();
	}

	/** Whether any kind of this world's mobs is switched on at all. */
	public boolean anyMobKind() {
		for (String kind : MobKinds.of(world)) if (mobLevel(kind) != MobLevel.OFF) return true;
		return false;
	}

	/** Whether this preset builds each team a base, or one for everyone against the mobs. */
	public boolean basesOn() {
		return teamBases != BaseStyle.NONE && (teamsOn() || !pvp);
	}

	/** Whether any mobs come at all: steadily, for a hunt, or in waves. */
	public boolean mobsCome() {
		return activeMobs() != MobTime.OFF || mobStyle != MobStyle.STEADY;
	}

	/** Whether it is creative at any point: anything could be made then, so nothing may be carried out. */
	public boolean creative() {
		return gameMode == GameRule.CREATIVE || modeChanges.stream().anyMatch(change -> change.mode == GameRule.CREATIVE);
	}

	/** How many creatures, boats and minecarts it holds in this mode, or 0 for no limit. Another mod's game keeps its own numbers. */
	public int entityLimit(GameRule now) {
		if (activeGoal() == Goal.GAME) return 0;
		return entityCap >= 0 ? entityCap : now == GameRule.CREATIVE ? CREATIVE_ENTITIES : 0;
	}

	/** Whether it is custom at any point, so its powers are set. */
	public boolean customUsed() {
		return gameMode == GameRule.CUSTOM || modeChanges.stream().anyMatch(change -> change.mode == GameRule.CUSTOM);
	}

	/** Whether endless blocks are ever in play: put down and broken, they are as many as anyone likes. */
	public boolean endless() {
		return customUsed() && !endlessBlocks.isEmpty();
	}

	/** Whether things can be had for nothing at any point, so nothing may be carried out. */
	public boolean makesItems() {
		return creative() || endless();
	}

	/** Whether the rewards shortlist lets anything out: never from an arena that makes things. */
	public boolean rewardsOut() {
		return traversal == Traversal.REWARDS && !makesItems();
	}

	public ItemList bonus(KillType type) {
		return killBonus.computeIfAbsent(type, key -> new ItemList());
	}

	public ItemList featReward(Feat feat) {
		return featRewards.computeIfAbsent(feat, key -> new ItemList());
	}

	/** Which of the fixed team colours team {@code index} wears. */
	public TeamColors.Colour teamColour(int index) {
		return TeamColors.of(index);
	}

	/** The block a division wall shows on team {@code index}'s side. */
	public String teamWallBlock(int index) {
		String chosen = teamWallBlocks.get(index);
		return chosen != null ? chosen : teamColour(index).glass();
	}
}
