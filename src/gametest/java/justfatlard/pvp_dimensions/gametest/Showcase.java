package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * The picture for the readme and the mod page: a deathmatch arena just made, a piece of ground
 * floating alone in the arena dimension with its border round it, seen from outside a corner.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);

			server.runOnServer(s -> {
				Preset preset = Kinds.DEATHMATCH.make();
				preset.waitingRoom = false;
				Arenas.Pending pending = Arenas.start(s, null, "showcase", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, false), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				if (pending == null) throw new AssertionError("no arena");
			});
			server.waitFor(s -> Tables.arena(s) != null && Tables.arena(s).phase != Arena.Phase.GENERATING, 2400);

			server.runOnServer(s -> {
				Arena arena = Tables.arena(s);
				ServerLevel level = Arenas.level(s, arena);
				double span = arena.chunks * 16;
				Vec3 centre = new Vec3(arena.minChunkX * 16 + span / 2, arena.surfaceY, arena.minChunkZ * 16 + span / 2);
				// Off a corner, outside the border and above it, looking down across the whole plot.
				Vec3 from = centre.add(span * 0.85, span * 0.55, span * 0.85);
				double dx = centre.x - from.x, dy = centre.y - (from.y + 1.62), dz = centre.z - from.z;
				float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
				float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
				connection.getServerPlayer().teleportTo(level, from.x, from.y, from.z, java.util.Set.of(), yaw, pitch, true);
			});
			Pictures.shoot(context, connection, "arena");
			server.runOnServer(s -> Arenas.end(s, Tables.arena(s), "the picture is taken"));
		}
	}
}
