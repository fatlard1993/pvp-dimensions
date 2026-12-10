package justfatlard.pvp_dimensions.api;

import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Travel;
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
 * <p>Both run on the server thread.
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
		Visit visit = Visit.of(player);
		if (visit == null || player.isDeadOrDying()) return false;
		Travel.goHome(player, Arenas.get(player.level().getServer(), visit.arena()), Travel.Why.COMMAND);
		return Visit.of(player) == null;
	}
}
