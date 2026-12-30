package justfatlard.pvp_dimensions.preset;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.arena.CrossingLanes;
import justfatlard.pvp_dimensions.world.SavedTerrains;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * The saved presets, one file each in {@code config/pvp-dimensions/presets}: a server's, not a
 * world's, so a good arena survives a new map and can be copied to another server by hand.
 *
 * <p>The file on disk is the only copy there is, and it is already the shareable one. There used
 * to be a second folder, {@code shared}, with a second format, and a preset became portable by
 * being exported into it and arrived by being imported out of it. That made copying a preset a
 * three-step job with two places for it to sit, and the two formats drifted: a live preset had no
 * record of what mods it needed, so the check only ran on the way in. Now every preset is written
 * in the portable shape, and moving one between servers is copying a file. Anything left in the
 * old shared folder is adopted on the first load and the folder is left empty behind it.
 *
 * <p>The folder is read once, when the server starts. A file dropped in is a preset from the next
 * start; one taken out is gone from it. That is the whole of what used to be importing, and it is
 * deliberately not watched while running: a preset is read into an arena that then holds its own
 * copy, so re-reading mid-game would only make the menu disagree with the games already running.
 *
 * <p>Items are written with the game's own codec, enchantments and all, which needs the server's
 * registries; so presets load once the server has started and not before.
 */
public final class Presets {
	private Presets() {}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Map<String, Preset> byId = new LinkedHashMap<>();
	/** What each preset names that this server hasn't got; empty for the ones that will run. */
	private static final Map<String, List<String>> lacking = new LinkedHashMap<>();
	private static HolderLookup.@Nullable Provider registries;
	private static @Nullable MinecraftServer running;
	private static final String TERRAIN_SUFFIX = ".terrain";
	/**
	 * Every write and delete of the folder, one after another off the server thread, so a preset
	 * saved then deleted (or saved twice) lands on disk in that order. Only ever replaced on the
	 * server thread; joined when the server stops and before the folder is read.
	 */
	private static CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

	@FunctionalInterface
	private interface FileWork {
		void run() throws IOException;
	}

