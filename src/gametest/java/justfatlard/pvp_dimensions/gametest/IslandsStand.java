package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Terrains;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.Islands;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/**
 * Each game on islands, started as a host starts it from its kind: the arena stands as islands
 * over the void, ground under each island's middle and nothing at all between them.
 */
public final class IslandsStand implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		for (Kinds kind : List.of(Kinds.SKY_ISLANDS, Kinds.CASTAWAYS, Kinds.ISLAND_WARS)) {
			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				TestServerContext server = world.getServer();
				TestServerConnection connection = world.getConnection();
				connection.waitForChunksRender();
				server.runOnServer(s -> {
					Preset preset = kind.make();
					preset.waitingRoom = false;
					Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "islands-" + kind.name().toLowerCase(), preset,
						new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
							throw new AssertionError(kind + ": the arena would not start: " + complaint);
						});
					check(pending != null, kind + ": no arena");
				});
				server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
					&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
				server.runOnServer(s -> {
					Arena arena = arena(s);
					check(arena.preset.shape == Preset.Shape.ISLANDS, kind + ": the arena's preset is " + arena.preset.shape + ", not islands");
					ServerLevel level = s.getLevel(arena.dimension);
					check(arena.terrain().islands() != null, kind + ": the arena's terrain has no islands: " + arena.terrain().kind() + ", shaper " + arena.preset.shaper);
					Islands islands = Terrains.islands(arena, arena.preset);
					Islands.Island first = islands.ring().getFirst();
					check(solidUnder(level, first.x(), first.z()), kind + ": no ground under the first island's middle at " + first.x() + ", " + first.z());
					// Just inside the arena's corner: past every island, open to the bottom of the world.
					int x = arena.minChunkX * 16 + 3;
					int z = arena.minChunkZ * 16 + 3;
					check(!islands.land(x, z), kind + ": the corner is meant to be land");
					check(!solidUnder(level, x, z), kind + ": the ground between the islands is not void at " + x + ", " + z
						+ ": " + level.getBlockState(new BlockPos(x, arena.surfaceY, z)));
				});
			}
		}
	}

	private static boolean solidUnder(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = level.getMinY(); y < level.getMaxY(); y++) {
			if (!level.getBlockState(pos.setY(y)).isAir()) return true;
		}
		return false;
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.getFirst();
	}

	private static void check(boolean ok, String failure) {
		if (!ok) throw new AssertionError(failure);
	}
}
