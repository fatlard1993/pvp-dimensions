package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Somebody in mid-fall when the arena ends comes home whole, with none of that fall left to land. */
public final class FallsEndAtTheDoor implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				Preset preset = Kinds.ONE_CHUNK.make();
				preset.waitingRoom = false;
				Arenas.start(s, connection.getServerPlayer(), "falling", preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
					throw new AssertionError("the arena would not start: " + complaint);
				});
			});
			server.waitFor(s -> Arenas.of(connection.getServerPlayer()) != null, 2400);
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				player.teleportTo(player.level(), player.getX(), player.getY() + 120, player.getZ(), Set.of(), 0, 0, true);
			});
			server.waitFor(s -> connection.getServerPlayer().fallDistance > 25, 200);
			server.runOnServer(s -> {
				Arena arena = Arenas.of(connection.getServerPlayer());
				Arenas.end(s, arena, "the test is over");
			});
			server.waitFor(s -> Arenas.of(connection.getServerPlayer()) == null, 600);
			context.waitTicks(60);
			server.runOnServer(s -> {
				var player = connection.getServerPlayer();
				if (!player.isAlive() || player.getHealth() < player.getMaxHealth()) throw new AssertionError("home from a fall with " + player.getHealth() + " health");
			});
			System.out.println("[pvp-dimensions test] PASSED FallsEndAtTheDoor");
		}
	}
}
