package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Sounds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;

/**
 * A player in an arena whose preset sounds tense hears it: their client is sent the hush, the
 * strands kept silent and the one played, by pvp-dimensions' name. Once the arena ends and they
 * are home, each of those is sent back to nought.
 */
public final class ArenaSounds implements FabricClientGameTest {
	private static final String HUSH = "pvp-dimensions|hush";
	private static final String BIRDS = "pvp-dimensions|mute:pandorical:birds";
	private static final String WIND = "pvp-dimensions|play:pandorical:wind_howl_low";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			check(heard(HUSH) == 0.0F && heard(BIRDS) == 0.0F, "the arena's sounds were sent before there was an arena");

			server.runOnServer(s -> {
				Preset preset = Kinds.DEATHMATCH.make();
				preset.waitingRoom = false;
				Sounds.setMood(preset, "tense");
				check("tense".equals(Sounds.moodKey(preset)), "the tense mood does not read back as tense");
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "sounds-test", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);

			context.waitFor(client -> Math.abs(heard(HUSH) - 0.7F) < 0.001F && heard(BIRDS) == 1.0F && heard(WIND) == 1.0F, 200);

			server.runOnServer(s -> Arenas.end(s, arena(s), "the test is done"));
			server.waitFor(s -> !justfatlard.pvp_dimensions.arena.Places.isArena(connection.getServerPlayer().level().dimension()), 1200);
			context.waitFor(client -> heard(HUSH) == 0.0F && heard(BIRDS) == 0.0F && heard(WIND) == 0.0F, 200);
		}
	}

	/**
	 * What the client was last sent by this name, as Pandorical's ambience holds it. Its client
	 * classes are on the game's classpath but not the tests' compile one, so it is asked by name.
	 */
	private static float heard(String name) {
		try {
			return (float) Class.forName("justfatlard.pandorical.client.ambience.Ambience")
				.getMethod("sent", String.class).invoke(null, name);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Pandorical's client ambience can't be asked what it was sent", e);
		}
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.get(0);
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
