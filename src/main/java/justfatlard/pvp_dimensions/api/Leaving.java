package justfatlard.pvp_dimensions.api;

import justfatlard.pvp_dimensions.arena.ArenaKeeper;
import justfatlard.pvp_dimensions.arena.Visit;
import net.minecraft.server.level.ServerPlayer;

/**
 * For another mod with somewhere a player has to be that outranks the game they are in: learning
 * time, say. The player is taken out the way {@code /pvp leave} takes them, never by a teleport,
 * which this mod would refuse, or undo a moment later as leaving anyway.
 *
 * <p>Call it only where PvP Dimensions is loaded, from a class nothing else loads otherwise:
 *
 * <pre>{@code
 * if (FabricLoader.getInstance().isModLoaded("pvp-dimensions-justfatlard")) MyArenas.takeOut(player);
 * }</pre>
 *
 * <p>Both run on the server thread. Kept for Learning Blocks builds that reach it by reflection;
 * a new caller asks {@code PandoricalApi.visits().leave(player, VisitApi.Reason.OUTRANKED)}, which
 * takes a player out of any mod's visit, an arena's included, the same way.
 */
public final class Leaving {
	private Leaving() {}

	/** Whether this player is on a visit to an arena, its game holding them and, in most, their own things put aside. */
	public static boolean inArena(ServerPlayer player) {
		return Visit.of(player) != null;
	}

	/**
	 * Out of their arena and home, the whole of {@code /pvp leave}: their own things, experience,
	 * game mode and team back, a winner's prize or entry fees owed paid, an early exit counted as the
	 * game counts one, and set down where they stood before they went in. Whatever the arena's own
	 * rule about a leave command: the caller's reason outranks it. Nothing is said to the player
	 * about why; that is the caller's to say.
	 *
	 * <p>True if they were in an arena and are out of it now. False if they were not in one, or
	 * are dead: their visit ends at the respawn, as any death's does.
	 */
	public static boolean takeOut(ServerPlayer player) {
		return ArenaKeeper.takeOut(player);
	}
}
