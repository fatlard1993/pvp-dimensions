package justfatlard.pvp_dimensions.preset;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The kinds of match a new preset can start from: each fills in the settings that make that game
 * work together, so a new preset begins as something playable rather than a list of defaults to
 * reconcile. Everything stays editable after.
 *
 * <p>They come in families, and no two are the same game with one setting flipped: each is a
 * different shape of match, and between them they use everything the mod can do.
 */
public enum Kinds {
	// --- Everyone for themselves ---
	DEATHMATCH(Family.FREE_FOR_ALL, "Deathmatch", "minecraft:iron_sword", "First to ten kills", p -> {
		p.goal = Preset.Goal.KILLS;
		p.killTarget = 10;
		p.lifeMinutes = 15;
		p.size = 5;
		p.killBonus.put(Preset.KillType.DOUBLE_KILL, items("minecraft:golden_apple", 1));
		p.killBonus.put(Preset.KillType.LONG_SHOT, items("minecraft:arrow", 8));
	}),
	LAST_STAND(Family.FREE_FOR_ALL, "Last stand", "minecraft:totem_of_undying", "One life each, last standing", p -> {
		p.goal = Preset.Goal.TIME;
		p.lives = Preset.Lives.PLAYER;
		p.livesCount = 1;
		p.endWhenOneSideLeft = true;
		p.borderShrink = 50;
		p.lifeMinutes = 10;
		p.size = 5;
		p.featRewards.put(Preset.Feat.SURVIVOR, items("minecraft:golden_apple", 1));
	}),
	KING_OF_THE_HILL(Family.FREE_FOR_ALL, "King of the hill", "minecraft:gold_block", "Hold the hill; it moves about", p -> {
		p.goal = Preset.Goal.HILL;
		p.hillTarget = 3;
		p.hillMoves = 3;
		p.goalCompass = true;
		p.lifeMinutes = 15;
		p.size = 5;
		p.featRewards.put(Preset.Feat.HILL_MINUTE, items("minecraft:golden_carrot", 2));
	}),
	RACE(Family.FREE_FOR_ALL, "Race", "minecraft:emerald_block", "First up the middle tower", p -> {
		p.goal = Preset.Goal.RACE;
		p.finishStyle = Preset.FinishStyle.TOWER;
		p.goalCompass = true;
		p.lifeMinutes = 10;
		p.size = 5;
	}),

	CART_CROSSING(Family.FREE_FOR_ALL, "Cart crossing", "minecraft:minecart", "Dodge the minecarts to the far side", p -> {
		p.goal = Preset.Goal.RACE;
		p.finishStyle = Preset.FinishStyle.CROSSING;
		// It would stand outside the course's walls, where nobody racing can walk to it.
		p.exitPortal = false;
		p.gameMode = Preset.GameRule.ADVENTURE;
		p.pvp = false;
		p.shape = Preset.Shape.FLAT;
		p.lifeMinutes = 10;
		p.size = 4;
	}),

	KEEP_AWAY(Family.FREE_FOR_ALL, "Keep-away", "minecraft:white_wool", "The ball is yours till it's taken", p -> {
		ballGame(p);
		p.goal = Preset.Goal.KEEPAWAY;
		p.keepTarget = 2;
		p.ballBlock = "minecraft:white_wool";
		p.size = 3;
	}),
	HOT_POTATO(Family.FREE_FOR_ALL, "Hot potato", "minecraft:flint_and_steel", "Stuck on your head: hit somebody to pass it", p -> {
		ballGame(p);
		p.goal = Preset.Goal.POTATO;
		p.size = 3;
		p.lifeMinutes = 15;
	}),
	TAG(Family.FREE_FOR_ALL, "Tag", "minecraft:leather_boots", "Get caught and you're it too", p -> {
		chase(p);
		p.goal = Preset.Goal.TAG;
		p.shape = Preset.Shape.FLAT;
		p.biome = "minecraft:forest";
		p.size = 3;
	}),
	HIDE_AND_SEEK(Family.FREE_FOR_ALL, "Hide and seek", "minecraft:spyglass", "Hide in a village; the found come looking too", p -> {
		chase(p);
		p.goal = Preset.Goal.HIDE_AND_SEEK;
		p.nameTags = Preset.NameTags.HIDDEN;
		p.spawn = Preset.Spawn.CENTER;
		p.structures = justfatlard.pvp_dimensions.world.Structures.Mode.PLACE;
		p.structureList.add("minecraft:village_plains");
		p.size = 6;
	}),
	GOLF(Family.FREE_FOR_ALL, "Golf", "minecraft:red_wool", "Five holes over the hills", p -> {
		ballGame(p);
		p.goal = Preset.Goal.GOLF;
		p.golfHoles = 5;
		p.ballBlock = "minecraft:dirt";
		p.shape = Preset.Shape.NATURAL;
		p.size = 6;
		p.lifeMinutes = 20;
	}),
	SKY_ISLANDS(Family.FREE_FOR_ALL, "Sky islands", "minecraft:grass_block", "An island each over the void; last one standing", p -> {
		islands(p);
		p.lives = Preset.Lives.PLAYER;
		p.livesCount = 1;
		p.endWhenOneSideLeft = true;
		p.lifeMinutes = 20;
		p.featRewards.put(Preset.Feat.SURVIVOR, items("minecraft:golden_apple", 1));
	}),

