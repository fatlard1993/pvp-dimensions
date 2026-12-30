package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.preset.Field;
import justfatlard.pvp_dimensions.preset.Fields;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A preset's edits reaching the fights already started from it, for the settings a fight reads
 * as it goes: what wins, how long it lasts, whether players fight, the mobs. The rest, the ground,
 * the teams, the kit, the waves, is built or handed out at the start and waits for the next one.
 * Whoever is inside is told what changed.
 */
public final class LiveRules {
	private LiveRules() {}

	/** The settings that take hold mid-fight, by key; each is read afresh wherever play asks it. */
	public static final List<String> KEYS = List.of(
		"life", "pvp", "late_join", "last_side", "loadout_repick", "death_compasses",
		"kill_target", "hit_target", "goal_target", "keep_target", "mob_goal_count", "day_goal", "captures",
		"hill_target", "bank_target", "heist_target", "takeover_percent",
		"mobs", "mob_rarity", "difficulty_grows", "zombies_break", "entity_cap",
		"pinata_minutes", "pinata_count", "pinata_regardless");

	/** This preset, just saved as {@code id}: carried into each fight running from it. */
	public static void apply(String id, Preset saved) {
		MinecraftServer server = PvpDimensions.server();
		if (server == null) return;
		for (Arena arena : Arenas.running(server)) {
			if (!arena.presetId.equals(id) || arena.phase == Arena.Phase.ENDED) continue;
			List<String> changed = carry(saved, arena.preset);
			if (changed.isEmpty()) continue;
			if (changed.contains("Lasts")) relife(server, arena);
			Arenas.tellInside(server, arena, "The rules changed: " + String.join(", ", changed.stream()
				.map(label -> label + " " + display(arena.preset, label)).toList()));
		}
	}

	/** Each live setting that differs, copied from {@code from} to {@code to}; the labels of those copied. */
	static List<String> carry(Preset from, Preset to) {
		List<String> changed = new ArrayList<>();
		for (String key : KEYS) {
			Field source = Fields.find(from, key);
			Field target = Fields.find(to, key);
			if (source == null || target == null) continue;
			boolean differs = switch (source) {
				case Field.Toggle toggle -> {
					boolean want = toggle.get(from);
					if (((Field.Toggle) target).get(to) == want) yield false;
					((Field.Toggle) target).flip(to);
					yield true;
				}
				case Field.Choice choice -> {
					String want = choice.value(from);
					if (((Field.Choice) target).value(to).equals(want)) yield false;
					yield target.set(to, want) == null;
				}
				case Field.Number number -> {
					int want = number.get(from);
					if (((Field.Number) target).get(to) == want) yield false;
					yield target.set(to, String.valueOf(want)) == null;
				}
				default -> false;
			};
			if (differs) changed.add(target.label);
		}
		return changed;
	}

	private static String display(Preset preset, String label) {
		for (String key : KEYS) {
			Field field = Fields.find(preset, key);
			if (field != null && field.label.equals(label)) return field.display(preset).toLowerCase(java.util.Locale.ROOT);
		}
		return "";
	}

	/** A new length: counted from when the fight went live, none for no limit, and a shrinking border fitted to it. */
	private static void relife(MinecraftServer server, Arena arena) {
		if (arena.phase != Arena.Phase.LIVE || arena.closesAt != 0) return;
		arena.endsAt = arena.preset.lifeMinutes > 0 ? arena.liveAt + arena.preset.lifeMinutes * 60_000L : 0;
		for (Arena.Member member : arena.inside()) {
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player != null) Borders.send(player, arena);
		}
	}
}
