package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.Terrain;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/**
 * One chunk, started as a host starts it from its kind: a single whole chunk of ground down to a
 * bedrock floor, the player set down on it, and nothing at all from its edge out to the border.
 */
public final class OneChunkStands implements FabricClientGameTest {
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
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "one-chunk", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
			server.runOnServer(s -> {
				Arena arena = arena(s);
				ServerLevel level = s.getLevel(arena.dimension);
				Terrain.Patch patch = arena.terrain().patch();
				check(patch != null, "the arena's terrain keeps its ground right across");
				check(patch.width() == 16 && patch.minX() % 16 == 0 && patch.minZ() % 16 == 0,
					"the ground is not one whole chunk: " + patch);
				int x = patch.minX() + 8;
				int z = patch.minZ() + 8;
				check(level.getBlockState(new BlockPos(x, level.getMinY(), z)).is(Blocks.BEDROCK),
					"no bedrock floor at the bottom of the chunk: " + level.getBlockState(new BlockPos(x, level.getMinY(), z)));
				check(!level.getBlockState(new BlockPos(x, level.getMinY() + 20, z)).isAir(), "the chunk is not ground all the way down");
				for (int[] out : List.of(new int[] {patch.minX() - 1, z}, new int[] {patch.maxX(), z}, new int[] {x, patch.minZ() - 1},
						new int[] {arena.minChunkX * 16 + 3, arena.minChunkZ * 16 + 3})) {
					check(!solidUnder(level, out[0], out[1]), "not void beside the chunk at " + out[0] + ", " + out[1]);
				}
				ServerPlayer player = connection.getServerPlayer();
				check(patch.holds(player.getBlockX(), player.getBlockZ()), "the player was set down off the chunk, at " + player.blockPosition());
			});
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
