package justfatlard.pvp_dimensions.arena;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Each arena's sounds, as its preset sets them: one of Pandorical's shared moods, with the preset's
 * own say layered over it. Pandorical's richer ambience takes server rules:
 * {@code pvp-dimensions|play:<strand>}, {@code pvp-dimensions|mute:<strand>} and
 * {@code pvp-dimensions|hush}. Each player in an arena is told its preset's, once and again only
 * when they change; a player who leaves is told noughts, which take them all back.
 */
public final class Ambience {
	private Ambience() {}

	private static final String NAME = "pvp-dimensions";
	private static final String SOURCE = NAME + "|";
	/** What each player was last told, by name; nothing for one told nothing. */
	private static final Map<UUID, Map<String, Float>> told = new HashMap<>();

	public static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) tell(player, inside(player));
	}

	/** The arena the player is standing in, by their visit and their world both. */
	private static @Nullable Arena inside(ServerPlayer player) {
		Arena arena = Arenas.of(player);
		return arena != null && player.level().dimension().equals(arena.dimension) ? arena : null;
	}

	/**
	 * What a preset asks players inside to hear, by name: its mood's values as Pandorical expands
	 * them, and the preset's own hush and strands over them, a strand it plays no longer muted by
	 * the mood and one it silences no longer played.
	 */
	public static Map<String, Float> wanted(Preset preset) {
		Map<String, Float> now = new HashMap<>();
		if (!preset.mood.isEmpty()) now.putAll(PandoricalApi.moodValues(NAME, preset.mood));
		if (preset.hush > 0) now.put(SOURCE + "hush", Math.min(100, preset.hush) / 100.0F);
		for (String strand : preset.ambiencePlay) {
			now.remove(SOURCE + "mute:" + strand);
			now.put(SOURCE + "play:" + strand, 1.0F);
		}
		for (String strand : preset.ambienceMute) {
			now.remove(SOURCE + "play:" + strand);
			now.put(SOURCE + "mute:" + strand, 1.0F);
		}
		return now;
	}

	private static void tell(ServerPlayer player, @Nullable Arena arena) {
		Map<String, Float> now = arena == null ? Map.of() : wanted(arena.preset);
		Map<String, Float> was = told.getOrDefault(player.getUUID(), Map.of());
		if (was.equals(now)) return;
		for (String name : was.keySet()) if (!now.containsKey(name)) PandoricalApi.setAmbience(player, name, 0.0F);
		now.forEach((name, value) -> {
			if (!value.equals(was.get(name))) PandoricalApi.setAmbience(player, name, value);
		});
		if (now.isEmpty()) told.remove(player.getUUID());
		else told.put(player.getUUID(), Map.copyOf(now));
	}

	/** What this player was last told, for the tests. */
	public static Map<String, Float> told(UUID player) {
		return Map.copyOf(told.getOrDefault(player, Map.of()));
	}

	public static void forget(UUID player) {
		told.remove(player);
	}

	public static void clear() {
		told.clear();
	}
}
