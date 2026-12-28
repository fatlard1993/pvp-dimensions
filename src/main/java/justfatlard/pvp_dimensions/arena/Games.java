package justfatlard.pvp_dimensions.arena;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.DialogApi;
import justfatlard.pandorical.api.ModPageApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.npc.Npc;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.ArenaGround;
import justfatlard.pvp_dimensions.api.ArenaRule;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import justfatlard.pvp_dimensions.onboarding.DemoFiles;
import justfatlard.pvp_dimensions.onboarding.Demos;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Other mods' games and rules: found by their entrypoints, offered in the editor beside the built-in
 * goals, and called by the arena at the moments the built-in games are. Each running arena that
 * plays one gets a {@link GameRun}, the parts of an arena a game is built from.
 */
public final class Games {
	private Games() {}

	/** Where a game's starting preset sits in its mod's jar, by the path of its id. */
	private static final String KIND_FOLDER = "pvp-dimensions/games/";

	private record Found<T>(T part, ModContainer mod) {}

	private static @Nullable Map<String, Found<ArenaRule>> rules;
	private static @Nullable Map<String, Found<ArenaGame>> games;
	private static Map<String, ArenaGround> grounds = Map.of();
	private static final String GROUND_FOLDER = "pvp-dimensions/ground";
	private static Map<String, Preset> kinds = Map.of();
	/** Each part's settings that passed {@link #validSettings}, by the part's id. */
	private static final Map<String, List<Setting>> settings = new HashMap<>();

	private static final Map<String, Run> runs = new HashMap<>();
	private static final Map<String, Long> lastTick = new HashMap<>();
	/** The level a game played alone was asked to start at, by the id of its arena while it is made. */
	private static final Map<String, Integer> firstLevels = new HashMap<>();

	// --- Found ---

	private static synchronized void find() {
		if (games != null) return;
		Map<String, Found<ArenaGame>> foundGames = new LinkedHashMap<>();
		Map<String, Found<ArenaRule>> foundRules = new LinkedHashMap<>();
		for (var entry : FabricLoader.getInstance().getEntrypointContainers(ArenaGame.ENTRYPOINT, ArenaGame.class)) {
			try {
				ArenaGame game = entry.getEntrypoint();
				if (valid(game.id(), entry.getProvider(), foundGames.keySet())) {
					foundGames.put(game.id(), new Found<>(game, entry.getProvider()));
					settings.put(game.id(), validSettings(game, entry.getProvider()));
				}
			} catch (RuntimeException | LinkageError e) {
				PvpDimensions.LOGGER.error("{}'s game could not be loaded and is left out", entry.getProvider().getMetadata().getId(), e);
			}
		}
		for (var entry : FabricLoader.getInstance().getEntrypointContainers(ArenaRule.ENTRYPOINT, ArenaRule.class)) {
			try {
				ArenaRule rule = entry.getEntrypoint();
				if (valid(rule.id(), entry.getProvider(), foundRules.keySet())) {
					foundRules.put(rule.id(), new Found<>(rule, entry.getProvider()));
					settings.put(rule.id(), validSettings(rule, entry.getProvider()));
				}
			} catch (RuntimeException | LinkageError e) {
				PvpDimensions.LOGGER.error("{}'s rule could not be loaded and is left out", entry.getProvider().getMetadata().getId(), e);
			}
		}
		Map<String, ArenaGround> foundGrounds = new LinkedHashMap<>();
		for (var entry : FabricLoader.getInstance().getEntrypointContainers(ArenaGround.ENTRYPOINT, ArenaGround.class)) {
			try {
				ArenaGround ground = entry.getEntrypoint();
				if (valid(ground.id(), entry.getProvider(), foundGrounds.keySet())) foundGrounds.put(ground.id(), ground);
			} catch (RuntimeException | LinkageError e) {
				PvpDimensions.LOGGER.error("{}'s ground could not be loaded and is left out", entry.getProvider().getMetadata().getId(), e);
			}
		}
		grounds = foundGrounds;
		rules = foundRules;
		games = foundGames;
		if (!foundGames.isEmpty() || !foundRules.isEmpty()) {
			PvpDimensions.LOGGER.info("Games from other mods {}, rules {}", foundGames.keySet(), foundRules.keySet());
		}
	}

