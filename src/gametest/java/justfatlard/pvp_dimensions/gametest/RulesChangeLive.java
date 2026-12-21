package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;

/**
 * A fight under way: minutes added to its clock, its time limit taken off, and its preset's edits
 * reaching it, the ones a fight reads as it goes and not the rest.
 */
public final class RulesChangeLive implements FabricClientGameTest {
	private static final String ID = "rules-live";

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
				Presets.save(ID, preset);
				check(Arenas.start(s, connection.getServerPlayer(), ID, Presets.get(ID),
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					}) != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE, 2400);
			server.runOnServer(s -> {
				Arena arena = arena(s);
				long before = arena.endsAt;
				check(before > 0, "a deathmatch has no time limit to add to");
				check(Arenas.moreTime(s, arena, 10, "Test") == null, "ten minutes more was refused");
				check(arena.endsAt == before + 10 * 60_000L, "ten more minutes moved the end by " + (arena.endsAt - before) / 1000 + "s");

				// An edit to the preset: the kills to win and the length reach the fight, the ground does not.
				Preset edited = Presets.copy(Presets.get(ID));
				int kills = edited.killTarget == 5 ? 10 : 5;
				edited.killTarget = kills;
				edited.lifeMinutes = 30;
				int size = arena.preset.size;
				edited.size = size + 2;
				Presets.save(ID, edited);
				check(arena.preset.killTarget == kills, "the kills to win stayed " + arena.preset.killTarget + " after the preset said " + kills);
				check(arena.endsAt == arena.liveAt + 30 * 60_000L, "the fight's length did not follow the preset's thirty minutes");
				check(arena.preset.size == size, "the ground's size changed mid-fight");

				check(Arenas.moreTime(s, arena, 0, "Test") == null, "taking the limit off was refused");
				check(arena.endsAt == 0, "the fight still ends at " + arena.endsAt);
				check(Arenas.moreTime(s, arena, 10, "Test") != null, "minutes were added to a fight with no limit");
			});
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
