package justfatlard.pvp_dimensions.arena;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.RealmApi;
import justfatlard.pandorical.api.VisitApi;
import justfatlard.pvp_dimensions.PvpDimensions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The arenas, told to Pandorical: the three arena dimensions are one realm that holds a player's
 * own things, is entered and left only by its own doors, and throws its ground away; and a visit to
 * one is held by this keeper, whose way out is the whole of {@code /pvp leave}. Anybody with
 * somewhere a player has to be that outranks the game (lessons, waking) asks
 * {@code PandoricalApi.visits().leave} and gets them out this way.
 */
public final class ArenaKeeper implements VisitApi.Keeper {
	public static final Identifier ID = PvpDimensions.id("arena");

	private ArenaKeeper() {}

	public static void register() {
		PandoricalApi.realms().register(RealmApi.Realm.covering(ID, Component.literal("an arena"), Places.ALL,
			RealmApi.Trait.HOLDS_PACK, RealmApi.Trait.DOORS_ONLY, RealmApi.Trait.EPHEMERAL));
		PandoricalApi.visits().register(new ArenaKeeper());
		PandoricalApi.visits().onEnteredRealm((player, realm, from, to) -> {
			if (realm.id().equals(ID)) Travel.enteredArena(player);
		});
	}

	@Override
	public Identifier id() {
		return ID;
	}

	@Override
	public boolean holds(ServerPlayer player) {
		return Visit.of(player) != null;
	}

	/**
	 * Out of their arena and home, the whole of {@code /pvp leave}, whatever the arena's own rule
	 * about a leave command: the caller's reason outranks it.
	 */
	@Override
	public boolean leave(ServerPlayer player, VisitApi.Reason why) {
		return takeOut(player);
	}

	/** True if they were in an arena and are out of it now; false if not in one, or dead. */
	public static boolean takeOut(ServerPlayer player) {
		Visit visit = Visit.of(player);
		if (visit == null || player.isDeadOrDying()) return false;
		Travel.goHome(player, Arenas.get(player.level().getServer(), visit.arena()), Travel.Why.COMMAND);
		return Visit.of(player) == null;
	}

	/**
	 * By choice (a teleport out, offered as leaving), only from an arena whose preset has a way out;
	 * for anything that outranks the game, always.
	 */
	@Override
	public boolean mayLeave(ServerPlayer player, VisitApi.Reason why) {
		return why != VisitApi.Reason.PLAYER || Travel.mayLeaveByChoice(player);
	}

	@Override
	public boolean mayCross(ServerPlayer player, ServerLevel to) {
		return Travel.mayCross(player, to);
	}

	@Override
	public @Nullable Component refuseTeleport(ServerPlayer player, ServerLevel to, Vec3 at) {
		String refused = Travel.refuseEntry(player, to, at.x, at.z);
		return refused == null ? null : Component.literal(refused);
	}

	@Override
	public boolean letsStepAside(ServerPlayer player) {
		return Travel.mayStepAside(player);
	}
}
