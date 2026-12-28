package justfatlard.pvp_dimensions.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import justfatlard.pvp_dimensions.ui.GameHud;
import justfatlard.pvp_dimensions.arena.Scoreboard;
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
import java.util.List;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.arena.Layout;
import justfatlard.pvp_dimensions.arena.Markers;
import justfatlard.pvp_dimensions.arena.Spawns;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

/**
 * Another mod's game and rule, through every seam the arena gives them: offered in the editor and
 * kept in the preset file, a missing game read as lasting till time's up, played alone a level at
 * a time with later levels shut until the one before is solved, and in the arena its beginning,
 * arrivals, seconds, scoreboard line, clicks, guide, pieces, solves, departures and end all heard.
 * Then from a preset in two teams: its teams, starts and clock known as it begins, a hit it stops,
 * a monster it keeps, a respawn, the hill holding only the spot it moved to, and a piece built on
 * a step standing on the yard it is given.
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
			server.waitFor(s -> GameHud.showing(connection.getServerPlayer()), 100);
			boolean hidden = context.computeOnClient(client -> client.gui.hud.isHidden());
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("game_hint").disableCounterPrefix());
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());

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
				var board = Scoreboard.of(s, arena, arena.member(player.getUUID()));
				check(board != null && TestGame.HINT.equals(board.hint()) && "Testing level 1".equals(board.footer()),
					"the corner board does not carry the game's line and its hint: " + board);
				check(GameHud.showing(player), "a game another mod brings has no board on the screen");
				check(Games.useBlock(player, player.level(), TestGame.gold, InteractionHand.MAIN_HAND) == InteractionResult.FAIL,
					"the game's refusal of a click was not passed on");
				check(TestGame.pads[0] != null && TestGame.pads[1] != null, "no room was found for a test pad: " + java.util.Arrays.toString(TestGame.pads));
				int apart = Math.max(Math.abs(TestGame.pads[0].getX() - TestGame.pads[1].getX()), Math.abs(TestGame.pads[0].getZ() - TestGame.pads[1].getZ()));
				check(apart > 2 * TestGame.PAD.byDefault(), "two pieces asked for at one spot overlap: " + java.util.Arrays.toString(TestGame.pads));
				check(Goals.protectedBlock(arena, TestGame.pads[0], null), "a guarded piece can be broken");
				// A block a player puts down on a guarded piece is theirs to break; the piece is not.
				BlockPos mine = TestGame.pads[0].above();
				net.minecraft.world.item.ItemStack stone = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE);
				((net.minecraft.world.item.BlockItem) stone.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(player, InteractionHand.MAIN_HAND, stone,
					new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(TestGame.pads[0]), net.minecraft.core.Direction.UP, TestGame.pads[0], false)));
				check(player.level().getBlockState(mine).is(Blocks.STONE), "the test could not put a block down on the pad: " + player.level().getBlockState(mine));
				check(!Goals.protectedBlock(arena, mine, player), "a block a player put down on a guarded piece can't be broken");
				check(Goals.protectedBlock(arena, TestGame.pads[0], player), "the piece under a player's block can be broken");
				check(player.gameMode.destroyBlock(mine) && player.level().getBlockState(mine).isAir(), "the player's own block did not break");
				player.level().setBlockAndUpdate(mine, Blocks.GOLD_BLOCK.defaultBlockState());
				check(Goals.protectedBlock(arena, mine, player), "a block the game set where a player's was broken is still taken for theirs");
				player.level().setBlockAndUpdate(mine, Blocks.AIR.defaultBlockState());
				var hiding = player.level().getServer().getScoreboard().getPlayersTeam(player.getScoreboardName());
				check(hiding != null && hiding.getNameTagVisibility() == net.minecraft.world.scores.Team.Visibility.NEVER,
					"a game that hides names left them over heads alone: " + (hiding == null ? "on no team" : hiding.getNameTagVisibility()));
				check(TestGame.dock != null, "no room was found for a piece on the pond");
				for (int dx = -TestGame.DOCK; dx <= TestGame.DOCK; dx++) {
					for (int dz = -TestGame.DOCK; dz <= TestGame.DOCK; dz++) {
						var under = player.level().getBlockState(TestGame.dock.offset(dx, -1, dz));
						check(under.getFluidState().is(FluidTags.WATER), "a piece asked for on water paved it: " + under + " under " + TestGame.dock.offset(dx, 0, dz));
					}
				}
				GameRun run = GameRun.of(player);
				check(run != null && run.id().equals(arena.id), "the player's run is not their arena's");
				check(TestGame.dock.equals(run.placed("test_dock")), "the dock is not found by its name: " + run.placed("test_dock"));
				run.release("test_pad");
				check(run.placed("test_pad") == null, "a released piece is still found by its name");
				check(!player.level().getBlockState(TestGame.pads[0]).is(Blocks.EMERALD_BLOCK), "a released piece's ground was not put back");
				check(run.place("test_pad", arena.footprint().width() / 2 + 12, arena.footprint().width() / 2, TestGame.PAD.byDefault(), 3, true) != null,
					"a released piece's room was not free again");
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

			inTeams(context, server, connection);
		}
	}

	/**
	 * The game from a preset played in two teams: what it knows of them as it begins, the clock, a
	 * hit it stops, a monster it keeps, a respawn, and the hill letting go of where it stood.
	 */
	private static void inTeams(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
		net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) heard.add(message.getString());
		});
		server.runOnServer(s -> {
			Preset preset = Games.kind(Games.game(TestGame.ID));
			preset.waitingRoom = false;
			preset.mode = Preset.Mode.TEAMS;
			preset.teams = 2;
			preset.pvp = false;
			preset.lifeMinutes = 10;
			Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "games-in-teams", preset,
				new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
					throw new AssertionError("the arena would not start: " + complaint);
				});
			check(pending != null, "no arena");
		});
		server.waitFor(s -> {
			Arena arena = Arenas.of(connection.getServerPlayer());
			return arena != null && arena.phase == Arena.Phase.LIVE && connection.getServerPlayer().level().dimension().equals(arena.dimension);
		}, 2400);

		Entity[] zombies = new Entity[2];
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Arena arena = Arenas.of(player);
			check(TestGame.teams == 2, "the game began knowing of " + TestGame.teams + " teams");
			check(TestGame.teamNames.size() == 2 && !TestGame.teamNames.get(0).equals(TestGame.teamNames.get(1)) && !TestGame.teamNames.get(0).isBlank(),
				"the teams are called " + TestGame.teamNames);
			BlockPos red = TestGame.starts.get(0);
			BlockPos blue = TestGame.starts.get(1);
			check(Math.max(Math.abs(red.getX() - blue.getX()), Math.abs(red.getZ() - blue.getZ())) > arena.footprint().width() / 4,
				"the teams start on top of each other: " + TestGame.starts);
			for (BlockPos start : TestGame.starts) {
				check(Spawns.solid(player.level().getBlockState(start.below())) && !Spawns.solid(player.level().getBlockState(start)),
					"a team's start is not on the ground: " + start + " on " + player.level().getBlockState(start.below()));
			}
			check(heard.stream().anyMatch(line -> line.startsWith("Go! ")) && heard.stream().noneMatch(line -> line.startsWith("Fight!")),
				"a peaceful arena did not start with Go!: " + heard);
			check(TestGame.secondsLeft > 9 * 60 && TestGame.secondsLeft <= 10 * 60, "the clock read " + TestGame.secondsLeft + " seconds as it began");

			var untouchable = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
			untouchable.addTag(TestGame.UNTOUCHABLE);
			var attack = net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.invoker();
			check(attack.interact(player, player.level(), InteractionHand.MAIN_HAND, untouchable, null) == InteractionResult.FAIL,
				"a hit the game stops was let land");
			check(attack.interact(player, player.level(), InteractionHand.MAIN_HAND, EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND), null)
				== InteractionResult.PASS, "a hit the game has no say over was stopped");

			GameRun run = GameRun.of(player);
			for (int i = 0; i < zombies.length; i++) {
				zombies[i] = EntityTypes.ZOMBIE.create(player.level(), EntitySpawnReason.SPAWNER);
				zombies[i].setPos(Vec3.atBottomCenterOf(arena.footprint().center(arena.surfaceY)).add(i * 12, 2, 0));
				if (i == 0) run.keep(zombies[i]);
				player.level().addFreshEntity(zombies[i]);
			}
		});
		context.waitTicks(20);
		server.runOnServer(s -> {
			check(!zombies[0].isRemoved(), "a monster the game kept was sent away: " + zombies[0].getRemovalReason());
			check(zombies[1].isRemoved(), "a monster nobody kept stayed, so keeping one proves nothing");
			zombies[0].discard();
			ServerPlayer player = connection.getServerPlayer();
			player.setGameMode(GameType.SURVIVAL);
			player.kill(player.level());
		});
		server.waitFor(s -> connection.getServerPlayer().isDeadOrDying(), 100);
		// Respawned as a player does, from the death screen.
		context.runOnClient(client -> client.player.respawn());
		server.waitFor(s -> connection.getServerPlayer().isAlive(), 200);
		context.waitTicks(20);
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Arena arena = Arenas.of(player);
			Arena.Member member = arena == null ? null : arena.member(player.getUUID());
			check(TestGame.respawned == 1, "a respawn was heard " + TestGame.respawned + " times: back in " + player.level().dimension()
				+ (arena == null ? ", in no arena" : ", the arena in " + arena.dimension + ", " + arena.phase)
				+ (member == null ? ", no member" : member.out ? ", out" : ", still in")
				+ (Visit.of(player) == null ? ", no visit" : ", visiting " + Visit.of(player).arena() + " (this is " + (arena == null ? "none" : arena.id) + ")"));
		});

		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Arena arena = Arenas.of(player);
			ServerLevel level = (ServerLevel) player.level();
			String slope = justfatlard.pvp_dimensions.arena.Slopes.mouthOnAStep(level, arena);
			check(slope == null, slope);
			Markers.placeHill(level, arena, false);
			BlockPos first = arena.marker;
			for (int tries = 0; tries < 8 && arena.marker.distManhattan(first) < 10; tries++) Markers.placeHill(level, arena, true);
			check(arena.marker.distManhattan(first) >= 10, "the hill would not move away from " + first);
			long held = Layout.areas(arena).stream().filter(area -> area.owner().equals("hill")).count();
			Layout.Area hill = Layout.find(arena, "hill");
			check(held == 1 && hill != null && hill.contains(arena.marker), "the hill holds " + held + " spots, not the one it moved to at " + arena.marker);
			var side = s.getScoreboard().getPlayersTeam(player.getScoreboardName());
			check(side != null && side.getNameTagVisibility() == net.minecraft.world.scores.Team.Visibility.NEVER,
				"a game that hides names left them over teams' heads: " + (side == null ? "on no team" : side.getNameTagVisibility()));
			GameRun run = GameRun.of(player);
			run.watch(player);
			check(GameRun.of(player) == null && !run.players().contains(player) && player.gameMode() == net.minecraft.world.level.GameType.SPECTATOR,
				"a player the game set watching is still playing: " + player.gameMode());
			Arenas.end(s, arena, "the test is over");
		});
		server.waitFor(s -> Arenas.running(s).isEmpty(), 400);
	}
}
