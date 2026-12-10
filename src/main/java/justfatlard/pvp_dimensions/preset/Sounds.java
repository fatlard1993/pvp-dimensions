package justfatlard.pvp_dimensions.preset;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * What an arena sounds like to players with Pandorical's richer ambience: how far nature hushes,
 * and which of its strands play or stay silent inside. A few moods set all three at once; past
 * those, each strand is clicked on its own, and the preset's file may name any mod's strand.
 */
public final class Sounds {
	private Sounds() {}

	/** A mood: a name, how much hush, and the strands it plays and mutes, Pandorical's by bare name. */
	public record Mood(String key, String label, int hush, List<String> play, List<String> mute) {
		boolean matches(Preset preset) {
			return preset.hush == hush && same(preset.ambiencePlay, play) && same(preset.ambienceMute, mute);
		}

		void apply(Preset preset) {
			preset.hush = hush;
			preset.ambiencePlay = new ArrayList<>(play.stream().map(Sounds::id).toList());
			preset.ambienceMute = new ArrayList<>(mute.stream().map(Sounds::id).toList());
		}
	}

	private static final List<String> BIRDS = List.of("birds", "songbird_trill", "songbird_rising", "songbird_tsee", "owl");

	/** The living, growing and blowing world: what the silent mood takes away. */
	public static final List<String> NATURE = List.of(
		"birds", "songbird_trill", "songbird_rising", "songbird_tsee", "owl", "crickets", "insects", "frogs", "fox", "wolves", "bats",
		"leaves", "grass", "brush", "sand", "eyeblossoms", "moss",
		"wind", "wind_howl_low", "wind_howl_high", "gust_passing", "gust_sweeping", "distant_rumble");

	public static final List<Mood> MOODS = List.of(
		new Mood("calm", "As the world sounds", 0, List.of(), List.of()),
		new Mood("tense", "Tense", 70, List.of("wind_howl_low"),
			List.of("birds", "insects", "songbird_trill", "songbird_rising", "songbird_tsee", "crickets", "owl")),
		new Mood("stormy", "Stormy", 40, List.of("wind_howl_high", "gust_sweeping", "distant_rumble"), BIRDS),
		new Mood("silent", "Silent", 100, List.of(), NATURE));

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

	public static @Nullable Mood mood(Preset preset) {
		for (Mood mood : MOODS) if (mood.matches(preset)) return mood;
		return null;
	}

	/** The moods, and "your own" while the preset is none of them, so stepping never sticks on it. */
	public static List<Field.Choice.Option> moodOptions(Preset preset) {
		List<Field.Choice.Option> options = new ArrayList<>();
		for (Mood mood : MOODS) options.add(new Field.Choice.Option(mood.key(), mood.label()));
		if (mood(preset) == null) options.add(new Field.Choice.Option("custom", "Your own"));
		return options;
	}

	public static String moodKey(Preset preset) {
		Mood mood = mood(preset);
		return mood == null ? "custom" : mood.key();
	}

	public static void setMood(Preset preset, String key) {
		for (Mood mood : MOODS) if (mood.key().equals(key)) mood.apply(preset);
	}

	/** "Sounding tense", "with sounds of its own", or null for an arena that sounds as the world does. */
	public static @Nullable String words(Preset preset) {
		Mood mood = mood(preset);
		if (mood == null) return "with sounds of its own";
		return mood.key().equals("calm") ? null : "sounding " + mood.label().toLowerCase(Locale.ROOT);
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
		boolean played = preset.ambiencePlay.contains(id), muted = preset.ambienceMute.contains(id);
		return new Field.Grid.Cell(key(id), item, played ? "♪" : muted ? "✖" : "", !played && !muted,
			played ? ACCENT_PLAY : muted ? ACCENT_MUTE : 0,
			words + (played ? ": played" : muted ? ": kept silent" : ": as the place would have it"));
	}

	/** A click steps a strand from as it would be, to silent, to played, and back. */
	public static void press(Preset preset, String key) {
		String id = id(key);
		if (id == null) return;
		if (preset.ambienceMute.remove(id)) {
			preset.ambiencePlay.add(id);
		} else if (!preset.ambiencePlay.remove(id)) {
			preset.ambienceMute.add(id);
		}
	}

	public static String summary(Preset preset) {
		int played = preset.ambiencePlay.size(), muted = preset.ambienceMute.size();
		if (played == 0 && muted == 0) return "As the place would have them";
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