	// --- Side against side ---
	TEAM_BATTLE(Family.TEAMS, "Team battle", "minecraft:shield", "Two teams, kits to pick, a wall", p -> {
		teams(p);
		p.goal = Preset.Goal.KILLS;
		p.killTarget = 20;
		p.divideBy = Preset.DivideBy.SIDES;
		p.wallsFall = 1;
		p.wallsHold = true;
		loadouts(p);
	}),
	CAPTURE_THE_FLAG(Family.TEAMS, "Capture the flag", "minecraft:white_banner", "Two teams, three captures win", p -> {
		teams(p);
		p.goal = Preset.Goal.CTF;
		p.captures = 3;
		p.divideBy = Preset.DivideBy.SIDES;
		p.wallsFall = 2;
		p.size = 6;
		p.lifeMinutes = 20;
		p.featRewards.put(Preset.Feat.CAPTURE, items("minecraft:golden_apple", 2));
		p.killBonus.put(Preset.KillType.CARRIER, items("minecraft:golden_apple", 1));
	}),
	BASE_RAID(Family.TEAMS, "Base raid", "minecraft:tnt", "Break their base, keep yours", p -> {
		teams(p);
		p.goal = Preset.Goal.DESTRUCTION;
		p.divideBy = Preset.DivideBy.SIDES;
		p.wallsFall = 3;
		p.lifeMinutes = 20;
	}),
	ISLAND_WARS(Family.TEAMS, "Island wars", "minecraft:oak_planks", "An island a team; bridge over and knock them off", p -> {
		teams(p);
		islands(p);
		p.islandSize = 8;
		p.lives = Preset.Lives.TEAM_POOL;
		p.livesCount = 6;
		p.endWhenOneSideLeft = true;
		p.lifeMinutes = 25;
		p.featRewards.put(Preset.Feat.SURVIVOR, items("minecraft:golden_apple", 1));
	}),
	COLOUR_WAR(Family.TEAMS, "Colour war", "minecraft:red_terracotta", "Cover the ground in your colour", p -> {
		teams(p);
		p.goal = Preset.Goal.TAKEOVER;
		p.lifeMinutes = 10;
		p.size = 5;
		p.shape = Preset.Shape.FLAT;
	}),
	BANKING(Family.TEAMS, "Banking", "minecraft:emerald", "Dig, gather, steal; richest wins", p -> {
		teams(p);
		p.goal = Preset.Goal.BANK;
		p.teamBases = Preset.BaseStyle.FORT;
		p.goalCompass = true;
		p.lifeMinutes = 20;
		p.size = 6;
	}),
	SOCCER(Family.TEAMS, "Soccer", "minecraft:sulfur_cube_bucket", "Kick the cube into their goal", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.SOCCER;
		p.goalTarget = 5;
		p.size = 4;
	}),
	POOL(Family.TEAMS, "Pool", "minecraft:coal_block", "Clear your colour, then sink the 8", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.POOL;
		p.lifeMinutes = 20;
		p.size = 3;
	}),
	GUESS_WHO(Family.TEAMS, "Guess who", "minecraft:name_tag", "Sixteen suspects, one yes-or-no at a time", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.GUESS_WHO;
		p.lifeMinutes = 20;
		p.size = 4;
	}),
	BATTLESHIP(Family.TEAMS, "Battleship", "minecraft:target", "Two hidden fleets, a square at a time", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.BATTLESHIP;
		p.lifeMinutes = 25;
		p.size = 4;
	}),
	COPS_AND_ROBBERS(Family.TEAMS, "Cops and robbers", "minecraft:iron_bars", "Jail them all, or pull the heist", p -> {
		teams(p);
		// Played the way the ball games are: tag, not a fight. Nobody is hurt, nobody digs or
		// builds, and level ground leaves nowhere to hole up but behind what grows on it.
		p.pvp = false;
		p.gameMode = Preset.GameRule.ADVENTURE;
		p.shape = Preset.Shape.FLAT;
		p.goal = Preset.Goal.COPS_AND_ROBBERS;
		p.heistItem = "minecraft:gold_ingot";
		p.heistTarget = 15;
		p.entryKit = Kit.dressed(List.of(stack("minecraft:cooked_beef", 8)));
		p.lifeMinutes = 10;
		p.size = 5;
	}),
	BOWLING(Family.TEAMS, "Bowling", "minecraft:white_concrete_powder", "A lane a team, ten frames", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.BOWLING;
		p.lifeMinutes = 20;
		p.size = 3;
	}),
	CONNECT_FOUR(Family.TEAMS, "Connect four", "minecraft:red_concrete", "Four in a row, first to three games", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.CONNECT_FOUR;
		p.lifeMinutes = 15;
		p.size = 2;
	}),
	CODE_BREAKING(Family.TEAMS, "Code breaking", "minecraft:bell", "Crack four colours in ten tries", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.MASTERMIND;
		p.lifeMinutes = 20;
		p.size = 3;
	}),
	MEMORY(Family.TEAMS, "Memory", "minecraft:white_concrete", "Thirty-six cards, eighteen pairs", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.MEMORY;
		p.lifeMinutes = 15;
		p.size = 2;
	}),
	MINESWEEPER(Family.TEAMS, "Minesweeper", "minecraft:tnt", "Clear your field before they clear theirs", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.MINESWEEPER;
		p.lifeMinutes = 15;
		p.size = 3;
	}),
	PUSH_THE_BALL(Family.TEAMS, "Push the ball", "minecraft:iron_block", "An iron ball, shoved over their line", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.SOCCER;
		p.goalShape = Preset.GoalShape.LINE;
		p.goalTarget = 3;
		p.ballBlock = "minecraft:iron_block";
		p.size = 4;
	}),
	DODGEBALL(Family.TEAMS, "Dodgeball", "minecraft:hay_block", "Three balls, kicked at each other", p -> {
		teams(p);
		ballGame(p);
		p.goal = Preset.Goal.HITS;
		p.hitKind = Preset.HitKind.BALL;
		p.hitTarget = 25;
		p.ballCount = 3;
		p.ballBlock = "minecraft:hay_block";
		p.size = 3;
	}),
	FORTIFY(Family.TEAMS, "Fortify then fight", "minecraft:scaffolding", "Build five minutes, then fight", p -> {
		teams(p);
		p.goal = Preset.Goal.KILLS;
		p.killTarget = 15;
		p.gameMode = Preset.GameRule.CREATIVE;
		p.modeChanges.add(change(5, Preset.GameRule.SURVIVAL));
		p.divideBy = Preset.DivideBy.SIDES;
		p.wallsFall = 5;
		p.wallsHold = true;
		p.lifeMinutes = 25;
		p.size = 6;
	}),

	// --- Together against the mobs ---
	HUNT(Family.MOBS, "Hunt", "minecraft:bow", "Together against thirty mobs", p -> {
		p.pvp = false;
		p.goal = Preset.Goal.MOBS;
		p.mobGoalCount = 30;
		p.mobs = Preset.MobTime.ALWAYS;
		p.mobRarity = Preset.Rarity.COMMON;
		for (String kind : List.of("minecraft:zombie", "minecraft:husk", "minecraft:skeleton", "minecraft:spider", "minecraft:creeper")) {
			p.setMobLevel(kind, Preset.MobLevel.NORMAL);
		}
		p.lives = Preset.Lives.PLAYER;
		p.lifeMinutes = 20;
	}),
	BIG_GAME(Family.MOBS, "Big game", "minecraft:zombie_head", "Three giants to bring down", p -> {
		p.pvp = false;
		p.goal = Preset.Goal.MOBS;
		p.mobGoalKind = "minecraft:giant";
		p.mobGoalCount = 3;
		p.mobs = Preset.MobTime.ALWAYS;
		p.mobRarity = Preset.Rarity.RARE;
		p.setMobLevel("minecraft:giant", Preset.MobLevel.NORMAL);
		p.setMobLevel("minecraft:ravager", Preset.MobLevel.NORMAL);
		p.lives = Preset.Lives.PLAYER;
		p.livesCount = 5;
		p.lifeMinutes = 20;
		p.size = 6;
		p.featRewards.put(Preset.Feat.BIG_GAME, items("minecraft:diamond", 2));
	}),
	HOLD_THE_LINE(Family.MOBS, "Hold the line", "minecraft:crossbow", "Survive three waves of mobs", p -> {
		p.pvp = false;
		p.mobStyle = Preset.MobStyle.WAVES;
		p.goal = Preset.Goal.WAVES;
		p.lives = Preset.Lives.PLAYER;
		p.lifeMinutes = 30;
		p.featRewards.put(Preset.Feat.WAVE_CLEARED, items("minecraft:cooked_beef", 4));
		p.featRewards.put(Preset.Feat.FLAWLESS_WAVE, items("minecraft:golden_apple", 1));
	}),
	INFECTION(Family.MOBS, "Infection", "minecraft:rotten_flesh", "Waves; whoever falls rises", p -> {
		p.pvp = false;
		p.mobStyle = Preset.MobStyle.WAVES;
		p.goal = Preset.Goal.WAVES;
		p.lives = Preset.Lives.PLAYER;
		p.livesCount = 1;
		p.horde = true;
		p.teamBases = Preset.BaseStyle.FORT;
		p.lifeMinutes = 30;
	}),

	// --- The rest ---
	PINATA_PARTY(Family.OTHER, "Pinata party", "minecraft:firework_rocket", "Pinatas, three at a time", p -> {
		p.goal = Preset.Goal.TIME;
		p.pinata = Preset.PinataMode.EVERY;
		p.pinataMinutes = 2;
		p.pinataCount = 3;
		p.pinataRegardless = true;
		p.lifeMinutes = 10;
		p.size = 4;
	}, () -> Fields.PINATA_INSTALLED),
	CASTAWAYS(Family.OTHER, "Castaways", "minecraft:oak_sapling", "One island for everyone, the void, and the night", p -> {
		islands(p);
		p.pvp = false;
		p.spawn = Preset.Spawn.CENTER;
		p.mobs = Preset.MobTime.NIGHT;
		p.islands = 4;
		p.islandSize = 4;
		// Everyone starts in the middle with what it takes to grow; the islands round it hold what's worth the trip.
		p.middleChest = p.islandChest;
		p.islandChest = new ItemList();
		p.islandChest.add("minecraft:iron_ingot", 6);
		p.islandChest.add("minecraft:melon_seeds", 2);
		p.islandChest.add("minecraft:sugar_cane", 2);
		p.islandChest.add("minecraft:cactus", 1);
		p.difficultyGrows = Preset.Grows.SLOWLY;
		p.lifeMinutes = 45;
	}),
	ONE_CHUNK(Family.OTHER, "One chunk", "minecraft:grass_block", "A single chunk all the way down, alone in the void", p -> {
		p.pvp = false;
		p.size = 8;
		p.groundChunks = 1;
		p.depth = 0;
		p.bedrock = Preset.Bedrock.BOTTOM;
		p.spawn = Preset.Spawn.CENTER;
		p.mobs = Preset.MobTime.NIGHT;
		p.difficultyGrows = Preset.Grows.SLOWLY;
		p.lifeMinutes = 0;
	}),
	BUILD(Family.OTHER, "Build", "minecraft:bricks", "Creative, no harm, no clock", p -> {
		p.pvp = false;
		p.gameMode = Preset.GameRule.CREATIVE;
		p.lifeMinutes = 0;
		p.waitingRoom = false;
		p.shape = Preset.Shape.FLAT;
		p.flatFeatures = false;
		p.size = 8;
		p.forUsers = false;
	}),
	BLANK(Family.OTHER, "Blank", "minecraft:writable_book", "Nothing chosen yet", p -> {});

	/** The families the kinds are shown in, in order. */
	public enum Family {
		FREE_FOR_ALL("Everyone for themselves"),
		TEAMS("Side against side"),
		MOBS("Together against the mobs"),
		OTHER("The rest");

		public final String label;

		Family(String label) {
			this.label = label;
		}
	}

	public final Family family;
	public final String label;
	public final String icon;
	public final String about;
	private final Consumer<Preset> fill;
	private final java.util.function.BooleanSupplier shown;

	Kinds(Family family, String label, String icon, String about, Consumer<Preset> fill) {
		this(family, label, icon, about, fill, () -> true);
	}

	Kinds(Family family, String label, String icon, String about, Consumer<Preset> fill, java.util.function.BooleanSupplier shown) {
		this.family = family;
		this.label = label;
		this.icon = icon;
		this.about = about;
		this.fill = fill;
		this.shown = shown;
	}

	/** Whether this kind can be played on this server: some want a mod that may not be here. */
	public boolean here() {
		return shown.getAsBoolean();
	}

	/** A new preset of this kind, named for it. */
	public Preset make() {
		Preset preset = new Preset();
		preset.name = label;
		preset.icon = icon;
		fill.accept(preset);
		return preset;
	}

	private static void teams(Preset p) {
		p.mode = Preset.Mode.TEAMS;
		p.teams = 2;
		p.spawn = Preset.Spawn.TEAM;
		p.nameTags = Preset.NameTags.TEAMMATES;
	}

	/** Islands over the void, bare but for the tree and chest each starts with. */
	private static void islands(Preset p) {
		p.shape = Preset.Shape.ISLANDS;
		p.flatFeatures = false;
		p.size = 8;
	}

	/** Played with a ball, not weapons: nobody hurts anybody, nobody digs, and the ground is level. */
	private static void ballGame(Preset p) {
		p.pvp = false;
		p.gameMode = Preset.GameRule.ADVENTURE;
		p.shape = Preset.Shape.FLAT;
		p.lifeMinutes = 10;
	}

	/**
	 * Played on foot with nothing in hand: nobody hurts anybody, nobody digs, and the turns are the
	 * clock. No exit portal, which somebody running or hiding would go through by mistake.
	 */
	private static void chase(Preset p) {
		p.pvp = false;
		p.gameMode = Preset.GameRule.ADVENTURE;
		p.entryKit = new Kit();
		p.lifeMinutes = 0;
		p.exitPortal = false;
	}

	/** Three kits to pick between, picked again on every death. */
	private static void loadouts(Preset p) {
		p.firstLoadout = "Soldier";
		p.entryKit = Kit.dressed(List.of(stack("minecraft:iron_sword", 1), stack("minecraft:shield", 1),
			stack("minecraft:iron_helmet", 1), stack("minecraft:iron_chestplate", 1), stack("minecraft:cooked_beef", 8)));
		p.loadouts.add(loadout("Archer", Kit.dressed(List.of(stack("minecraft:bow", 1), stack("minecraft:arrow", 32),
			stack("minecraft:stone_sword", 1), stack("minecraft:leather_helmet", 1), stack("minecraft:leather_chestplate", 1),
			stack("minecraft:cooked_beef", 8)))));
		p.loadouts.add(loadout("Builder", Kit.dressed(List.of(stack("minecraft:stone_axe", 1), stack("minecraft:cobblestone", 64),
			stack("minecraft:oak_planks", 32), stack("minecraft:iron_helmet", 1), stack("minecraft:chainmail_chestplate", 1),
			stack("minecraft:cooked_beef", 8)))));
		p.loadoutRepick = true;
	}

	private static Preset.Loadout loadout(String name, Kit kit) {
		Preset.Loadout made = new Preset.Loadout();
		made.name = name;
		made.kit = kit;
		return made;
	}

	private static Preset.ModeChange change(int minute, Preset.GameRule mode) {
		Preset.ModeChange made = new Preset.ModeChange();
		made.minute = minute;
		made.mode = mode;
		return made;
	}

	private static ItemStack stack(String id, int count) {
		return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id))
			.map(item -> new ItemStack(item, count)).orElse(ItemStack.EMPTY);
	}

	private static ItemList items(String id, int count) {
		ItemList list = new ItemList();
		ItemStack stack = stack(id, count);
		if (!stack.isEmpty()) list.add(stack);
		return list;
	}
}
