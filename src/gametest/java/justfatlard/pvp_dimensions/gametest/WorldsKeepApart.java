package justfatlard.pvp_dimensions.gametest;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Layout;
import justfatlard.pvp_dimensions.preset.Kinds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.server.MinecraftServer;

import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

/**
 * A world left with its arena still being played leaves nothing for the next world's: the arena
 * there has the same number, and its ground to itself. The world gone back to still has its own.
 */
public final class WorldsKeepApart implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		TestWorldSave save;
		String id;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			id = race(world);
		}
		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			server.waitFor(s -> arena(s) != null, 400);
			check(server.computeOnServer(WorldsKeepApart::courses) == 1, "the world gone back to holds " + server.computeOnServer(WorldsKeepApart::courses) + " courses' ground, not its one");
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			check(race(world).equals(id), "the two arenas are told apart by name, so this shows nothing");
		}
		System.out.println("[pvp-dimensions test] PASSED WorldsKeepApart");
	}

	private static String race(TestSingleplayerContext world) {
		TestServerContext server = world.getServer();
		world.getConnection().waitForChunksRender();
		Tables.start(server, world.getConnection(), Kinds.CART_CROSSING, preset -> {});
		int lanes = server.computeOnServer(s -> arena(s).bases.size()), wanted = server.computeOnServer(s -> arena(s).preset.crossingLanes);
		check(lanes == wanted, "a new world's race was laid with " + lanes + " lanes of " + wanted);
		check(server.computeOnServer(WorldsKeepApart::courses) == 1, "a new world's race has its ground held " + server.computeOnServer(WorldsKeepApart::courses) + " times over");
		return server.computeOnServer(s -> arena(s).id);
	}

	private static int courses(MinecraftServer server) {
		return (int) Layout.areas(arena(server)).stream().filter(area -> area.owner().equals("race")).count();
	}
}
