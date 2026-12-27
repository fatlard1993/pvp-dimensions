package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.List;
import java.util.Map;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.OpenScreenS2C;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.pvp_dimensions.Access;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import justfatlard.pvp_dimensions.ui.MainScreen;
import justfatlard.pvp_dimensions.ui.PickScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

/**
 * The menu and the loadout screen are never taller than the player's window: in a game with nine
 * loadouts, with three running, six presets to start and one of them picked.
 */
public final class MenusFit implements FabricClientGameTest {
	private static final int GAMES = 3;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			server.runOnServer(s -> {
				Access.grant(connection.getServerPlayer(), Access.Tier.ADMIN);
				for (int i = 0; i < 6; i++) {
					Preset preset = Kinds.DEATHMATCH.make();
					preset.name = "Fit " + i;
					preset.waitingRoom = false;
					preset.forUsers = true;
					preset.adjustable.addAll(justfatlard.pvp_dimensions.preset.Fields.adjustableKeys());
					while (preset.loadouts.size() < 8) {
						Preset.Loadout loadout = new Preset.Loadout();
						loadout.name = "Loadout " + (preset.loadouts.size() + 2);
						preset.loadouts.add(loadout);
					}
					Presets.save("fit-" + i, preset);
				}
			});
			for (int i = 0; i < GAMES; i++) {
				int game = i, running = i + 1;
				server.runOnServer(s -> check(Arenas.start(s, connection.getServerPlayer(), "fit-" + game, Presets.get("fit-" + game),
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, game == GAMES - 1), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					}) != null, "no arena"));
				server.waitFor(s -> Arenas.running(s).size() == running && (game < GAMES - 1 || Arenas.of(connection.getServerPlayer()) != null), 2400);
			}
			context.waitTicks(40);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				MainScreen.showAll(player);
				press(player, "pick:fit-0");
			});
			check(server.computeOnServer(s -> PandoricalApi.getOpenScreenId(connection.getServerPlayer().getUUID())) != null, "no menu is open");
			fits(context, connection, "menu", 200);
			server.runOnServer(s -> PickScreen.show(connection.getServerPlayer(), Arenas.of(connection.getServerPlayer())));
			fits(context, connection, "loadouts", 200);
			server.runOnServer(s -> {
				PandoricalApi.screens().close(connection.getServerPlayer(), PandoricalApi.getOpenScreenId(connection.getServerPlayer().getUUID()));
				for (Arena arena : List.copyOf(Arenas.running(s))) Arenas.end(s, arena, "the test is over");
				for (int i = 0; i < 6; i++) Presets.delete("fit-" + i);
				Presets.settle();
			});
			System.out.println("[pvp-dimensions test] PASSED MenusFit");
		}
	}

	private static void fits(ClientGameTestContext context, TestServerConnection connection, String name, int least) {
		context.waitTicks(10);
		Pictures.frame(context, connection, "pvp-fit-" + name);
		int[] sizes = context.computeOnClient(client -> {
			var screen = client.gui.screen();
			try {
				// Pandorical's screen is a client class, which a mod's tests do not compile against.
				var definition = screen.getClass().getDeclaredField("screenDef");
				definition.setAccessible(true);
				return new int[] {((OpenScreenS2C) definition.get(screen)).height(), screen.height};
			} catch (ReflectiveOperationException | NullPointerException e) {
				throw new AssertionError("the " + name + " is not open, but " + screen, e);
			}
		});
		System.out.println("FITS %s: %d tall in a window of %d".formatted(name, sizes[0], sizes[1]));
		check(sizes[0] >= least, "the " + name + " is only " + sizes[0] + " tall, so it does not show all this test is about");
		check(sizes[0] <= sizes[1], "the " + name + " is " + sizes[0] + " tall, in a window of " + sizes[1]);
	}

	private static void press(ServerPlayer player, String component) {
		String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", Map.of()));
	}
}
