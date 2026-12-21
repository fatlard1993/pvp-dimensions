package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Unstuck;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * /pvp unstuck: moving while it waits calls it off; standing still the five seconds puts the
 * player back at their start, and a second ask straight after is refused for the minute.
 */
public final class UnstuckReturns implements FabricClientGameTest {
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
				preset.spawn = Preset.Spawn.CENTER;
				check(Arenas.start(s, connection.getServerPlayer(), "unstuck", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					}) != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
			context.waitTicks(20);
			Vec3 start = server.computeOnServer(s -> connection.getServerPlayer().position());
			Vec3 stuck = start.add(14, 0, 0);

			// Moving while it waits calls it off.
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.teleportTo(stuck.x, stuck.y, stuck.z);
				Unstuck.ask(player);
			});
			context.waitTicks(20);
			server.runOnServer(s -> connection.getServerPlayer().teleportTo(stuck.x + 2, stuck.y, stuck.z));
			context.waitTicks(140);
			server.runOnServer(s -> check(connection.getServerPlayer().position().subtract(stuck).horizontalDistance() < 4,
				"moving did not call it off: the player is at " + connection.getServerPlayer().position()));

			// Standing still, back to the start.
			server.runOnServer(s -> {
				connection.getServerPlayer().teleportTo(stuck.x, stuck.y, stuck.z);
				Unstuck.ask(connection.getServerPlayer());
			});
			context.waitTicks(140);
			server.runOnServer(s -> {
				Vec3 at = connection.getServerPlayer().position();
				check(at.subtract(start).horizontalDistance() < 5, "standing still did not bring the player back to " + start + ": at " + at);
				connection.getServerPlayer().teleportTo(stuck.x, stuck.y, stuck.z);
				Unstuck.ask(connection.getServerPlayer());
			});
			context.waitTicks(140);
			server.runOnServer(s -> check(connection.getServerPlayer().position().subtract(stuck).horizontalDistance() < 1,
				"a second ask within the minute was not refused"));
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
