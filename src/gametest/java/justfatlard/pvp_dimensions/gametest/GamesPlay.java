package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Games;
import justfatlard.pvp_dimensions.arena.Goals;
import justfatlard.pvp_dimensions.arena.Levels;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.preset.Fields;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/**
 * Another mod's game and rule, through every seam the arena gives them: offered in the editor and
 * kept in the preset file, a missing game read as lasting till time's up, played alone a level at
 * a time with later levels shut until the one before is solved, and in the arena its beginning,
 * arrivals, seconds, scoreboard line, clicks, guide, solves, departures and end all heard.
 */
public final class GamesPlay implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				ArenaGame game = Games.game(TestGame.ID);
				check(game != null, "the test game was not found: " + Games.games());
				check(Games.rule(TestRule.ID) != null, "the test rule was not found: " + Games.rules());

				Preset kind = Games.kind(game);
				check(kind.activeGoal() == Preset.Goal.GAME && kind.game.equals(TestGame.ID), "a new preset of the game is not played for it");
				check(Fields.of(kind).stream().anyMatch(field -> field.key.equals("rule_pvp-dimensions-gametest_test_rule")),
					"the editor offers no setting for the test rule");
				var pad = Fields.of(kind).stream().filter(field -> field.key.equals("setting_pvp-dimensions-gametest_pad")).findFirst();
				check(pad.isPresent(), "the editor offers no field for the game's own setting");
				check(pad.get().set(kind, "3") == null && Games.number(kind, TestGame.PAD) == 3, "the game's setting did not take 3: " + kind.settings);
				kind.rules.add(TestRule.ID);
				Preset copy = Presets.copy(kind);
				check(Games.number(copy, TestGame.PAD) == 3, "the game's setting was lost writing the preset out: " + copy.settings);
				kind.settings.clear();
				check(copy.game.equals(TestGame.ID) && copy.rules.equals(java.util.List.of(TestRule.ID)),
					"the game or the rule was lost writing the preset out: " + copy.game + " " + copy.rules);
				copy.game = "nobody:here";
				check(copy.activeGoal() == Preset.Goal.TIME, "a game this server hasn't got is still played for");

				ServerPlayer player = connection.getServerPlayer();
				Games.play(player, TestGame.ID, 2);
				check(Arenas.demos(s).isEmpty() && Arenas.preparingDemos() == 0, "level 2 started before level 1 was solved");
				Games.play(player, TestGame.ID, 0);
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) != null, 2400);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Arenas.of(player);
				check(arena != null && arena.solo.equals(TestGame.ID), "the player is not playing the game alone");
				check(arena.title().equals("Test game"), "the game is titled like a demo or an arena: " + arena.title());
				check(Arenas.running(s).isEmpty(), "a game played alone is listed among the arenas anyone can join");
				check(TestGame.begun == 1 && TestGame.firstLevel == 1, "begun " + TestGame.begun + " times, at level " + TestGame.firstLevel);
				check(TestGame.joined.getOrDefault(player.getUUID(), 0) == 1, "arriving was heard " + TestGame.joined + " times");
				check(TestGame.guide != null && TestGame.guide.here(), "the game's guide is not standing");
				check("Testing level 1".equals(Goals.status(arena, player.getUUID())), "the scoreboard line is " + Goals.status(arena, player.getUUID()));
				check(Games.useBlock(player, player.level(), TestGame.gold, InteractionHand.MAIN_HAND) == InteractionResult.FAIL,
					"the game's refusal of a click was not passed on");
				check(TestGame.pads[0] != null && TestGame.pads[1] != null, "no room was found for a test pad: " + java.util.Arrays.toString(TestGame.pads));
				int apart = Math.max(Math.abs(TestGame.pads[0].getX() - TestGame.pads[1].getX()), Math.abs(TestGame.pads[0].getZ() - TestGame.pads[1].getZ()));
				check(apart > 2 * TestGame.PAD.byDefault(), "two pieces asked for at one spot overlap: " + java.util.Arrays.toString(TestGame.pads));
				check(Goals.protectedBlock(arena, TestGame.pads[0], null), "a guarded piece can be broken");
				check(TestGame.dock != null, "no room was found for a piece on the pond");
				for (int dx = -TestGame.DOCK; dx <= TestGame.DOCK; dx++) {
					for (int dz = -TestGame.DOCK; dz <= TestGame.DOCK; dz++) {
						var under = player.level().getBlockState(TestGame.dock.offset(dx, -1, dz));
						check(under.getFluidState().is(FluidTags.WATER), "a piece asked for on water paved it: " + under + " under " + TestGame.dock.offset(dx, 0, dz));
					}
				}
				check(Games.chat(player, "guess a cat") && TestGame.heard.contains("guess a cat"), "the game did not take a guess said in chat");
				check(!Games.chat(player, "hello"), "the game took chat it had no use for");
				arena.preset.rules.add(TestRule.ID);
			});
			server.waitFor(s -> Levels.solved(connection.getServerPlayer(), TestGame.ID) == 1 && TestRule.ticks >= 2, 200);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Travel.goHome(player, Arenas.of(player), Travel.Why.COMMAND);
				check(TestGame.left == 1, "leaving was heard " + TestGame.left + " times");
			});
			server.waitFor(s -> Arenas.demos(s).isEmpty(), 200);

			server.runOnServer(s -> {
				check(TestGame.ended == 1, "the end was heard " + TestGame.ended + " times");
				check(!TestGame.guide.here(), "the guide outlived its arena");
				Games.play(connection.getServerPlayer(), TestGame.ID, 2);
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) != null, 2400);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				check(TestGame.firstLevel == 2, "level 2, open now, started at " + TestGame.firstLevel);
				Travel.goHome(player, Arenas.of(player), Travel.Why.COMMAND);
			});
			server.waitFor(s -> Arenas.demos(s).isEmpty(), 200);
		}
	}
}
