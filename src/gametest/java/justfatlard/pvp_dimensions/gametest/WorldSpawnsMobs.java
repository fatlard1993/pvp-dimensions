package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Mobs;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.entity.EntityTickList;

/**
 * Mobs left to the world: a monster that turns up in the arena by the game's own doing stays, taken
 * for one of the arena's own, where an arena that sends its own mobs sends it away.
 */
public final class WorldSpawnsMobs implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				Preset preset = Kinds.DEATHMATCH.make();
				preset.waitingRoom = false;
				preset.mobStyle = Preset.MobStyle.VANILLA;
				check(Arenas.start(s, connection.getServerPlayer(), "world-spawns", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					}) != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
			Zombie[] spawned = new Zombie[2];
			server.runOnServer(s -> spawned[0] = zombie(s));
			context.waitTicks(5);
			server.runOnServer(s -> {
				check(spawned[0] != null && !spawned[0].isRemoved(), "a monster the world spawned was sent away");
				check(spawned[0].entityTags().contains(Mobs.OURS), "a monster the world spawned was not taken for the arena's own");
				// Gone first: a stray beside one of the arena's own would be taken for something it brought.
				spawned[0].discard();
				arena(s).preset.mobStyle = Preset.MobStyle.STEADY;
				spawned[1] = zombie(s);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				check(spawned[1] == null || spawned[1].isRemoved(), "with the arena sending its own, a stray monster stayed");
				check(gone(s) == 0, "the server still ticks " + gone(s) + " monsters that were sent away");
			});
		}
	}

	private static Zombie zombie(MinecraftServer server) {
		ServerLevel level = (ServerLevel) server.getPlayerList().getPlayers().getFirst().level();
		return EntityTypes.ZOMBIE.spawn(level, server.getPlayerList().getPlayers().getFirst().blockPosition().offset(3, 0, 0), EntitySpawnReason.NATURAL);
	}

	/** How many entities taken out of the arena are still ticked. */
	private static int gone(MinecraftServer server) {
		try {
			var field = ServerLevel.class.getDeclaredField("entityTickList");
			field.setAccessible(true);
			int[] gone = new int[1];
			((EntityTickList) field.get(server.getPlayerList().getPlayers().getFirst().level())).forEach(one -> {
				if (one.isRemoved()) gone[0]++;
			});
			return gone[0];
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.getFirst();
	}

	private static void check(boolean ok, String failure) {
		if (!ok) throw new AssertionError(failure);
	}
}
