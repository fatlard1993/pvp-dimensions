package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.pvp_dimensions.Access;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Field;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import justfatlard.pvp_dimensions.ui.EditorScreen;
import justfatlard.pvp_dimensions.ui.MainScreen;
import justfatlard.pvp_dimensions.world.Maze;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * The docs site's own pictures: arenas of a few kinds seen from outside, a fight from inside one,
 * the menu and the editor. {@code site/shots/take} runs it; without {@code -Ppictures} it does nothing.
 */
public final class SitePictures implements FabricClientGameTest {
	private static final long SEED = 20261229L;

	/** Where the camera stands and what it looks at. */
	private record View(Vec3 from, Vec3 at) {}

	private ClientGameTestContext context;
	private TestServerContext server;
	private TestServerConnection connection;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		this.context = context;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			server = world.getServer();
			connection = world.getConnection();
			Pictures.stage(context, server, Pictures.MORNING);
			menus();

			picture("sky-islands", Kinds.SKY_ISLANDS, p -> {
				p.lives = Preset.Lives.OFF;
				p.endWhenOneSideLeft = false;
			}, arena -> corner(arena, 0.6, 0.4));
			picture("one-chunk", Kinds.ONE_CHUNK, p -> {}, arena -> {
				Vec3 middle = middle(arena);
				return new View(middle.add(30, 8, 34), middle.add(0, -22, 0));
			});
			picture("team-walls", Kinds.TEAM_BATTLE, p -> {
				p.teams = 4;
				p.wallsFall = 0;
				p.teamBases = Preset.BaseStyle.TOWER;
			}, arena -> corner(arena, 0.72, 0.6));
			picture("maze", Kinds.DEATHMATCH, p -> {
				p.shape = Preset.Shape.MAZE;
				p.mazeLayout = Maze.Layout.ROUND;
			}, arena -> corner(arena, 0.55, 0.6));
			picture("pool", Kinds.POOL, p -> {}, arena -> {
				Vec3 table = Vec3.atLowerCornerOf(arena.bases.getFirst());
				return new View(table.add(-3, 6, -4), table.add(13, 0, 7));
			});
			picture("battleship", Kinds.BATTLESHIP, p -> {}, arena -> {
				Vec3 waters = Vec3.atLowerCornerOf(arena.bases.get(0));
				Vec3 fleet = Vec3.atLowerCornerOf(arena.bases.get(2));
				Vec3 between = waters.add(fleet).scale(0.5).add(5, 0, 5);
				return new View(between.add(between.x > arena.footprint().centerX() ? -16 : 16, 10, 0), between);
			});
			picture("soccer", Kinds.SOCCER, p -> {}, arena -> {
				Vec3 net = Vec3.atBottomCenterOf(arena.bases.getFirst());
				Vec3 ball = new Vec3(arena.footprint().centerX(), net.y, arena.footprint().centerZ());
				Vec3 back = ball.subtract(net).normalize();
				return new View(ball.add(back.scale(6)).add(-back.z * 4, 4, back.x * 4), net.add(ball).scale(0.5));
			});
			picture("golf", Kinds.GOLF, p -> {}, arena -> {
				ServerLevel level = Arenas.level(connection.getServerPlayer().level().getServer(), arena);
				Vec3 cup = Vec3.atBottomCenterOf(arena.bases.getFirst());
				Vec3 from = Pictures.vantage(level, cup.add(0, 1, 0), 11, 4, 30);
				return new View(from == null ? cup.add(8, 6, 8) : from, cup.add(0, 1, 0));
			});
			fight();
			System.out.println("[pvp-dimensions test] PASSED SitePictures");
		}
	}

	/** An arena of this kind with nobody in it, seen from where {@code view} says. */
	private void picture(String name, Kinds kind, Consumer<Preset> tweak, Function<Arena, View> view) {
		server.runOnServer(s -> {
			Preset preset = kind.make();
			preset.waitingRoom = false;
			tweak.accept(preset);
			check(Arenas.start(s, null, name, preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, false), complaint -> {
				throw new AssertionError("the arena would not start: " + complaint);
			}) != null, "no arena");
		});
		server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE, 2400);
		context.waitTicks(40);
		server.runOnServer(s -> {
			View seen = view.apply(arena(s));
			stand(connection.getServerPlayer(), Arenas.level(s, arena(s)), seen.from, seen.at);
		});
		Pictures.shoot(context, connection, name);
		server.runOnServer(s -> Arenas.end(s, arena(s), "the picture is taken"));
		server.waitFor(s -> arena(s) == null, 400);
	}

	/** The client in a deathmatch with two others in front of it, the score in the corner. */
	private void fight() {
		List<ServerPlayer> others = new ArrayList<>();
		server.runOnServer(s -> {
			Preset preset = Kinds.DEATHMATCH.make();
			preset.waitingRoom = false;
			connection.getServerPlayer().setGameMode(GameType.SURVIVAL);
			check(Arenas.start(s, connection.getServerPlayer(), "fight", preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
				throw new AssertionError("the arena would not start: " + complaint);
			}) != null, "no arena");
		});
		server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE && Arenas.of(connection.getServerPlayer()) != null, 2400);
		server.runOnServer(s -> {
			Arena arena = arena(s);
			ServerPlayer me = connection.getServerPlayer();
			for (String name : List.of("Ann", "Ben")) {
				ServerPlayer other = ChasePlays.join(s, name);
				ChasePlays.enter(s, other);
				others.add(other);
			}
			arena.member(me.getUUID()).kills = 6;
			arena.member(others.get(0).getUUID()).kills = 8;
			arena.member(others.get(1).getUUID()).kills = 3;

			ServerLevel level = Arenas.level(s, arena);
			BlockPos ground = level(level, arena);
			Pictures.clearAround(level, ground, 14, 20);
			Vec3 spot = Vec3.atBottomCenterOf(ground);
			Vec3 mine = spot.add(0, 0, 5);
			face(me, level, mine, spot.add(0, 1, 0));
			for (int i = 0; i < others.size(); i++) {
				Vec3 theirs = Vec3.atBottomCenterOf(Pictures.ground(level, ground.getX() + (i == 0 ? -2 : 2), ground.getZ() - i));
				face(others.get(i), level, theirs, mine.add(0, 1.4, 0));
				others.get(i).doTick();
			}
		});
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden()) client.gui.hud.toggle();
			client.gui.toastManager().clear();
		});
		context.waitTicks(200);
		Pictures.shoot(context, connection, "fight");
		server.runOnServer(s -> {
			Arenas.end(s, arena(s), "the picture is taken");
			others.forEach(ChasePlays::leave);
		});
	}

	/** The menu with a few games to start and one picked, and the editor open on its arena. */
	private void menus() {
		server.waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			Access.grant(player, Access.Tier.ADMIN);
			for (String id : List.copyOf(Presets.ids())) Presets.delete(id);
			for (Kinds kind : List.of(Kinds.CAPTURE_THE_FLAG, Kinds.DEATHMATCH, Kinds.GOLF, Kinds.HOLD_THE_LINE, Kinds.SKY_ISLANDS, Kinds.TAG)) {
				Presets.save(null, kind.make());
			}
			MainScreen.showAll(player);
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, "pick:capture_the_flag", "click", Map.of()));
		});
		context.waitTicks(20);
		Pictures.shootScreen(context, connection, "menu");
		for (Field.Section section : List.of(Field.Section.GAME, Field.Section.ARENA)) {
			server.runOnServer(s -> EditorScreen.show(connection.getServerPlayer(), "capture_the_flag", section));
			context.waitTicks(20);
			Pictures.shootScreen(context, connection, section == Field.Section.ARENA ? "editor" : "editor-game");
		}
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			PandoricalApi.screens().close(player, PandoricalApi.getOpenScreenId(player.getUUID()));
		});
		context.waitTicks(10);
	}

	private static Vec3 middle(Arena arena) {
		return new Vec3(arena.footprint().centerX(), arena.surfaceY, arena.footprint().centerZ());
	}

	/** From off a corner, so many arena widths out and up, down across all of it. */
	private static View corner(Arena arena, double out, double up) {
		double width = arena.footprint().width();
		Vec3 middle = middle(arena);
		return new View(middle.add(width * out, width * up, width * out), middle);
	}

	/** The levellest patch of the arena's ground wide enough for three people, on grass. */
	private static BlockPos level(ServerLevel level, Arena arena) {
		var ground = arena.footprint();
		BlockPos best = null;
		int least = Integer.MAX_VALUE;
		for (int x = ground.minX() + 16; x < ground.maxX() - 16; x += 3) for (int z = ground.minZ() + 16; z < ground.maxZ() - 16; z += 3) {
			int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
			boolean wet = false;
			for (int dx = -4; dx <= 4; dx += 2) for (int dz = -8; dz <= 6; dz += 2) {
				BlockPos top = Pictures.ground(level, x + dx, z + dz);
				low = Math.min(low, top.getY());
				high = Math.max(high, top.getY());
				wet |= !level.getFluidState(top.below()).isEmpty();
			}
			if (!wet && high - low < least) {
				least = high - low;
				best = Pictures.ground(level, x, z);
			}
		}
		check(best != null, "nowhere to stand");
		return best;
	}

	private static void stand(ServerPlayer player, ServerLevel level, Vec3 from, Vec3 at) {
		player.setGameMode(GameType.SPECTATOR);
		face(player, level, from, at);
	}

	private static void face(ServerPlayer player, ServerLevel level, Vec3 from, Vec3 at) {
		double dx = at.x - from.x, dy = at.y - (from.y + 1.62), dz = at.z - from.z;
		float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.teleportTo(level, from.x, from.y, from.z, java.util.Set.of(), yaw, pitch, true);
	}
}