	/** An id is the declaring mod's: namespaced by it, so two mods never claim one name. */
	private static boolean valid(String id, ModContainer mod, java.util.Set<String> taken) {
		Identifier parsed = Identifier.tryParse(id);
		String modId = mod.getMetadata().getId();
		if (parsed == null || !parsed.getNamespace().equals(modId)) {
			PvpDimensions.LOGGER.error("{} declares a game or rule as {}; its id must be {}:<name>", modId, id, modId);
			return false;
		}
		if (taken.contains(id)) {
			PvpDimensions.LOGGER.error("{} declares {} twice; the second is left out", modId, id);
			return false;
		}
		return true;
	}

	/** A setting's key is namespaced by its mod as an id is, and names one setting across every mod. */
	private static List<Setting> validSettings(ArenaRule part, ModContainer mod) {
		List<Setting> kept = new ArrayList<>();
		String modId = mod.getMetadata().getId();
		for (Setting setting : part.settings()) {
			Identifier parsed = Identifier.tryParse(setting.key());
			boolean taken = settings.values().stream().flatMap(List::stream).anyMatch(other -> other.key().equals(setting.key()))
				|| kept.stream().anyMatch(other -> other.key().equals(setting.key()));
			if (parsed == null || !parsed.getNamespace().equals(modId) || taken) {
				PvpDimensions.LOGGER.error("{}'s setting {} is left out: its key must be {}:<name>, and its own", part.id(), setting.key(), modId);
				continue;
			}
			kept.add(setting);
		}
		return List.copyOf(kept);
	}

	/** The settings a rule or game declares, as far as they are valid. */
	public static List<Setting> settings(ArenaRule part) {
		find();
		return settings.getOrDefault(part.id(), List.of());
	}

	/** Whether the preset has this part on: a rule in its list, or the game it is played for. */
	public static boolean on(Preset preset, ArenaRule part) {
		return part instanceof ArenaGame ? preset.goal == Preset.Goal.GAME && preset.game.equals(part.id()) : preset.rules.contains(part.id());
	}

	/** What the preset says for a setting, or its default where it says nothing that makes sense. */
	public static boolean toggle(Preset preset, Setting.Toggle setting) {
		String kept = preset.settings.get(setting.key());
		return kept == null ? setting.byDefault() : Boolean.parseBoolean(kept);
	}

	public static int number(Preset preset, Setting.Number setting) {
		try {
			int kept = Integer.parseInt(preset.settings.getOrDefault(setting.key(), ""));
			return Math.clamp(kept, setting.min(), setting.max());
		} catch (NumberFormatException e) {
			return setting.byDefault();
		}
	}

	public static String choice(Preset preset, Setting.Choice setting) {
		String kept = preset.settings.get(setting.key());
		return setting.options().stream().anyMatch(option -> option.value().equals(kept)) ? kept : setting.byDefault();
	}

	public static @Nullable ArenaGame game(String id) {
		find();
		Found<ArenaGame> found = games.get(id);
		return found == null ? null : found.part();
	}

	public static @Nullable ArenaRule rule(String id) {
		find();
		Found<ArenaRule> found = rules.get(id);
		return found == null ? null : found.part();
	}

	public static Collection<ArenaGame> games() {
		find();
		return games.values().stream().map(Found::part).toList();
	}

	public static Collection<ArenaRule> rules() {
		find();
		return rules.values().stream().map(Found::part).toList();
	}

	public static @Nullable ArenaGround ground(String id) {
		find();
		return id.isEmpty() ? null : grounds.get(id);
	}

	public static Collection<ArenaGround> grounds() {
		find();
		return List.copyOf(grounds.values());
	}

	/** Where a mod's shipped ground is kept among the saved terrains, by the mod and the folder's own name. */
	public static String groundName(String modId, String name) {
		return justfatlard.pvp_dimensions.world.SavedTerrains.clean(modId + "-" + name);
	}

