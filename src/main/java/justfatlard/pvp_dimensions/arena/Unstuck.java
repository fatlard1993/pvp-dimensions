package justfatlard.pvp_dimensions.arena;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import justfatlard.pvp_dimensions.Say;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Back to your own start when you are stuck: in a hole you cannot dig out of in adventure mode, on
 * a ledge, behind a door that will not open. Asked for with /pvp unstuck, it takes a few seconds
 * of standing still without being hurt, so it is no way out of a fight, and comes once a minute.
 */
public final class Unstuck {
	private Unstuck() {}

	static final long WAIT_MILLIS = 5_000L;
	static final long EVERY_MILLIS = 60_000L;
	/** How far a player may shuffle sideways while waiting; falling is no moving off, a pit's floor being where some get stuck. */
	private static final double STILL = 0.5;

	private record Asked(long at, Vec3 where, float health) {}

	private static final Map<UUID, Asked> asked = new HashMap<>();
	private static final Map<UUID, Long> last = new HashMap<>();

	/** Asked for: refused where it does not apply, otherwise the wait begins. */
	public static void ask(ServerPlayer player) {
		Arena arena = Arenas.of(player);
		Arena.Member member = arena == null ? null : arena.member(player.getUUID());
		if (arena == null || member == null || arena.phase != Arena.Phase.LIVE || member.watching || member.out || player.isSpectator()) {
			Say.to(player, "That's for a fight you're playing in");
			return;
		}
		long now = System.currentTimeMillis();
		long wait = last.getOrDefault(player.getUUID(), 0L) + EVERY_MILLIS - now;
		if (wait > 0) {
			Say.to(player, "You can do that again in " + (wait + 999) / 1000 + " seconds");
			return;
		}
		asked.put(player.getUUID(), new Asked(now, player.position(), player.getHealth()));
		String costs = Chase.unstuckCosts(arena, player.getUUID());
		Say.bar(player, "Stand still for " + WAIT_MILLIS / 1000 + " seconds to go back to your start" + (costs == null ? "" : ": " + costs));
	}

	/** Each pass of a live arena's tick: whoever has waited long enough, unmoved and unhurt, goes back. */
	static void tick(MinecraftServer server, ServerLevel level, Arena arena, long now) {
		if (asked.isEmpty()) return;
		for (Arena.Member member : arena.inside()) {
			Asked waiting = asked.get(member.id);
			if (waiting == null) continue;
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player == null || player.level() != level) {
				asked.remove(member.id);
				continue;
			}
			if (player.position().subtract(waiting.where()).horizontalDistance() > STILL || player.getHealth() < waiting.health()) {
				asked.remove(member.id);
				Say.bar(player, "You moved or were hurt; /pvp unstuck again to go back");
				continue;
			}
			if (now - waiting.at() < WAIT_MILLIS) {
				Say.bar(player, "Back to your start in " + (WAIT_MILLIS - (now - waiting.at()) + 999) / 1000);
				continue;
			}
			asked.remove(member.id);
			last.put(member.id, now);
			Vec3 spot = Travel.spread(player, level, Spawns.forPlayer(level, arena, member));
			player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), 0, true);
			player.fallDistance = 0;
			Chase.unstuck(arena, player);
			Say.bar(player, "Back at your start");
		}
	}
}
