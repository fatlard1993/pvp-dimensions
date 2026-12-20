package justfatlard.pvp_dimensions.arena;

import java.util.HashMap;
import java.util.Map;
import com.mojang.serialization.Codec;
import justfatlard.pvp_dimensions.PvpDimensions;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** How far each player has got through each game played a level at a time: the levels solved, by the game's id. */
public final class Levels {
	private Levels() {}

	private static final AttachmentType<Map<String, Integer>> SOLVED = AttachmentRegistry.<Map<String, Integer>>builder()
		.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(Map::copyOf, Map::copyOf))
		.copyOnDeath()
		.buildAndRegister(PvpDimensions.id("levels_solved"));

	/** Loads the class, which is what registers the attachment; it must happen at init. */
	public static void init() {}

	/** How many levels of the game, from the first, this player has solved. */
	public static int solved(ServerPlayer player, String game) {
		return player.getAttachedOrElse(SOLVED, Map.of()).getOrDefault(game, 0);
	}

	/**
	 * A level solved: counted only where it is the next one, so solving a later level by command
	 * skips nothing. Public for a test to open a later level without playing the ones before it.
	 */
	public static void solve(ServerPlayer player, String game, int level) {
		Map<String, Integer> now = new HashMap<>(player.getAttachedOrElse(SOLVED, Map.of()));
		if (level != now.getOrDefault(game, 0) + 1) return;
		now.put(game, level);
		player.setAttached(SOLVED, Map.copyOf(now));
	}
}