	public static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("pvp-dimensions").resolve("presets");
	}

	/** Where presets used to have to be exported to; kept only to empty it. */
	private static Path oldSharedFolder() {
		return FabricLoader.getInstance().getConfigDir().resolve("pvp-dimensions").resolve("shared");
	}

	public static void load(MinecraftServer server) {
		settle();
		running = server;
		registries = server.registryAccess();
		adoptOldShared();
		reread();
		if (byId.isEmpty()) {
			Preset first = new Preset();
			first.name = "Skirmish";
			save(null, first);
		}
	}

	/**
	 * Read the folder, whatever is in it: the one time it is asked, at startup, before the server
	 * ticks, which is why it reads on the server thread while saving does not.
	 */
	private static void reread() {
		byId.clear();
		lacking.clear();
		Path folder = folder();
		Set<String> here = running == null ? Set.of() : Needs.namespaces(running);
		try {
			Files.createDirectories(folder);
			try (Stream<Path> files = Files.list(folder)) {
				for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
					String id = file.getFileName().toString().replaceFirst("\\.json$", "");
					try {
						JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
						byId.put(id, readFile(json));
						lacking.put(id, absent(json, here));
						installGround(id, json);
					} catch (Exception e) {
						PvpDimensions.LOGGER.error("Preset {} could not be read and was skipped", file, e);
					}
				}
			}
		} catch (IOException e) {
			PvpDimensions.LOGGER.error("Presets could not be listed", e);
		}
	}

	/**
	 * A preset out of a file, in either shape it can be in.
	 *
	 * <p>Wrapped is what is written now, and what the old shared folder wrote. Bare is what the
	 * live files used to be, and what somebody hand-editing one might leave it as. The wrapper is
	 * spotted by its {@code preset} object rather than its version marker, so a file written by
	 * either of the two old paths reads without knowing which one made it.
	 */
	public static Preset readFile(JsonObject json) {
		return read(bare(json));
	}

	private static JsonObject bare(JsonObject json) {
		return json.has("preset") && json.get("preset").isJsonObject() ? json.getAsJsonObject("preset") : json;
	}

	/** What the file says it needs that this server has not got. */
	private static List<String> absent(JsonObject json, Set<String> here) {
		List<String> missing = new ArrayList<>();
		if (json.has("needs") && json.get("needs").isJsonArray()) {
			for (var mod : json.getAsJsonArray("needs")) {
				if (!here.contains(mod.getAsString())) missing.add(mod.getAsString());
			}
		}
		return missing;
	}

	public static List<Map.Entry<String, Preset>> all() {
		List<Map.Entry<String, Preset>> list = new ArrayList<>(byId.entrySet());
		list.sort(Comparator.comparing(entry -> entry.getValue().name.toLowerCase(Locale.ROOT)));
		return list;
	}

	public static @Nullable Preset get(String id) {
		return byId.get(id);
	}

	/**
	 * What this preset names that the server hasn't got: the mods whose items, mobs or biomes it
	 * uses and which are not installed here.
	 *
	 * <p>Empty for one written on this server, and for one copied in from a server running the
	 * same mods. The check used to run on the way in through the import menu, once per preset ever;
	 * asked at every startup instead, it catches a mod removed since the preset arrived, which the
	 * old one never could.
	 */
	public static List<String> missing(String id) {
		return lacking.getOrDefault(id, List.of());
	}

	public static List<String> ids() {
		return all().stream().map(Map.Entry::getKey).toList();
	}

	/**
	 * Save under the id it was opened from, or a fresh one made from its name.
	 *
	 * @return the id it is saved under
	 */
	public static String save(@Nullable String id, Preset preset) {
		String key = id != null ? id : freshId(preset.name);
		byId.put(key, copy(preset));
		lacking.put(key, List.of());
		justfatlard.pvp_dimensions.arena.LiveRules.apply(key, preset);
		// Made here, where the registries and the preset are safe to read; only the bytes go off the thread.
		String text = GSON.toJson(writeFile(preset));
		Path folder = folder();
		@Nullable Path ground = preset.source == Preset.Source.SAVED && !preset.saved.isEmpty() ? SavedTerrains.folder(preset.saved) : null;
		queue("Preset " + key + " could not be saved", () -> {
			Files.createDirectories(folder);
			writeWhole(folder.resolve(key + ".json"), text);
		});
		if (ground != null) queue("The ground for preset " + key + " could not be kept beside it", () -> keepGround(folder, key, ground));
		return key;
	}

	/** File work put at the end of the line, off the server thread; what it throws is logged as {@code failed}. */
	private static void queue(String failed, FileWork work) {
		writing = writing.thenRunAsync(() -> {
			try {
				work.run();
			} catch (IOException | RuntimeException e) {
				PvpDimensions.LOGGER.error("{}", failed, e);
			}
		}, Util.ioPool());
	}

	/** Every queued write down: when the server stops, and before the folder is read. */
	public static void settle() {
		writing.join();
	}

	/** Through a file beside it moved into place, so a crash mid-write leaves the last save whole. */
	private static void writeWhole(Path file, String text) throws IOException {
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		Files.writeString(temporary, text, StandardCharsets.UTF_8);
		move(temporary, file);
	}

	private static void move(Path from, Path to) throws IOException {
		try {
			Files.move(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/**
	 * The file as it is written: the preset, and what somebody carrying it to another server needs
	 * to know before they find out the hard way.
	 *
	 * <p>This used to be written only by exporting, which meant the copy on disk - the one people
	 * actually pass around - was the one without it. The wrapper costs a few lines in a file
	 * nobody reads by hand and makes every preset portable by simply existing.
	 */
	public static JsonObject writeFile(Preset preset) {
		JsonObject file = new JsonObject();
		file.addProperty("pvp_preset", 1);
		file.addProperty("name", preset.name);
		file.addProperty("made_with", "Minecraft " + SharedConstants.getCurrentVersion().name() + ", PvP Dimensions "
			+ FabricLoader.getInstance().getModContainer(PvpDimensions.MOD_ID)
				.map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("?"));
		JsonArray needed = new JsonArray();
		Needs.needs(preset).forEach(needed::add);
		file.add("needs", needed);
		if (preset.source == Preset.Source.SAVED && !preset.saved.isEmpty()) file.addProperty("terrain", preset.saved);
		file.add("preset", write(preset));
		return file;
	}

	/**
	 * A preset played on saved ground keeps a copy of that ground beside it.
	 *
	 * <p>So the pair of files is the whole preset and copying them is the whole move. Written once
	 * and then left alone: the ground does not change under a preset, and copying it on every edit
	 * would make saving a name change cost megabytes.
	 *
	 * <p>Copied into a folder of its own first and moved into place whole, since a copy cut short
	 * where the finished one goes would be taken for finished and never made again.
	 */
	private static void keepGround(Path folder, String id, Path from) throws IOException {
		Path beside = folder.resolve(id + TERRAIN_SUFFIX);
		if (Files.exists(beside) || !Files.isDirectory(from)) return;
		Path copying = folder.resolve(id + TERRAIN_SUFFIX + ".copying");
		if (Files.exists(copying)) deleteTree(copying);
		Needs.copyTree(from, copying);
		try {
			Files.move(copying, beside, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
		} catch (java.nio.file.AtomicMoveNotSupportedException e) {
			Files.move(copying, beside);
		}
	}

	/**
	 * Ground that arrived with a preset, put where the game looks for ground.
	 *
	 * <p>The other half of keeping it beside the file: a preset copied in from another server
	 * brings its map with it and is playable without anybody being told to go and fetch it. Only
	 * where this server hasn't got ground by that name already - an incoming file does not get to
	 * overwrite a map somebody here has been building on.
	 */
	private static void installGround(String id, JsonObject json) {
		if (running == null || !json.has("terrain")) return;
		String name = json.get("terrain").getAsString();
		if (SavedTerrains.names().contains(name)) return;
		Path beside = folder().resolve(id + TERRAIN_SUFFIX);
		Path into = SavedTerrains.folder(name);
		if (!Files.isDirectory(beside) || into == null) return;
		try {
			Needs.copyTree(beside, into);
			SavedTerrains.load(running);
			PvpDimensions.LOGGER.info("Ground {} came in with preset {}", name, id);
		} catch (IOException e) {
			PvpDimensions.LOGGER.error("The ground that came with preset {} could not be installed", id, e);
		}
	}

	/**
	 * Anything still sitting in the old shared folder becomes a preset here, once.
	 *
	 * <p>Exported presets were real work and deleting the folder without them would throw it away.
	 * They are moved rather than copied, so a second start does not make a second copy of each,
	 * and the empty folder is left behind rather than removed, because something else may have
	 * been put in it.
	 */
	private static void adoptOldShared() {
		Path old = oldSharedFolder();
		if (!Files.isDirectory(old)) return;
		try (Stream<Path> files = Files.list(old)) {
			for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
				String id = file.getFileName().toString().replaceFirst("\\.json$", "");
				Path into = folder().resolve(id + ".json");
				for (int n = 2; Files.exists(into); n++) into = folder().resolve(id + "_" + n + ".json");
				Files.createDirectories(folder());
				Path ground = old.resolve(id + TERRAIN_SUFFIX);
				if (Files.isDirectory(ground)) {
					Needs.copyTree(ground, folder().resolve(
						into.getFileName().toString().replaceFirst("\\.json$", "") + TERRAIN_SUFFIX));
					deleteTree(ground);
				}
				Files.move(file, into);
				PvpDimensions.LOGGER.info("Adopted shared preset {} into the presets folder", id);
			}
		} catch (IOException e) {
			PvpDimensions.LOGGER.error("The old shared folder could not be adopted", e);
		}
	}

	private static void deleteTree(Path root) throws IOException {
		try (Stream<Path> walk = Files.walk(root)) {
			for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
		}
	}

	public static boolean delete(String id) {
		if (byId.remove(id) == null) return false;
		lacking.remove(id);
		Path folder = folder();
		queue("Preset " + id + " could not be deleted", () -> {
			Files.deleteIfExists(folder.resolve(id + ".json"));
			// The ground kept beside it goes too, or the folder fills with the maps of presets
			// nobody has any more.
			Path ground = folder.resolve(id + TERRAIN_SUFFIX);
			if (Files.isDirectory(ground)) deleteTree(ground);
		});
		return true;
	}

	private static String freshId(String name) {
		String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
		if (base.isEmpty()) base = "preset";
		String id = base;
		for (int n = 2; byId.containsKey(id); n++) id = base + "_" + n;
		return id;
	}

	/** A deep copy, by way of the saved form, so nothing is shared with the original. */
	public static Preset copy(Preset preset) {
		return read(write(preset));
	}

	// --- The file ---

	private static RegistryOps<JsonElement> ops() {
		if (registries == null) throw new IllegalStateException("Presets used before the server started");
		return registries.createSerializationContext(JsonOps.INSTANCE);
	}

	public static JsonObject write(Preset p) {
		JsonObject json = new JsonObject();
		json.addProperty("name", p.name);
		json.addProperty("icon", p.icon);
		json.addProperty("for_users", p.forUsers);
		JsonArray adjustable = new JsonArray();
		p.adjustable.forEach(adjustable::add);
		json.add("adjustable", adjustable);

		json.addProperty("traversal", name(p.traversal));
		json.add("rewards", encode(ItemList.CODEC, p.rewards));
		json.add("entry_kit", encode(Kit.CODEC, p.entryKit));
		json.addProperty("death_capture", p.deathCapture);
		json.addProperty("respawn_kit", name(p.respawnKit));
		json.add("respawn_custom", encode(Kit.CODEC, p.respawnCustom));
		json.addProperty("first_loadout", p.firstLoadout);
		JsonArray loadouts = new JsonArray();
		for (Preset.Loadout loadout : p.loadouts) {
			JsonObject entry = new JsonObject();
			entry.addProperty("name", loadout.name);
			entry.add("kit", encode(Kit.CODEC, loadout.kit));
			entry.addProperty("respawn", name(loadout.respawn));
			entry.add("respawn_custom", encode(Kit.CODEC, loadout.respawnCustom));
			entry.addProperty("cap", loadout.cap);
			loadouts.add(entry);
		}
		json.add("loadouts", loadouts);
		json.addProperty("loadout_repick", p.loadoutRepick);
		json.addProperty("caps_per_team", p.capsPerTeam);
		json.add("kill_reward", encode(ItemList.CODEC, p.killReward));
		json.add("mob_kill_reward", encode(ItemList.CODEC, p.mobKillReward));
		JsonObject bonus = new JsonObject();
		p.killBonus.forEach((type, list) -> { if (!list.isEmpty()) bonus.add(name(type), encode(ItemList.CODEC, list)); });
		json.add("kill_bonus", bonus);
		JsonObject feats = new JsonObject();
		p.featRewards.forEach((feat, list) -> { if (!list.isEmpty()) feats.add(name(feat), encode(ItemList.CODEC, list)); });
		json.add("feat_rewards", feats);

		json.addProperty("mode", name(p.mode));
		json.addProperty("teams", p.teams);
		json.addProperty("team_size", p.teamSize);
		json.addProperty("friendly_fire", p.friendlyFire);
		json.addProperty("pvp", p.pvp);
		json.addProperty("waiting_room", p.waitingRoom);
		json.addProperty("late_join", name(p.lateJoin));
		json.addProperty("game_mode", name(p.gameMode));
		json.addProperty("flight", p.flight);
		json.addProperty("instant_breaking", p.instantBreaking);
		json.add("endless_blocks", encode(ItemList.CODEC, p.endlessBlocks));
		json.addProperty("spawn", name(p.spawn));
		json.addProperty("name_tags", name(p.nameTags));
		json.addProperty("exit_portal", p.exitPortal);
		json.addProperty("exit_command", p.exitCommand);
		json.addProperty("sealed", p.sealed);
		json.addProperty("death_compasses", p.deathCompasses);
		json.addProperty("head_lock", p.headLock);
		json.addProperty("last_side", p.endWhenOneSideLeft);

		json.addProperty("goal", name(p.goal));
		if (!p.game.isEmpty()) json.addProperty("game", p.game);
		if (!p.rules.isEmpty()) {
			JsonArray rules = new JsonArray();
			for (String rule : p.rules) rules.add(rule);
			json.add("rules", rules);
		}
		if (!p.settings.isEmpty()) {
			JsonObject settings = new JsonObject();
			p.settings.forEach(settings::addProperty);
			json.add("settings", settings);
		}
		json.addProperty("kill_target", p.killTarget);
		json.addProperty("rounds", p.rounds);
		json.addProperty("hit_target", p.hitTarget);
		json.addProperty("hit_kind", name(p.hitKind));
		json.addProperty("goal_target", p.goalTarget);
		json.addProperty("ball", p.ballBlock);
		json.addProperty("goal_shape", name(p.goalShape));
		json.addProperty("keep_target", p.keepTarget);
		json.addProperty("golf_holes", p.golfHoles);
		json.addProperty("ball_count", p.ballCount);
		json.addProperty("soccer_balls", p.soccerBalls);
		json.addProperty("heist_item", p.heistItem);
		json.addProperty("heist_target", p.heistTarget);
		json.addProperty("tag_style", name(p.tagStyle));
		json.addProperty("tag_seconds", p.tagSeconds);
		json.addProperty("hide_seconds", p.hideSeconds);
		json.addProperty("seek_seconds", p.seekSeconds);
		json.addProperty("lives", name(p.lives));
		json.addProperty("lives_count", p.livesCount);
		json.addProperty("mob_goal_kind", p.mobGoalKind);
		json.addProperty("mob_goal_count", p.mobGoalCount);
		json.addProperty("day_goal", p.dayGoal);
		json.addProperty("mob_goal_scope", name(p.mobGoalScope));
		json.addProperty("captures", p.captures);
		json.addProperty("takeover_percent", p.takeoverPercent);
		json.addProperty("base_size", p.baseSize);
		JsonArray prizes = new JsonArray();
		for (ItemList prize : p.prizes) prizes.add(encode(ItemList.CODEC, prize));
		json.add("prizes", prizes);
		json.addProperty("winners_keep_pack", p.winnersKeepPack);
		json.addProperty("hill_place", name(p.hillPlace));
		json.addProperty("hill_moves", p.hillMoves);
		json.addProperty("hill_target", p.hillTarget);
		json.add("bank_values", encode(ItemList.CODEC, p.bankValues));
		json.addProperty("bank_target", p.bankTarget);
		json.addProperty("finish_place", name(p.finishPlace));
		json.addProperty("finish_style", name(p.finishStyle));
		json.addProperty("crossing_lanes", p.crossingLanes);
		json.addProperty("crossing_pace", name(p.crossingPace));
		json.addProperty("crossing_hit", name(p.crossingHit));
		json.addProperty("crossing_dispensers", p.crossingDispensers);
		json.addProperty("crossing_throws", name(p.crossingThrows));
		json.add("entry_fee", encode(ItemList.CODEC, p.entryFee));
		json.addProperty("fees_to_winners", p.feesToWinners);
		json.addProperty("goal_compass", p.goalCompass);
		json.addProperty("horde", p.horde);
		json.add("horde_kit", encode(Kit.CODEC, p.hordeKit));

		json.addProperty("mobs", name(p.mobs));
		json.addProperty("mob_rarity", name(p.mobRarity));
		json.addProperty("difficulty_grows", name(p.difficultyGrows));
		json.addProperty("mob_style", name(p.mobStyle));
		json.addProperty("zombies_break", p.zombiesBreak);
		JsonArray waves = new JsonArray();
		for (Preset.Wave wave : p.waves) {
			JsonArray mobs = new JsonArray();
			for (Preset.WaveMob mob : wave.mobs) {
				JsonObject entry = new JsonObject();
				entry.addProperty("kind", mob.kind());
				entry.addProperty("per_player", mob.tenths() / 10.0);
				mobs.add(entry);
			}
			JsonObject entry = new JsonObject();
			entry.add("mobs", mobs);
			waves.add(entry);
		}
		json.add("waves", waves);
		json.addProperty("wave_delay", p.waveDelay);
		json.addProperty("wave_break", p.waveBreak);
		json.addProperty("wave_limit", p.waveLimit);
		json.addProperty("after_waves", name(p.afterWaves));
		json.addProperty("mob_default", name(p.mobDefault));
		JsonObject mobLevels = new JsonObject();
		p.mobLevels.forEach((kind, level) -> mobLevels.addProperty(kind, name(level)));
		json.add("mob_levels", mobLevels);

		json.addProperty("life", p.lifeMinutes);
		json.addProperty("border_shrink", p.borderShrink);
		json.addProperty("weather", name(p.weather));
		json.addProperty("weather_later", name(p.weatherLater));
		json.addProperty("weather_after", p.weatherAfter);

		json.addProperty("source", name(p.source));
		json.addProperty("saved", p.saved);
		json.addProperty("size", p.size);
		json.addProperty("world", name(p.world));
		json.addProperty("shape", name(p.shape));
		json.addProperty("maze_layout", name(p.mazeLayout));
		json.addProperty("maze_path", p.mazePath);
		json.addProperty("maze_wall", p.mazeWall);
		json.addProperty("maze_height", p.mazeHeight);
		json.addProperty("maze_loops", p.mazeLoops);
		json.addProperty("maze_block", p.mazeBlock);
		json.addProperty("maze_roof", name(p.mazeRoof));
		json.addProperty("maze_holds", p.mazeHolds);
		json.addProperty("islands", p.islands);
		json.addProperty("island_size", p.islandSize);
		json.addProperty("island_middle", p.islandMiddle);
		json.addProperty("island_start", p.islandStart);
		json.add("island_chest", encode(ItemList.CODEC, p.islandChest));
		json.add("middle_chest", encode(ItemList.CODEC, p.middleChest));
		json.addProperty("biome", p.biome);
		json.addProperty("ground", name(p.ground));
		json.addProperty("depth", p.depth);
		json.addProperty("material", name(p.material));
		json.addProperty("single", p.single);
		JsonObject swaps = new JsonObject();
		p.swaps.forEach(swaps::addProperty);
		json.add("swaps", swaps);
		JsonArray layers = new JsonArray();
		for (Preset.Layer layer : p.layers) {
			JsonObject entry = new JsonObject();
			entry.addProperty("block", layer.block());
			entry.addProperty("percent", layer.percent());
			layers.add(entry);
		}
		json.add("layers", layers);
		json.addProperty("bedrock", name(p.bedrock));
		json.addProperty("structures", name(p.structures));
		if (!p.shaper.isEmpty()) json.addProperty("shaper", p.shaper);
		if (!p.structureList.isEmpty()) {
			JsonArray structureList = new JsonArray();
			p.structureList.forEach(structureList::add);
			json.add("structure_list", structureList);
		}
		json.addProperty("flat_features", p.flatFeatures);
		json.addProperty("divisions", p.divisions);
		json.addProperty("ground_chunks", p.groundChunks);
		json.addProperty("divide_by", name(p.divideBy));
		json.addProperty("division_shape", name(p.divisionShape));
		json.addProperty("division_block", p.divisionBlock);
		json.addProperty("team_walls", p.teamWalls);
		json.addProperty("team_bases", name(p.teamBases));
		json.addProperty("fog", p.fog);
		json.addProperty("entity_cap", p.entityCap);
		json.addProperty("mood", p.mood);
		json.addProperty("hush", p.hush);
		JsonArray play = new JsonArray();
		p.ambiencePlay.forEach(play::add);
		json.add("ambience_play", play);
		JsonArray mute = new JsonArray();
		p.ambienceMute.forEach(mute::add);
		json.add("ambience_mute", mute);
		json.addProperty("chest_access", name(p.chestAccess));
		JsonObject walls = new JsonObject();
		p.teamWallBlocks.forEach((team, block) -> walls.addProperty(String.valueOf(team), block));
		json.add("team_wall_blocks", walls);
		json.addProperty("walls_fall", p.wallsFall);
		json.addProperty("walls_hold", p.wallsHold);
		JsonArray changes = new JsonArray();
		for (Preset.ModeChange change : p.modeChanges) {
			JsonObject entry = new JsonObject();
			entry.addProperty("minute", change.minute);
			entry.addProperty("mode", name(change.mode));
			entry.addProperty("warn", change.warn);
			entry.addProperty("kits", change.kits);
			changes.add(entry);
		}
		json.add("mode_changes", changes);

		json.addProperty("pinata", name(p.pinata));
		json.addProperty("pinata_minutes", p.pinataMinutes);
		json.addProperty("pinata_regardless", p.pinataRegardless);
		json.addProperty("pinata_count", p.pinataCount);
		json.addProperty("pinata_place", name(p.pinataPlace));
		JsonArray loot = new JsonArray();
		for (Preset.PinataLoot entry : p.pinataLoot) {
			JsonObject item = new JsonObject();
			item.addProperty("hits", entry.hits);
			item.add("items", encode(ItemList.CODEC, entry.items));
			loot.add(item);
		}
		json.add("pinata_loot", loot);
		return json;
	}

	/** Anything missing or unreadable keeps the default, so an old file still opens. */
	public static Preset read(JsonObject json) {
		Preset p = new Preset();
		string(json, "name", v -> p.name = v);
		string(json, "icon", v -> p.icon = v);
		bool(json, "for_users", v -> p.forUsers = v);
		p.adjustable = new java.util.TreeSet<>();
		if (json.has("adjustable") && json.get("adjustable").isJsonArray()) {
			for (JsonElement element : json.getAsJsonArray("adjustable")) {
				if (Fields.adjustableKeys().contains(element.getAsString())) p.adjustable.add(element.getAsString());
			}
		}

		p.traversal = choice(json, "traversal", Preset.Traversal.class, p.traversal);
		p.rewards = decode(json, "rewards", ItemList.CODEC, p.rewards);
		p.entryKit = decode(json, "entry_kit", Kit.CODEC, p.entryKit);
		bool(json, "death_capture", v -> p.deathCapture = v);
		p.respawnKit = choice(json, "respawn_kit", Preset.RespawnKit.class, p.respawnKit);
		p.respawnCustom = decode(json, "respawn_custom", Kit.CODEC, p.respawnCustom);
		string(json, "first_loadout", v -> p.firstLoadout = v);
		if (json.has("loadouts") && json.get("loadouts").isJsonArray()) {
			p.loadouts = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("loadouts")) {
				if (!element.isJsonObject()) continue;
				JsonObject entry = element.getAsJsonObject();
				Preset.Loadout loadout = new Preset.Loadout();
				string(entry, "name", v -> loadout.name = v);
				loadout.kit = decode(entry, "kit", Kit.CODEC, loadout.kit);
				loadout.respawn = choice(entry, "respawn", Preset.RespawnKit.class, loadout.respawn);
				loadout.respawnCustom = decode(entry, "respawn_custom", Kit.CODEC, loadout.respawnCustom);
				integer(entry, "cap", v -> loadout.cap = Math.max(0, v));
				p.loadouts.add(loadout);
			}
		}
		bool(json, "loadout_repick", v -> p.loadoutRepick = v);
		bool(json, "caps_per_team", v -> p.capsPerTeam = v);
		p.killReward = decode(json, "kill_reward", ItemList.CODEC, p.killReward);
		p.mobKillReward = decode(json, "mob_kill_reward", ItemList.CODEC, p.mobKillReward);
		p.featRewards = new EnumMap<>(Preset.Feat.class);
		if (json.has("feat_rewards") && json.get("feat_rewards").isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("feat_rewards").entrySet()) {
				Preset.Feat feat = parse(Preset.Feat.class, entry.getKey());
				if (feat != null) p.featRewards.put(feat, decodeElement(entry.getValue(), ItemList.CODEC, new ItemList()));
			}
		}
		p.killBonus = new EnumMap<>(Preset.KillType.class);
		if (json.has("kill_bonus") && json.get("kill_bonus").isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("kill_bonus").entrySet()) {
				Preset.KillType type = parse(Preset.KillType.class, entry.getKey());
				if (type != null) p.killBonus.put(type, decodeElement(entry.getValue(), ItemList.CODEC, new ItemList()));
			}
		}

		p.mode = choice(json, "mode", Preset.Mode.class, p.mode);
		integer(json, "teams", v -> p.teams = Math.max(2, Math.min(TeamColors.MAX, v)));
		integer(json, "team_size", v -> p.teamSize = Math.max(0, Math.min(TeamColors.MAX, v)));
		bool(json, "friendly_fire", v -> p.friendlyFire = v);
		bool(json, "pvp", v -> p.pvp = v);
		bool(json, "waiting_room", v -> p.waitingRoom = v);
		p.lateJoin = choice(json, "late_join", Preset.LateJoin.class, p.lateJoin);
		p.gameMode = choice(json, "game_mode", Preset.GameRule.class, p.gameMode);
		bool(json, "flight", v -> p.flight = v);
		bool(json, "instant_breaking", v -> p.instantBreaking = v);
		p.endlessBlocks = decode(json, "endless_blocks", ItemList.CODEC, p.endlessBlocks);
		p.spawn = choice(json, "spawn", Preset.Spawn.class, p.spawn);
		p.nameTags = choice(json, "name_tags", Preset.NameTags.class, p.nameTags);
		bool(json, "exit_portal", v -> p.exitPortal = v);
		bool(json, "exit_command", v -> p.exitCommand = v);
		bool(json, "sealed", v -> p.sealed = v);
		bool(json, "death_compasses", v -> p.deathCompasses = v);
		integer(json, "head_lock", v -> p.headLock = Math.max(-1, v));
		bool(json, "last_side", v -> p.endWhenOneSideLeft = v);

		p.goal = choice(json, "goal", Preset.Goal.class, p.goal);
		if (json.has("game") && json.get("game").isJsonPrimitive()) p.game = json.get("game").getAsString();
		if (json.has("rules") && json.get("rules").isJsonArray()) {
			p.rules = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("rules")) if (!p.rules.contains(element.getAsString())) p.rules.add(element.getAsString());
		}
		if (json.has("settings") && json.get("settings").isJsonObject()) {
			p.settings = new java.util.TreeMap<>();
			for (var entry : json.getAsJsonObject("settings").entrySet()) {
				if (entry.getValue().isJsonPrimitive()) p.settings.put(entry.getKey(), entry.getValue().getAsString());
			}
		}
		if (justfatlard.pvp_dimensions.rules.FloorIsLava.carryOver(p) && registries != null) justfatlard.pvp_dimensions.rules.FloorIsLava.shoe(p, registries);
		integer(json, "kill_target", v -> p.killTarget = Math.max(0, v));
		integer(json, "rounds", v -> p.rounds = Math.max(1, v));
		integer(json, "hit_target", v -> p.hitTarget = Math.max(0, v));
		p.hitKind = choice(json, "hit_kind", Preset.HitKind.class, p.hitKind);
		integer(json, "goal_target", v -> p.goalTarget = Math.max(0, v));
		string(json, "ball", v -> p.ballBlock = v);
		p.goalShape = choice(json, "goal_shape", Preset.GoalShape.class, p.goalShape);
		integer(json, "keep_target", v -> p.keepTarget = Math.max(0, v));
		integer(json, "golf_holes", v -> p.golfHoles = Math.max(1, v));
		integer(json, "ball_count", v -> p.ballCount = Math.max(1, v));
		integer(json, "soccer_balls", v -> p.soccerBalls = Math.max(1, Math.min(3, v)));
		string(json, "heist_item", v -> p.heistItem = v);
		integer(json, "heist_target", v -> p.heistTarget = Math.max(1, v));
		p.tagStyle = choice(json, "tag_style", Preset.TagStyle.class, p.tagStyle);
		integer(json, "tag_seconds", v -> p.tagSeconds = Math.max(10, v));
		integer(json, "hide_seconds", v -> p.hideSeconds = Math.max(5, v));
		integer(json, "seek_seconds", v -> p.seekSeconds = Math.max(10, v));
		p.lives = choice(json, "lives", Preset.Lives.class, p.lives);
		integer(json, "lives_count", v -> p.livesCount = Math.max(1, v));
		string(json, "mob_goal_kind", v -> p.mobGoalKind = v);
		integer(json, "mob_goal_count", v -> p.mobGoalCount = Math.max(1, v));
		integer(json, "day_goal", v -> p.dayGoal = Math.max(1, v));
		p.mobGoalScope = choice(json, "mob_goal_scope", Preset.Scope.class, p.mobGoalScope);
		integer(json, "captures", v -> p.captures = Math.max(1, v));
		integer(json, "takeover_percent", v -> p.takeoverPercent = Math.max(0, Math.min(100, v)));
		integer(json, "base_size", v -> p.baseSize = Math.max(1, Math.min(7, v)));
		bool(json, "winners_keep_pack", v -> p.winnersKeepPack = v);
		p.hillPlace = choice(json, "hill_place", Preset.MarkerPlace.class, p.hillPlace);
		integer(json, "hill_moves", v -> p.hillMoves = Math.max(0, v));
		integer(json, "hill_target", v -> p.hillTarget = Math.max(0, v));
		p.bankValues = decode(json, "bank_values", ItemList.CODEC, p.bankValues);
		integer(json, "bank_target", v -> p.bankTarget = Math.max(0, v));
		p.finishPlace = choice(json, "finish_place", Preset.MarkerPlace.class, p.finishPlace);
		p.finishStyle = choice(json, "finish_style", Preset.FinishStyle.class, p.finishStyle);
		integer(json, "crossing_lanes", v -> p.crossingLanes = Math.clamp(v, CrossingLanes.FEWEST, CrossingLanes.MOST));
		p.crossingPace = choice(json, "crossing_pace", Preset.CrossingPace.class, p.crossingPace);
		p.crossingHit = choice(json, "crossing_hit", Preset.CrossingHit.class, p.crossingHit);
		integer(json, "crossing_dispensers", v -> p.crossingDispensers = Math.clamp(v, 0, CrossingLanes.MOST));
		p.crossingThrows = choice(json, "crossing_throws", Preset.CrossingThrows.class, p.crossingThrows);
		p.entryFee = decode(json, "entry_fee", ItemList.CODEC, p.entryFee);
		bool(json, "fees_to_winners", v -> p.feesToWinners = v);
		bool(json, "goal_compass", v -> p.goalCompass = v);
		bool(json, "horde", v -> p.horde = v);
		p.hordeKit = decode(json, "horde_kit", Kit.CODEC, p.hordeKit);
		if (json.has("prizes") && json.get("prizes").isJsonArray()) {
			p.prizes = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("prizes")) p.prizes.add(decodeElement(element, ItemList.CODEC, new ItemList()));
		} else {
			// Presets from before there could be more than one prize kept theirs as one list.
			ItemList only = decode(json, "winner_items", ItemList.CODEC, new ItemList());
			if (!only.isEmpty()) p.prizes = new ArrayList<>(List.of(only));
		}

		p.mobs = choice(json, "mobs", Preset.MobTime.class, p.mobs);
		p.mobRarity = choice(json, "mob_rarity", Preset.Rarity.class, p.mobRarity);
		p.difficultyGrows = choice(json, "difficulty_grows", Preset.Grows.class, p.difficultyGrows);
		p.mobStyle = choice(json, "mob_style", Preset.MobStyle.class, p.mobStyle);
		bool(json, "zombies_break", v -> p.zombiesBreak = v);
		if (json.has("waves") && json.get("waves").isJsonArray()) {
			p.waves = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("waves")) {
				Preset.Wave wave = new Preset.Wave();
				JsonObject entry = element.getAsJsonObject();
				if (entry.has("mobs") && entry.get("mobs").isJsonArray()) {
					for (JsonElement mob : entry.getAsJsonArray("mobs")) {
						JsonObject fields = mob.getAsJsonObject();
						if (!fields.has("kind")) continue;
						int tenths = fields.has("per_player") ? (int) Math.round(fields.get("per_player").getAsDouble() * 10) : 10;
						wave.mobs.add(new Preset.WaveMob(fields.get("kind").getAsString(), Math.max(1, tenths)));
					}
				}
				p.waves.add(wave);
			}
		}
		integer(json, "wave_delay", v -> p.waveDelay = Math.max(0, v));
		integer(json, "wave_break", v -> p.waveBreak = Math.max(1, v));
		integer(json, "wave_limit", v -> p.waveLimit = Math.max(0, v));
		p.afterWaves = choice(json, "after_waves", Preset.AfterWaves.class, p.afterWaves);
		// Presets from before kinds could start off had every kind not named at normal.
		p.mobDefault = choice(json, "mob_default", Preset.MobLevel.class, Preset.MobLevel.NORMAL);
		p.mobLevels = new java.util.TreeMap<>();
		if (json.has("mob_levels") && json.get("mob_levels").isJsonObject()) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("mob_levels").entrySet()) {
				Preset.MobLevel level = parse(Preset.MobLevel.class, entry.getValue().getAsString());
				if (level != null) p.setMobLevel(entry.getKey(), level);
			}
		} else if (json.has("mobs_off") && json.get("mobs_off").isJsonArray()) {
			// Before each kind had a level it was only on or off.
			for (JsonElement element : json.getAsJsonArray("mobs_off")) p.mobLevels.put(element.getAsString(), Preset.MobLevel.OFF);
		}

		integer(json, "life", v -> p.lifeMinutes = Math.max(0, v));
		integer(json, "border_shrink", v -> p.borderShrink = Math.max(0, Math.min(90, v)));
		p.weather = choice(json, "weather", Preset.Weather.class, p.weather);
		p.weatherLater = choice(json, "weather_later", Preset.Weather.class, p.weatherLater);
		integer(json, "weather_after", v -> p.weatherAfter = Math.max(1, v));

		p.source = choice(json, "source", Preset.Source.class, p.source);
		string(json, "saved", v -> p.saved = v);
		integer(json, "size", v -> p.size = Math.max(2, Math.min(Fields.MAX_SIZE, v)));
		if (json.has("world")) {
			p.world = choice(json, "world", Preset.World.class, p.world);
			p.shape = choice(json, "shape", Preset.Shape.class, p.shape);
		} else if (json.has("shape")) {
			// Before the world and the shape were two settings, flatland was a fourth world.
			String old = json.get("shape").getAsString();
			p.shape = old.equals("flat") ? Preset.Shape.FLAT : Preset.Shape.NATURAL;
			Preset.World world = parse(Preset.World.class, old);
			p.world = world != null ? world : Preset.World.OVERWORLD;
		}
		p.mazeLayout = choice(json, "maze_layout", justfatlard.pvp_dimensions.world.Maze.Layout.class, p.mazeLayout);
		integer(json, "maze_path", v -> p.mazePath = Math.max(1, Math.min(16, v)));
		integer(json, "maze_wall", v -> p.mazeWall = Math.max(1, Math.min(8, v)));
		integer(json, "maze_height", v -> p.mazeHeight = Math.max(1, Math.min(64, v)));
		integer(json, "maze_loops", v -> p.mazeLoops = Math.max(0, Math.min(100, v)));
		string(json, "maze_block", v -> p.mazeBlock = v);
		p.mazeRoof = choice(json, "maze_roof", Preset.MazeRoof.class, p.mazeRoof);
		bool(json, "maze_holds", v -> p.mazeHolds = v);
		integer(json, "islands", v -> p.islands = Math.max(2, Math.min(16, v)));
		integer(json, "island_size", v -> p.islandSize = Math.max(2, Math.min(24, v)));
		bool(json, "island_middle", v -> p.islandMiddle = v);
		bool(json, "island_start", v -> p.islandStart = v);
		p.islandChest = decode(json, "island_chest", ItemList.CODEC, p.islandChest);
		p.middleChest = decode(json, "middle_chest", ItemList.CODEC, p.middleChest);
		string(json, "biome", v -> p.biome = v);
		p.ground = choice(json, "ground", Preset.Ground.class, p.ground);
		integer(json, "depth", v -> p.depth = Math.max(0, v));
		p.material = choice(json, "material", Preset.Material.class, p.material);
		string(json, "single", v -> p.single = v);
		p.swaps = new LinkedHashMap<>();
		if (json.has("swaps") && json.get("swaps").isJsonObject()) {
			json.getAsJsonObject("swaps").entrySet().forEach(entry -> p.swaps.put(entry.getKey(), entry.getValue().getAsString()));
		}
		if (json.has("layers") && json.get("layers").isJsonArray()) {
			p.layers = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("layers")) {
				JsonObject layer = element.getAsJsonObject();
				p.layers.add(new Preset.Layer(layer.get("block").getAsString(), layer.get("percent").getAsInt()));
			}
			if (p.layers.isEmpty()) p.layers.add(new Preset.Layer("minecraft:stone", 100));
		}
		p.bedrock = choice(json, "bedrock", Preset.Bedrock.class, p.bedrock);
		// A preset from before structures were chosen says only whether worldgen's own were scattered.
		if (json.has("structures") && json.get("structures").isJsonPrimitive() && json.getAsJsonPrimitive("structures").isBoolean()) {
			p.structures = json.get("structures").getAsBoolean() ? justfatlard.pvp_dimensions.world.Structures.Mode.SCATTER : justfatlard.pvp_dimensions.world.Structures.Mode.OFF;
		} else {
			p.structures = choice(json, "structures", justfatlard.pvp_dimensions.world.Structures.Mode.class, p.structures);
		}
		if (json.has("shaper") && json.get("shaper").isJsonPrimitive()) p.shaper = json.get("shaper").getAsString();
		if (json.has("structure_list") && json.get("structure_list").isJsonArray()) {
			p.structureList = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("structure_list")) if (!p.structureList.contains(element.getAsString())) p.structureList.add(element.getAsString());
		}
		bool(json, "flat_features", v -> p.flatFeatures = v);
		integer(json, "ground_chunks", v -> p.groundChunks = Math.max(0, Math.min(Fields.MAX_SIZE, v)));
		integer(json, "divisions", v -> p.divisions = Math.max(1, Math.min(Preset.MAX_DIVISIONS, v)));
		p.divideBy = choice(json, "divide_by", Preset.DivideBy.class, p.divideBy);
		// Presets from before slices were divided into a grid, and an arena running from one was built so.
		p.divisionShape = choice(json, "division_shape", Preset.DivisionShape.class, Preset.DivisionShape.GRID);
		string(json, "division_block", v -> p.divisionBlock = v);
		bool(json, "team_walls", v -> p.teamWalls = v);
		p.teamBases = choice(json, "team_bases", Preset.BaseStyle.class, p.teamBases);
		integer(json, "fog", v -> p.fog = Math.max(0, Math.min(32, v)));
		integer(json, "entity_cap", v -> p.entityCap = Math.clamp(v, -1, Fields.MOST_ENTITIES));
		integer(json, "hush", v -> p.hush = Math.max(0, Math.min(100, v)));
		p.ambiencePlay = strands(json, "ambience_play");
		p.ambienceMute = strands(json, "ambience_mute");
		p.ambiencePlay.removeAll(p.ambienceMute);
		if (json.has("mood") && json.get("mood").isJsonPrimitive()) {
			String mood = json.get("mood").getAsString().isBlank() ? "" : Sounds.moodId(json.get("mood").getAsString());
			p.mood = mood == null || mood.equals("pandorical:calm") ? "" : mood;
		} else {
			// Saved before Pandorical shared its moods, when a mood was written out as its hush and strands.
			Sounds.readLegacy(p);
		}
		p.chestAccess = choice(json, "chest_access", Preset.ChestAccess.class, p.chestAccess);
		p.teamWallBlocks = new LinkedHashMap<>();
		if (json.has("team_wall_blocks") && json.get("team_wall_blocks").isJsonObject()) {
			json.getAsJsonObject("team_wall_blocks").entrySet().forEach(entry -> {
				try {
					p.teamWallBlocks.put(Integer.parseInt(entry.getKey()), entry.getValue().getAsString());
				} catch (NumberFormatException ignored) {
				}
			});
		}
		integer(json, "walls_fall", v -> p.wallsFall = Math.max(0, v));
		bool(json, "walls_hold", v -> p.wallsHold = v);
		if (json.has("mode_changes") && json.get("mode_changes").isJsonArray()) {
			p.modeChanges = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("mode_changes")) {
				if (!element.isJsonObject()) continue;
				JsonObject entry = element.getAsJsonObject();
				Preset.ModeChange change = new Preset.ModeChange();
				integer(entry, "minute", v -> change.minute = Math.max(1, v));
				change.mode = choice(entry, "mode", Preset.GameRule.class, change.mode);
				bool(entry, "warn", v -> change.warn = v);
				bool(entry, "kits", v -> change.kits = v);
				p.modeChanges.add(change);
			}
		}

		p.pinata = choice(json, "pinata", Preset.PinataMode.class, p.pinata);
		integer(json, "pinata_minutes", v -> p.pinataMinutes = Math.max(1, v));
		bool(json, "pinata_regardless", v -> p.pinataRegardless = v);
		integer(json, "pinata_count", v -> p.pinataCount = Math.max(1, Math.min(5, v)));
		p.pinataPlace = choice(json, "pinata_place", Preset.PinataPlace.class, p.pinataPlace);
		if (json.has("pinata_loot") && json.get("pinata_loot").isJsonArray()) {
			p.pinataLoot = new ArrayList<>();
			for (JsonElement element : json.getAsJsonArray("pinata_loot")) {
				JsonObject entry = element.getAsJsonObject();
				Preset.PinataLoot loot = new Preset.PinataLoot();
				if (entry.has("hits")) loot.hits = Math.max(1, entry.get("hits").getAsInt());
				loot.items = decodeElement(entry.get("items"), ItemList.CODEC, new ItemList());
				p.pinataLoot.add(loot);
			}
			if (p.pinataLoot.isEmpty()) p.pinataLoot.add(new Preset.PinataLoot());
		}
		return p;
	}

	private static String name(Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}

	private static <E extends Enum<E>> @Nullable E parse(Class<E> type, String value) {
		try {
			return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static <E extends Enum<E>> E choice(JsonObject json, String key, Class<E> type, E fallback) {
		if (!json.has(key)) return fallback;
		E value = parse(type, json.get(key).getAsString());
		return value != null ? value : fallback;
	}

	private static void string(JsonObject json, String key, Consumer<String> put) {
		if (json.has(key) && json.get(key).isJsonPrimitive()) put.accept(json.get(key).getAsString());
	}

	/** Ambience strand ids, each once, a bare name taken as one of Pandorical's own; anything not an id is left out. */
	private static List<String> strands(JsonObject json, String key) {
		List<String> strands = new ArrayList<>();
		if (!json.has(key) || !json.get(key).isJsonArray()) return strands;
		for (JsonElement element : json.getAsJsonArray(key)) {
			if (!element.isJsonPrimitive()) continue;
			String id = Sounds.id(element.getAsString());
			if (id != null && !strands.contains(id)) strands.add(id);
		}
		return strands;
	}

	private static void bool(JsonObject json, String key, Consumer<Boolean> put) {
		if (json.has(key) && json.get(key).isJsonPrimitive()) put.accept(json.get(key).getAsBoolean());
	}

	private static void integer(JsonObject json, String key, Consumer<Integer> put) {
		if (json.has(key) && json.get(key).isJsonPrimitive()) put.accept(json.get(key).getAsInt());
	}

	private static <T> JsonElement encode(Codec<T> codec, T value) {
		return codec.encodeStart(ops(), value).getOrThrow();
	}

	private static <T> T decode(JsonObject json, String key, Codec<T> codec, T fallback) {
		return json.has(key) ? decodeElement(json.get(key), codec, fallback) : fallback;
	}

	private static <T> T decodeElement(@Nullable JsonElement element, Codec<T> codec, T fallback) {
		if (element == null) return fallback;
		return codec.parse(ops(), element).resultOrPartial(error ->
			PvpDimensions.LOGGER.warn("Part of a preset could not be read: {}", error)).orElse(fallback);
	}

	/**
	 * For the arena's own copy, kept in the world's saved data: as the same text a preset file
	 * holds, since a round trip through the world's format would turn every switch into a number.
	 */
	public static final Codec<Preset> CODEC = Codec.STRING.xmap(
		text -> read(JsonParser.parseString(text).getAsJsonObject()),
		preset -> GSON.toJson(write(preset)));

	/** An item list kept in the world's saved data, as text for the same reason. */
	public static final Codec<ItemList> ITEMS = Codec.STRING.xmap(
		text -> decodeElement(JsonParser.parseString(text), ItemList.CODEC, new ItemList()),
		items -> GSON.toJson(encode(ItemList.CODEC, items)));
}