	/**
	 * Every mod's saved ground out of its jar and among the saved terrains, where the copy there is
	 * missing or from another version of the mod: {@code pvp-dimensions/ground/<name>/}.
	 */
	private static void installGrounds(MinecraftServer server) {
		boolean installed = false;
		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			Optional<Path> folder = mod.findPath(GROUND_FOLDER);
			if (folder.isEmpty() || !Files.isDirectory(folder.get())) continue;
			try (var listed = Files.list(folder.get())) {
				for (Path ground : listed.filter(Files::isDirectory).toList()) {
					String name = groundName(mod.getMetadata().getId(), ground.getFileName().toString().replace("/", ""));
					try {
						installed |= DemoFiles.install(ground, name, mod.getMetadata().getVersion().getFriendlyString());
					} catch (Exception e) {
						PvpDimensions.LOGGER.error("{}'s ground {} could not be installed", mod.getMetadata().getId(), ground.getFileName(), e);
					}
				}
			} catch (Exception e) {
				PvpDimensions.LOGGER.error("{}'s grounds could not be listed", mod.getMetadata().getId(), e);
			}
		}
		if (installed) justfatlard.pvp_dimensions.world.SavedTerrains.load(server);
	}

	/**
	 * The ground's own work on an arena that names it, a slice a tick through the arena jobs, then
	 * {@code done}; straight to {@code done} where there is none, or this server lacks it.
	 */
	static void shape(MinecraftServer server, Arena arena, Runnable done) {
		ArenaGround ground = ground(arena.preset.shaper);
		if (ground == null) {
			done.run();
			return;
		}
		Run run = run(server, arena);
		int[] step = {0};
		Jobs.add(() -> {
			if (arena.phase == Arena.Phase.ENDED) return true;
			boolean finished;
			try {
				finished = ground.shape(run, step[0]++);
			} catch (RuntimeException e) {
				PvpDimensions.LOGGER.error("{}'s ground failed at step {}; the arena opens as it stands", ground.id(), step[0] - 1, e);
				finished = true;
			}
			if (finished) done.run();
			return finished;
		});
	}

	/** The game this arena is played for, or null for a built-in goal. */
	public static @Nullable ArenaGame gameOf(Arena arena) {
		return arena.preset.activeGoal() == Preset.Goal.GAME ? game(arena.preset.game) : null;
	}

	/** The rules turned on in this arena that this server has, then its game: everything to call. */
	private static List<ArenaRule> partsOf(Arena arena) {
		List<ArenaRule> parts = new ArrayList<>();
		for (String id : arena.preset.rules) {
			ArenaRule rule = rule(id);
			if (rule != null) parts.add(rule);
		}
		ArenaGame game = gameOf(arena);
		if (game != null) parts.add(game);
		return parts;
	}

	// --- Starting presets ---

	public static void register() {
		PandoricalApi.npcs().interact().register((npc, player) -> {
			Run.GuideAt guide = Run.GUIDES.get(npc);
			if (guide == null) return InteractionResult.PASS;
			guide.clicked.accept(player);
			return InteractionResult.SUCCESS_SERVER;
		});
		PandoricalApi.modPages().button((player, modId) -> {
			find();
			for (Found<ArenaGame> found : games.values()) {
				ArenaGame game = found.part();
				if (!found.mod().getMetadata().getId().equals(modId) || game.levels() <= 0) continue;
				int solved = Levels.solved(player, game.id());
				return new ModPageApi.Button("Play " + game.name(),
					solved == 0 ? game.about() : solved + " of " + game.levels() + " levels solved", "pvp play " + game.id());
			}
			return null;
		});
	}

	/** Every game's starting preset read from its jar, as the server starts. */
	public static void load(MinecraftServer server) {
		find();
		installGrounds(server);
		Map<String, Preset> read = new HashMap<>();
		for (Found<ArenaGame> found : games.values()) {
			ArenaGame game = found.part();
			Optional<Path> file = found.mod().findPath(KIND_FOLDER + Identifier.parse(game.id()).getPath() + ".json");
			if (file.isEmpty()) continue;
			try {
				JsonObject json = JsonParser.parseString(Files.readString(file.get(), StandardCharsets.UTF_8)).getAsJsonObject();
				Preset preset = Presets.readFile(json);
				// A game's own ground is named by its folder in the game's jar.
				if (preset.source == Preset.Source.SAVED && found.mod().findPath(GROUND_FOLDER + "/" + preset.saved).isPresent()) {
					preset.saved = groundName(found.mod().getMetadata().getId(), preset.saved);
				}
				read.put(game.id(), preset);
			} catch (Exception e) {
				PvpDimensions.LOGGER.error("{}'s starting preset could not be read; it starts from the defaults", game.id(), e);
			}
		}
		kinds = read;
	}

	/** A new preset of this game, from the one its mod ships or the defaults, named for it. */
	public static Preset kind(ArenaGame game) {
		Preset shipped = kinds.get(game.id());
		Preset preset = shipped == null ? new Preset() : Presets.copy(shipped);
		preset.goal = Preset.Goal.GAME;
		preset.game = game.id();
		if (shipped == null) {
			preset.name = game.name();
			preset.icon = game.icon();
		}
		return preset;
	}

	// --- Played alone ---

	/** A fresh arena of this game for this player alone, at this level, or the next they have not solved. */
	public static void play(ServerPlayer player, String id, int level) {
		ArenaGame game = game(id);
		if (game == null || game.levels() <= 0) {
			Say.to(player, "There is no game called " + id + " to play alone");
			return;
		}
		int solved = Levels.solved(player, id);
		int at = level > 0 ? level : Math.min(solved + 1, game.levels());
		if (at > Math.min(solved + 1, game.levels())) {
			Say.to(player, game.levelName(at) + " opens once you solve " + game.levelName(solved + 1));
			return;
		}
		Preset preset = DemoFiles.tame(kind(game));
		preset.name = game.name();
		Arenas.Pending pending = Demos.playAlone(player, id, "game:" + id, preset, game.name());
		if (pending != null) firstLevels.put(pending.id, at);
	}

	/** The levels this player may start, with buttons, for a client without screens or a list in chat. */
	public static void list(ServerPlayer player, String id) {
		ArenaGame game = game(id);
		if (game == null || game.levels() <= 0) {
			Say.to(player, "There is no game called " + id + " to play alone");
			return;
		}
		int solved = Levels.solved(player, id);
		player.sendSystemMessage(Say.line(game.name() + ": " + solved + " of " + game.levels() + " solved").withStyle(net.minecraft.ChatFormatting.BOLD));
		MutableComponent line = Component.empty();
		for (int level = 1; level <= Math.min(solved + 1, game.levels()); level++) {
			if (level > 1) line.append(" ");
			line.append(Say.button(game.levelName(level), "/pvp play " + id + " " + level));
		}
		player.sendSystemMessage(line);
	}

	// --- The arena's moments ---

	static void begin(MinecraftServer server, ServerLevel level, Arena arena) {
		Integer first = firstLevels.remove(arena.id);
		if (first != null) arena.gameData.putInt(Run.FIRST_LEVEL, first);
		for (ArenaRule part : partsOf(arena)) call(part, "begin", () -> part.begin(run(server, arena)));
	}

	/** Every pass of the arena's tick; each part hears it once a second. */
	static void tick(MinecraftServer server, Arena arena, long now) {
		if (now - lastTick.getOrDefault(arena.id, 0L) < 1000L) return;
		lastTick.put(arena.id, now);
		for (ArenaRule part : partsOf(arena)) call(part, "tick", () -> part.tick(run(server, arena)));
	}

	/** Where the arena's game sets this player down, beside their own piece of it; null for the preset's spawn. */
	public static @Nullable BlockPos home(ServerPlayer player, Arena arena) {
		if (arena.preset.activeGoal() != Preset.Goal.GAME) return null;
		ArenaGame game = game(arena.preset.game);
		if (game == null) return null;
		MinecraftServer server = player.level().getServer();
		BlockPos[] home = {null};
		call(game, "home", () -> home[0] = game.home(run(server, arena), player));
		return home[0];
	}

	public static void joined(ServerPlayer player, Arena arena) {
		MinecraftServer server = player.level().getServer();
		for (ArenaRule part : partsOf(arena)) call(part, "joined", () -> part.joined(run(server, arena), player));
	}

	public static void left(ServerPlayer player, Arena arena) {
		MinecraftServer server = player.level().getServer();
		Run.forgetAnswer(player);
		for (ArenaRule part : partsOf(arena)) call(part, "left", () -> part.left(run(server, arena), player));
	}

	static void died(Arena arena, ServerPlayer victim, @Nullable ServerPlayer killer) {
		MinecraftServer server = victim.level().getServer();
		for (ArenaRule part : partsOf(arena)) call(part, "died", () -> part.died(run(server, arena), victim, killer));
	}

	/** A part's answer to a hit by a player inside a live arena: anything but PASS stops it there. */
	public static InteractionResult hit(ServerPlayer attacker, net.minecraft.world.entity.Entity target) {
		Arena arena = live(attacker);
		if (arena == null) return InteractionResult.PASS;
		for (ArenaRule part : partsOf(arena)) {
			InteractionResult[] result = {InteractionResult.PASS};
			call(part, "hit", () -> result[0] = part.hit(run(attacker.level().getServer(), arena), attacker, target));
			if (result[0] != InteractionResult.PASS) return result[0];
		}
		return InteractionResult.PASS;
	}

	static void respawned(ServerPlayer player, Arena arena) {
		MinecraftServer server = player.level().getServer();
		for (ArenaRule part : partsOf(arena)) call(part, "respawned", () -> part.respawned(run(server, arena), player));
	}

	/** The run of the arena this player is playing in, or null for one who is in none, or only watching. */
	public static @Nullable GameRun runOf(ServerPlayer player) {
		Arena arena = Arenas.of(player);
		if (arena == null || arena.phase == Arena.Phase.ENDED) return null;
		Arena.Member member = arena.member(player.getUUID());
		if (member == null || member.watching) return null;
		return run(player.level().getServer(), arena);
	}

	/** The arena this player is in, live and on its ground, and playing rather than watching; or null. */
	private static @Nullable Arena live(ServerPlayer player) {
		Arena arena = Arenas.of(player);
		if (arena == null || arena.phase != Arena.Phase.LIVE || !player.level().dimension().equals(arena.dimension)) return null;
		Arena.Member member = arena.member(player.getUUID());
		return member == null || !member.inside || member.watching ? null : arena;
	}

	static void mobDied(Arena arena, ServerLevel level, net.minecraft.world.entity.LivingEntity mob, @Nullable ServerPlayer killer) {
		for (ArenaRule part : partsOf(arena)) call(part, "mobDied", () -> part.mobDied(run(level.getServer(), arena), mob, killer));
	}

	/** Whether a part took what the player said, so nobody else hears it. */
	public static boolean chat(ServerPlayer player, String message) {
		Arena arena = live(player);
		if (arena == null) return false;
		for (ArenaRule part : partsOf(arena)) {
			boolean[] taken = {false};
			call(part, "chat", () -> taken[0] = part.chat(run(player.level().getServer(), arena), player, message));
			if (taken[0]) return true;
		}
		return false;
	}

	public static InteractionResult useBlock(ServerPlayer player, ServerLevel level, BlockPos pos, InteractionHand hand) {
		Arena arena = Arenas.of(player);
		if (arena == null || arena.phase != Arena.Phase.LIVE || !level.dimension().equals(arena.dimension)) return InteractionResult.PASS;
		for (ArenaRule part : partsOf(arena)) {
			InteractionResult[] result = {InteractionResult.PASS};
			call(part, "useBlock", () -> result[0] = part.useBlock(run(level.getServer(), arena), player, pos, hand));
			if (result[0] != InteractionResult.PASS) return result[0];
		}
		return InteractionResult.PASS;
	}

	static boolean protects(Arena arena, BlockPos pos, @Nullable ServerPlayer breaker) {
		MinecraftServer server = PvpDimensions.server();
		if (server == null) return false;
		for (ArenaRule part : partsOf(arena)) {
			boolean[] kept = {false};
			call(part, "protects", () -> kept[0] = part.protects(run(server, arena), pos, breaker));
			if (kept[0]) return true;
		}
		return false;
	}

	static @Nullable String status(Arena arena, UUID viewer) {
		ArenaGame game = gameOf(arena);
		MinecraftServer server = PvpDimensions.server();
		ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(viewer);
		if (game == null || player == null) return null;
		String[] status = {null};
		call(game, "status", () -> status[0] = game.status(run(server, arena), player));
		return status[0];
	}

	/** What the game wants of this player now, in a line, or null for nothing. */
	static @Nullable String hint(Arena arena, UUID viewer) {
		ArenaGame game = gameOf(arena);
		MinecraftServer server = PvpDimensions.server();
		ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(viewer);
		if (game == null || player == null) return null;
		String[] hint = {null};
		call(game, "hint", () -> hint[0] = game.hint(run(server, arena), player));
		return hint[0];
	}

	static boolean timeUp(MinecraftServer server, Arena arena) {
		ArenaGame game = gameOf(arena);
		if (game == null) return false;
		boolean[] crowned = {false};
		call(game, "timeUp", () -> crowned[0] = game.timeUp(run(server, arena)));
		return crowned[0];
	}

	static void end(Arena arena) {
		MinecraftServer server = PvpDimensions.server();
		if (server != null) for (ArenaRule part : partsOf(arena)) call(part, "end", () -> part.end(run(server, arena)));
		Run.removeGuides(arena.id);
		runs.remove(arena.id);
		lastTick.remove(arena.id);
	}

	public static void stopping() {
		Run.removeAllGuides();
		runs.clear();
		lastTick.clear();
		firstLevels.clear();
	}

	/** A choice made from chat, by a player whose client has no dialog to make it on. */
	public static void answer(ServerPlayer player, int token, int choice) {
		Run.answer(player, token, choice);
	}

	private static Run run(MinecraftServer server, Arena arena) {
		return runs.computeIfAbsent(arena.id, id -> new Run(server, arena));
	}

	/** One part failing is logged and stepped over, never left to stop the arena's tick for everyone. */
	private static void call(ArenaRule part, String what, Runnable call) {
		try {
			call.run();
		} catch (RuntimeException e) {
			PvpDimensions.LOGGER.error("{}'s {} failed", part.id(), what, e);
		}
	}

	// --- The run ---

	static final class Run implements GameRun {
		static final String FIRST_LEVEL = "pvp-dimensions-justfatlard:first_level";
		private static final Map<Npc, GuideAt> GUIDES = new HashMap<>();
		private static final Map<UUID, ChatAnswer> ANSWERS = new HashMap<>();
		private static int answerTokens;

		private final MinecraftServer server;
		private final Arena arena;

		Run(MinecraftServer server, Arena arena) {
			this.server = server;
			this.arena = arena;
		}

		@Override
		public String id() {
			return arena.id;
		}

		@Override
		public ServerLevel level() {
			ServerLevel level = Arenas.level(server, arena);
			if (level == null) throw new IllegalStateException("arena " + arena.id + " has no world");
			return level;
		}

		@Override
		public List<ServerPlayer> players() {
			List<ServerPlayer> players = new ArrayList<>();
			for (Arena.Member member : arena.inside()) {
				if (member.watching) continue;
				ServerPlayer player = server.getPlayerList().getPlayer(member.id);
				if (player != null && player.level().dimension().equals(arena.dimension)) players.add(player);
			}
			return players;
		}

		@Override
		public boolean alone() {
			return !arena.solo.isEmpty();
		}

		@Override
		public int firstLevel() {
			return arena.gameData.getIntOr(FIRST_LEVEL, alone() ? 1 : 0);
		}

		@Override
		public BlockPos center() {
			return arena.footprint().center(arena.surfaceY);
		}

		@Override
		public BlockPos at(int east, int y, int south) {
			return new BlockPos(arena.footprint().minX() + east, y, arena.footprint().minZ() + south);
		}

		@Override
		public int width() {
			return arena.footprint().width();
		}

		@Override
		public int team(ServerPlayer player) {
			Arena.Member member = arena.member(player.getUUID());
			return member == null ? -1 : member.team;
		}

		@Override
		public int teams() {
			return arena.preset.teamsOn() ? arena.preset.teams : 0;
		}

		@Override
		public String teamName(int team) {
			return Teams.teamName(arena, team);
		}

		@Override
		public BlockPos start(int team) {
			return Spawns.teamGround(level(), arena, team);
		}

		@Override
		public int secondsLeft() {
			if (arena.endsAt <= 0) return -1;
			return (int) Math.max(0, (arena.endsAt - System.currentTimeMillis() + 999) / 1000);
		}

		@Override
		public void title(ServerPlayer player, String title, @Nullable String subtitle) {
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 40, 10));
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
				subtitle == null ? Component.empty() : Component.literal(subtitle).withStyle(net.minecraft.ChatFormatting.YELLOW)));
			player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(title)));
		}

		@Override
		public void watch(ServerPlayer player) {
			Arena.Member member = arena.member(player.getUUID());
			if (member == null || !member.inside || member.watching) return;
			member.watching = true;
			player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			Say.to(player, "You're watching now. /pvp leave takes you home");
			Arenas.vault(server).touch();
		}

		@Override
		public void keep(net.minecraft.world.entity.Entity mob) {
			mob.addTag(Mobs.OURS);
		}

		@Override
		public CompoundTag data() {
			Arenas.vault(server).touch();
			return arena.gameData;
		}

		@Override
		public void tell(String words) {
			Arenas.tellInside(server, arena, words);
		}

		@Override
		public @Nullable BlockPos place(String name, int east, int south, int reach, int headroom, boolean guarded) {
			BlockPos asked = at(east, 0, south);
			Layout.Site site = Layout.claim(level(), arena, name, asked.getX(), asked.getZ(), reach, headroom, Layout.Levelling.LAND, guarded);
			return site == null ? null : site.at();
		}

		@Override
		public @Nullable BlockPos placed(String name) {
			Layout.Area area = Layout.find(arena, name);
			return area == null ? null : area.middle();
		}

		@Override
		public void release(String name) {
			Layout.release(level(), arena, name);
		}

		@Override
		public boolean toggle(Setting.Toggle setting) {
			return Games.toggle(arena.preset, setting);
		}

		@Override
		public int number(Setting.Number setting) {
			return Games.number(arena.preset, setting);
		}

		@Override
		public String choice(Setting.Choice setting) {
			return Games.choice(arena.preset, setting);
		}

		@Override
		public void winPlayer(ServerPlayer player, String how) {
			Arena.Member member = arena.member(player.getUUID());
			if (member != null) Goals.winPlayer(server, arena, member, how);
		}

		@Override
		public void winTeam(int team, String how) {
			Goals.winTeam(server, arena, team, how);
		}

		@Override
		public void winTogether(String how) {
			Goals.winTogether(server, arena, how);
		}

		@Override
		public void end(String why) {
			Arenas.end(server, arena, why);
		}

		@Override
		public int solved(ServerPlayer player) {
			return Levels.solved(player, arena.preset.game);
		}

		@Override
		public void solve(ServerPlayer player, int level) {
			Levels.solve(player, arena.preset.game, level);
		}

		// --- Guides ---

		static final class GuideAt implements Guide {
			final Npc npc;
			final String arena;
			final String name;
			final Consumer<ServerPlayer> clicked;

			GuideAt(Npc npc, String arena, String name, Consumer<ServerPlayer> clicked) {
				this.npc = npc;
				this.arena = arena;
				this.name = name;
				this.clicked = clicked;
			}

			@Override
			public void say(ServerPlayer player, String text, List<String> choices, Answer answered) {
				if (PandoricalApi.hasCapability(player, Capabilities.SCREENS)) {
					List<DialogApi.Choice> buttons = new ArrayList<>();
					for (String choice : choices) buttons.add(DialogApi.Choice.of(choice));
					if (buttons.isEmpty()) buttons.add(DialogApi.Choice.of("OK"));
					PandoricalApi.dialogs().open(player, new DialogApi.Dialog(name, text, null, null, null, buttons), (who, index) -> {
						if (!choices.isEmpty() && index >= 0 && index < choices.size() && here()) answered.answered(who, index);
					});
					return;
				}
				Say.to(player, Say.line(name + ": ").withStyle(net.minecraft.ChatFormatting.GOLD).append(Say.line(text)));
				if (choices.isEmpty()) return;
				int token = ++answerTokens;
				ANSWERS.put(player.getUUID(), new ChatAnswer(token, this, choices.size(), answered));
				MutableComponent line = Component.empty();
				for (int i = 0; i < choices.size(); i++) {
					if (i > 0) line.append(" ");
					line.append(Say.button(choices.get(i), "/pvp answer " + token + " " + i));
				}
				player.sendSystemMessage(line);
			}

			@Override
			public void moveTo(BlockPos at, float yaw) {
				npc.snapTo(Vec3.atBottomCenterOf(at), yaw, 0F);
			}

			@Override
			public boolean here() {
				return GUIDES.get(npc) == this && !npc.isRemoved();
			}

			@Override
			public void remove() {
				GUIDES.remove(npc);
				PandoricalApi.npcs().remove(npc);
			}
		}

		private record ChatAnswer(int token, GuideAt guide, int choices, Answer answered) {}

		@Override
		public Guide guide(String name, @Nullable String disguise, BlockPos at, float yaw, Consumer<ServerPlayer> clicked) {
			ServerLevel level = level();
			Npc npc = PandoricalApi.npcs().create(level, Vec3.atBottomCenterOf(at), yaw, handle(), null);
			npc.setShownName(Component.literal(name));
			npc.setLookAtPlayers(true);
			if (disguise != null) {
				Identifier mob = Identifier.tryParse(disguise);
				var type = mob == null ? Optional.<net.minecraft.world.entity.EntityType<?>>empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(mob);
				try {
					type.ifPresent(npc::setDisguise);
				} catch (IllegalArgumentException e) {
					PvpDimensions.LOGGER.warn("A guide cannot be drawn as {}: {}", disguise, e.getMessage());
				}
			}
			GuideAt guide = new GuideAt(npc, arena.id, name, clicked);
			GUIDES.put(npc, guide);
			return guide;
		}

		/** A handle no NPC has: the arena's, and a number past any left behind by a server that stopped mid-game. */
		private String handle() {
			for (int n = 1; ; n++) {
				String handle = "game-" + arena.id + "-" + n;
				if (PandoricalApi.npcs().where(server, handle).isEmpty()
						&& GUIDES.values().stream().noneMatch(guide -> guide.npc.getHandle().equals(handle))) return handle;
			}
		}

		static void removeGuides(String arena) {
			for (GuideAt guide : List.copyOf(GUIDES.values())) if (guide.arena.equals(arena)) guide.remove();
			ANSWERS.values().removeIf(answer -> answer.guide().arena.equals(arena));
		}

		static void removeAllGuides() {
			for (GuideAt guide : List.copyOf(GUIDES.values())) guide.remove();
			ANSWERS.clear();
		}

		static void forgetAnswer(ServerPlayer player) {
			ANSWERS.remove(player.getUUID());
		}

		static void answer(ServerPlayer player, int token, int choice) {
			ChatAnswer pending = ANSWERS.get(player.getUUID());
			if (pending == null || pending.token() != token || choice < 0 || choice >= pending.choices() || !pending.guide().here()) {
				Say.bar(player, "That question has moved on");
				return;
			}
			ANSWERS.remove(player.getUUID());
			pending.answered().answered(player, choice);
		}
	}
}
