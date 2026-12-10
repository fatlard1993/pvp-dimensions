package justfatlard.pvp_dimensions.preset;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import justfatlard.pandorical.api.AmbienceMood;
import justfatlard.pandorical.api.PandoricalApi;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * What an arena sounds like to players with Pandorical's richer ambience: one of Pandorical's
 * shared moods ({@link PandoricalApi#moods()}: calm, tense, stormy, silent and any a datapack adds),
 * and on top of it the preset's own say, which wins: how far nature hushes, and each strand played
 * or kept silent. The preset's file may name any mod's mood and any mod's strand.
 */
public final class Sounds {
	private Sounds() {}

	/**
	 * Moods as pvp-dimensions wrote them out in full before Pandorical shared them, hush and strands
	 * by bare name: a preset saved then, with no mood, whose sounds are exactly one of these, is
	 * read back as that mood. Stormy's thunder goes with it, as Pandorical's stormy plays none.
	 */
	private record Legacy(String mood, int hush, List<String> play, List<String> mute) {}

	private static final List<String> OLD_BIRDS = List.of("birds", "songbird_trill", "songbird_rising", "songbird_tsee", "owl");
	private static final List<Legacy> LEGACY = List.of(
		new Legacy("tense", 70, List.of("wind_howl_low"),
			List.of("birds", "insects", "songbird_trill", "songbird_rising", "songbird_tsee", "crickets", "owl")),
		new Legacy("stormy", 40, List.of("wind_howl_high", "gust_sweeping", "distant_rumble"), OLD_BIRDS),
		new Legacy("silent", 100, List.of(), List.of(
			"birds", "songbird_trill", "songbird_rising", "songbird_tsee", "owl", "crickets", "insects", "frogs", "fox", "wolves", "bats",
			"leaves", "grass", "brush", "sand", "eyeblossoms", "moss",
			"wind", "wind_howl_low", "wind_howl_high", "gust_passing", "gust_sweeping", "distant_rumble")));

	/** A preset saved before it had a mood: if its sounds are one of the old moods spelled out, it takes that mood instead. */
	public static void readLegacy(Preset preset) {
		for (Legacy old : LEGACY) {
			if (preset.hush == old.hush() && same(preset.ambiencePlay, old.play()) && same(preset.ambienceMute, old.mute())) {
				preset.mood = "pandorical:" + old.mood();
				preset.hush = 0;
				preset.ambiencePlay = new ArrayList<>();
				preset.ambienceMute = new ArrayList<>();
				return;
			}
		}
	}

	private static final String CALM = "pandorical:calm";
	/** Pandorical's own first, in the order they grow quieter, then any others by id. */
	private static final List<String> ORDER = List.of(CALM, "pandorical:tense", "pandorical:stormy", "pandorical:silent");

	/** The strands offered one by one: the bare name, the picture on its cell, and what it is. */
	private static final String[][] STRANDS = {
		{"wind", "minecraft:feather", "Wind"},
		{"wind_howl_low", "minecraft:wind_charge", "The wind howling low"},
		{"wind_howl_high", "minecraft:breeze_rod", "The wind howling high"},
		{"gust_sweeping", "minecraft:spyglass", "Gusts sweeping past"},
		{"gust_passing", "minecraft:glass_pane", "A gust at the window"},
		{"distant_rumble", "minecraft:lightning_rod", "Thunder rolling far off"},
		{"leaves", "minecraft:oak_leaves", "Leaves rustling"},
		{"grass", "minecraft:short_grass", "Grass swishing"},
		{"brush", "minecraft:bush", "Bushes stirring"},
		{"sand", "minecraft:sand", "Sand hissing"},
		{"birds", "minecraft:parrot_spawn_egg", "Parrots, from real ones"},
		{"songbird_trill", "minecraft:wheat_seeds", "Birdsong, a trill"},
		{"songbird_rising", "minecraft:melon_seeds", "Birdsong, rising"},
		{"songbird_tsee", "minecraft:pumpkin_seeds", "Birdsong, a thin call"},
		{"owl", "minecraft:dark_oak_log", "An owl at night"},
		{"crickets", "minecraft:tall_grass", "Crickets at dusk"},
		{"insects", "minecraft:firefly_bush", "Insects, by firefly bushes"},
		{"frogs", "minecraft:frog_spawn_egg", "Frogs, from real ones"},
		{"fox", "minecraft:fox_spawn_egg", "Foxes, from real ones"},
		{"wolves", "minecraft:wolf_spawn_egg", "Wolves, from real ones"},
		{"bats", "minecraft:bat_spawn_egg", "Bats, from real ones"},
		{"eyeblossoms", "minecraft:open_eyeblossom", "Eyeblossoms"},
		{"moss", "minecraft:moss_block", "Moss"},
		{"house_settling", "minecraft:oak_planks", "A house settling at night"},
		{"deep", "minecraft:deepslate", "The deep underground"},
		{"drips", "minecraft:pointed_dripstone", "Drips, from real dripstone"},
		{"water", "minecraft:water_bucket", "Running water, from real streams"},
		{"sea_waves", "minecraft:prismarine_shard", "Waves, by the sea"},
		{"lava", "minecraft:lava_bucket", "Lava, from real lava"},
		{"corrupted_land", "minecraft:netherrack", "The nether droning"},
		{"void", "minecraft:end_stone", "The void"},
		{"bell", "minecraft:bell", "A village bell, from a real one"},
	};

	/** Green down the side of a strand played, red of one kept silent. */
	private static final int ACCENT_PLAY = 0xFF55C455;
	private static final int ACCENT_MUTE = 0xFFD05050;

	/** A strand id from what was written: a bare name is Pandorical's own. Null for what can't be one. */
	public static @Nullable String id(String written) {
		String trimmed = written.strip().toLowerCase(Locale.ROOT);
		if (trimmed.isEmpty()) return null;
		Identifier id = Identifier.tryParse(trimmed.contains(":") ? trimmed : "pandorical:" + trimmed);
		return id == null ? null : id.toString();
	}

	/** The key of a strand's cell: the bare name for one of Pandorical's, the whole id for any other. */
	private static String key(String id) {
		return id.startsWith("pandorical:") ? id.substring("pandorical:".length()) : id;
	}

	/** A mood id from what was written, as {@link #id} reads a strand: a bare name is Pandorical's. Null for what can't be one. */
	public static @Nullable String moodId(String written) {
		return id(written);
	}

	/** The preset's mood, if it has one Pandorical knows: the empty mood is calm. */
	public static @Nullable AmbienceMood mood(Preset preset) {
		String id = preset.mood.isEmpty() ? CALM : preset.mood;
		Identifier parsed = Identifier.tryParse(id);
		return parsed == null ? null : PandoricalApi.moods().get(parsed);
	}

	/** Every mood Pandorical knows, labelled as it labels them, and the preset's own if it names one that isn't there. */
	public static List<Field.Choice.Option> moodOptions(Preset preset) {
		Map<Identifier, AmbienceMood> moods = PandoricalApi.moods();
		List<Identifier> ids = new ArrayList<>(moods.keySet());
		ids.sort(Comparator.comparingInt((Identifier id) -> {
			int at = ORDER.indexOf(id.toString());
			return at < 0 ? ORDER.size() : at;
		}).thenComparing(Identifier::toString));
		List<Field.Choice.Option> options = new ArrayList<>();
		for (Identifier id : ids) options.add(new Field.Choice.Option(key(id.toString()), moods.get(id).label()));
		String mine = moodKey(preset);
		if (options.stream().noneMatch(option -> option.value().equals(mine))) options.add(new Field.Choice.Option(mine, mine + " (no such mood here)"));
		return options;
	}

	public static String moodKey(Preset preset) {
		return key(preset.mood.isEmpty() ? CALM : preset.mood);
	}

	/** Picks a mood; the preset's own hush and strands stay on top of it. Calm is kept as no mood at all. */
	public static void setMood(Preset preset, String key) {
		String id = moodId(key);
		if (id == null) return;
		preset.mood = id.equals(CALM) ? "" : id;
	}

	/** Whether the preset says anything of its own past its mood. */
	private static boolean ownSay(Preset preset) {
		return preset.hush > 0 || !preset.ambiencePlay.isEmpty() || !preset.ambienceMute.isEmpty();
	}

	/** "Sounding tense", "sounding tense, with sounds of its own", or null for an arena that sounds as the world does. */
	public static @Nullable String words(Preset preset) {
		String mood = null;
		if (!preset.mood.isEmpty() && !preset.mood.equals(CALM)) {
			AmbienceMood found = mood(preset);
			mood = "sounding " + (found == null ? preset.mood : found.label().toLowerCase(Locale.ROOT));
		}
		if (!ownSay(preset)) return mood;
		return mood == null ? "with sounds of its own" : mood + ", with sounds of its own";
	}

	/** What the mood alone does with a strand: 1 played, -1 kept silent, 0 nothing. */
	private static int moodSays(Preset preset, String id) {
		AmbienceMood mood = mood(preset);
		if (mood == null) return 0;
		return mood.play().contains(id) ? 1 : mood.mute().contains(id) ? -1 : 0;
	}

	public static List<Field.Grid.Cell> cells(Preset preset) {
		List<Field.Grid.Cell> cells = new ArrayList<>();
		List<String> offered = new ArrayList<>();
		for (String[] strand : STRANDS) {
			String id = "pandorical:" + strand[0];
			offered.add(id);
			cells.add(cell(preset, id, strand[1], strand[2]));
		}
		// Strands the file names that are not offered here, another mod's say, still show, so they can be clicked away.
		for (String id : preset.ambiencePlay) if (!offered.contains(id)) cells.add(cell(preset, id, "minecraft:note_block", id));
		for (String id : preset.ambienceMute) if (!offered.contains(id)) cells.add(cell(preset, id, "minecraft:note_block", id));
		return cells;
	}

	private static Field.Grid.Cell cell(Preset preset, String id, String item, String words) {
		boolean ownPlay = preset.ambiencePlay.contains(id), ownMute = preset.ambienceMute.contains(id);
		int mood = moodSays(preset, id);
		boolean played = ownPlay || (!ownMute && mood > 0), muted = ownMute || (!ownPlay && mood < 0);
		String by = ownPlay || ownMute ? "" : " by the mood";
		return new Field.Grid.Cell(key(id), item, played ? "♪" : muted ? "✖" : "", !played && !muted,
			played ? ACCENT_PLAY : muted ? ACCENT_MUTE : 0,
			words + (played ? ": played" + by : muted ? ": kept silent" + by : ": as the place would have it"));
	}

	/**
	 * A click steps a strand from as it would be, to silent, to played, and back. One the mood plays
	 * or silences steps between the mood's way and the other, the preset's say winning over it.
	 */
	public static void press(Preset preset, String key) {
		String id = id(key);
		if (id == null) return;
		int mood = moodSays(preset, id);
		if (mood > 0) {
			if (!preset.ambienceMute.remove(id)) preset.ambienceMute.add(id);
			preset.ambiencePlay.remove(id);
		} else if (mood < 0) {
			if (!preset.ambiencePlay.remove(id)) preset.ambiencePlay.add(id);
			preset.ambienceMute.remove(id);
		} else if (preset.ambienceMute.remove(id)) {
			preset.ambiencePlay.add(id);
		} else if (!preset.ambiencePlay.remove(id)) {
			preset.ambienceMute.add(id);
		}
	}

	public static String summary(Preset preset) {
		int played = preset.ambiencePlay.size(), muted = preset.ambienceMute.size();
		if (played == 0 && muted == 0) return preset.mood.isEmpty() ? "As the place would have them" : "As the mood has them";
		List<String> parts = new ArrayList<>();
		if (played > 0) parts.add(played + " played");
		if (muted > 0) parts.add(muted + " silent");
		return String.join(", ", parts);
	}

	private static boolean same(List<String> ids, List<String> names) {
		if (ids.size() != names.size()) return false;
		for (String name : names) if (!ids.contains(id(name))) return false;
		return true;
	}
}
