package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.List;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Combat;
import justfatlard.pvp_dimensions.arena.Crossing;
import justfatlard.pvp_dimensions.arena.CrossingLanes;
import justfatlard.pvp_dimensions.arena.Places;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A race across the rails, played: every lane can be crossed on foot, the carts keep to their lanes
 * past a mob and a fist, being run over costs what the preset says, the dispensers' potions land, a
 * course outlasts a restart with no cart too many, the finish is walked to on the real keys, and
 * nothing is left on the ground when it ends.
 */
public final class CrossingPlays implements FabricClientGameTest {
	private static final double TOUCH = 0.74;

	@Override
	public void runTest(ClientGameTestContext context) {
		everyLaneCanBeCrossed();
		if (!Smoke.full()) return;
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			save = world.getWorldSave();
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> settingsSurvive());
			// A way out in the arena too, which a course has to find room beside.
			Tables.start(server, connection, Kinds.CART_CROSSING, preset -> preset.exitPortal = true);
			server.runOnServer(s -> check(arena(s).bases.size() == arena(s).preset.crossingLanes, arena(s).bases.size() + " lanes laid of " + arena(s).preset.crossingLanes));
			server.waitFor(s -> carts(s).size() == expected(s), 200);
			pictures(context, server, connection);
			keepToTheirLanes(context, server, connection);
			runOver(context, server, connection);
			server.runOnServer(s -> facesTheRails(s, connection.getServerPlayer()));
		}
		try (TestSingleplayerContext world = save.open()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.waitFor(s -> arena(s) != null && carts(s).size() >= expected(s), 400);
			context.waitTicks(40);
			server.runOnServer(s -> {
				check(carts(s).size() == expected(s), carts(s).size() + " carts after a restart, not " + expected(s));
				check(signs(s) == arena(s).preset.crossingDispensers, signs(s) + " bottles after a restart");
				finish(s);
			});
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			for (Preset.CrossingThrows thrown : List.of(Preset.CrossingThrows.HELPFUL, Preset.CrossingThrows.NASTY)) thrownAt(context, server, connection, thrown);
			walked(context, server, connection);
		}
	}

	private static void everyLaneCanBeCrossed() {
		for (Preset.CrossingPace pace : Preset.CrossingPace.values()) {
			for (int count = CrossingLanes.FEWEST; count <= CrossingLanes.MOST; count++) {
				List<CrossingLanes.Lane> lanes = CrossingLanes.of(count, pace, count);
				check(lanes.size() == count, lanes.size() + " lanes laid of " + count);
				double before = 0;
				for (CrossingLanes.Lane lane : lanes) {
					check(lane.speed() >= before, "a lane slower than the one before it");
					before = lane.speed();
					for (int x = -9; x <= 9; x += 3) {
						int wait = 0;
						while (wait < 200 && !clear(lane, x, wait, 7, TOUCH)) wait++;
						check(wait < 200, pace + " lane " + lane.row() + " can't be walked across at " + x);
						boolean swept = false;
						for (int tick = 0; tick < 1000 && !swept; tick++) swept = !clear(lane, x, tick, 0, TOUCH);
						check(swept, "no cart ever comes by " + x + " on lane " + lane.row());
					}
				}
			}
		}
	}

	private static boolean clear(CrossingLanes.Lane lane, double x, long from, int ticks, double room) {
		for (int tick = 0; tick <= ticks; tick++) {
			for (int cart = 0; cart < lane.carts(); cart++) if (Math.abs(x - lane.at(cart, from + tick)) <= room) return false;
		}
		return true;
	}

	private static void settingsSurvive() {
		Preset preset = new Preset();
		preset.finishStyle = Preset.FinishStyle.CROSSING;
		preset.crossingLanes = 5;
		preset.crossingPace = Preset.CrossingPace.WILD;
		preset.crossingHit = Preset.CrossingHit.HURT;
		preset.crossingDispensers = 2;
		preset.crossingThrows = Preset.CrossingThrows.NASTY;
		Preset back = Presets.read(Presets.write(preset));
		check(back.finishStyle == preset.finishStyle && back.crossingLanes == 5 && back.crossingPace == preset.crossingPace
			&& back.crossingHit == preset.crossingHit && back.crossingDispensers == 2 && back.crossingThrows == preset.crossingThrows,
			"a crossing's settings did not survive a save");
	}

	private static void pictures(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		BlockPos start = server.computeOnServer(s -> arena(s).bases.get(0).offset(0, 0, -CrossingLanes.START_DEEP));
		Vec3 line = Vec3.atBottomCenterOf(start);
		Tables.look(context, server, connection, line.add(0, 0, 0.6), line.add(0, 0, 14));
		Tables.shoot(context, "crossing-start");
		server.runOnServer(s -> connection.getServerPlayer().setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
		Tables.look(context, server, connection, line.add(-13, 13, 2), line.add(1, 0, 19));
		Tables.shoot(context, "crossing-above");
		Tables.look(context, server, connection, line.add(5, 3, 20), line.add(-3, 0, 29));
		Tables.picture(context, connection, "cart-crossing");
		server.runOnServer(s -> connection.getServerPlayer().setGameMode(net.minecraft.world.level.GameType.ADVENTURE));
	}

	private static void keepToTheirLanes(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		int[] pig = new int[1];
		server.runOnServer(s -> {
			ServerLevel level = Arenas.level(s, arena(s));
			Mob made = EntityTypes.PIG.create(level, EntitySpawnReason.EVENT);
			made.setNoAi(true);
			made.setPos(Vec3.atBottomCenterOf(arena(s).bases.get(0)));
			check(level.addFreshEntity(made), "no pig");
			pig[0] = made.getId();
			for (Minecart cart : carts(s)) cart.hurtServer(level, level.damageSources().playerAttack(connection.getServerPlayer()), 100);
		});
		for (int i = 0; i < 40; i++) {
			context.waitTicks(3);
			server.runOnServer(s -> {
				Entity there = Arenas.level(s, arena(s)).getEntity(pig[0]);
				check(there != null && there.getVehicle() == null, "a cart picked the pig up");
				check(carts(s).size() == expected(s), "a cart was broken");
				for (Minecart cart : carts(s)) {
					check(onTime(arena(s), cart), "a cart is not where its lane's timetable has it");
				}
			});
		}
		server.runOnServer(s -> Arenas.level(s, arena(s)).getEntity(pig[0]).discard());
	}

	private static boolean onTime(Arena arena, Minecart cart) {
		List<CrossingLanes.Lane> lanes = Crossing.lanes(arena);
		long now = cart.level().getGameTime();
		for (int i = 0; i < lanes.size(); i++) {
			BlockPos rail = arena.bases.get(i);
			if (Math.abs(cart.getZ() - rail.getZ() - 0.5) > 0.01) continue;
			double across = cart.getX() - rail.getX() - 0.5;
			// Within a tick of it: the clock may have moved on since the cart last did.
			for (int n = 0; n < lanes.get(i).carts(); n++) if (Math.abs(across - lanes.get(i).at(n, now)) < 0.7) return true;
		}
		return false;
	}

	private static void runOver(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		for (Preset.CrossingHit cost : Preset.CrossingHit.values()) {
			int last = server.computeOnServer(s -> {
				Arena arena = arena(s);
				arena.preset.crossingHit = cost;
				ServerPlayer player = connection.getServerPlayer();
				player.setHealth(player.getMaxHealth());
				// The second rail of a pair, so the strip before it is not simply the row behind.
				BlockPos rail = arena.bases.get(2);
				player.teleportTo(Arenas.level(s, arena), rail.getX() + 0.5, rail.getY(), rail.getZ() + 0.5, Set.of(), 0, 0, true);
				return rail.getZ();
			});
			server.waitFor(s -> Math.abs(connection.getServerPlayer().getZ() - last - 0.5) > 0.9
				|| Math.abs(connection.getServerPlayer().getX() - arena(s).bases.get(2).getX() - 0.5) > 0.9, 300);
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				CrossingLanes.Lane lane = Crossing.lanes(arena(s)).get(2);
				double strip = last - lane.row() + lane.strip();
				boolean back = player.getZ() >= strip && player.getZ() < strip + CrossingLanes.STRIP_DEEP;
				check(back == (cost == Preset.CrossingHit.BACK), cost + " left them at " + player.getZ() + ", the strip at " + strip);
				check(player.getHealth() < player.getMaxHealth() == (cost == Preset.CrossingHit.HURT), cost + " left them on " + player.getHealth());
			});
			context.waitTicks(30);
		}
	}

	private static void thrownAt(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, Preset.CrossingThrows thrown) {
		Tables.start(server, connection, Kinds.CART_CROSSING, preset -> {
			preset.crossingLanes = 3;
			preset.crossingDispensers = 3;
			preset.crossingThrows = thrown;
		});
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			player.setHealth(player.getMaxHealth());
			BlockPos strip = arena(s).bases.get(1).offset(0, 0, -2);
			player.teleportTo(Arenas.level(s, arena(s)), strip.getX() + 0.5, strip.getY(), strip.getZ() + 0.5, Set.of(), 0, 0, true);
		});
		server.waitFor(s -> {
			ServerPlayer player = connection.getServerPlayer();
			return thrown == Preset.CrossingThrows.HELPFUL ? player.hasEffect(MobEffects.SPEED) && player.hasEffect(MobEffects.JUMP_BOOST)
				: player.hasEffect(MobEffects.SLOWNESS) && player.getHealth() < player.getMaxHealth();
		}, 900);
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			boolean wrong = thrown == Preset.CrossingThrows.HELPFUL ? player.hasEffect(MobEffects.SLOWNESS) : player.hasEffect(MobEffects.SPEED);
			check(!wrong, thrown + " threw one of the others");
			finish(s);
		});
		server.waitFor(s -> arena(s) == null, 600);
	}

	/** To the finish on the forward key alone, let go of wherever a cart is coming. */
	private static void walked(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		// Looking away as it starts: set down facing the rails, or the forward key goes nowhere.
		server.waitFor(s -> Arenas.of(connection.getServerPlayer()) == null && !Places.isArena(connection.getServerPlayer().level().dimension()), 600);
		context.waitTicks(20);
		server.runOnServer(s -> away(connection.getServerPlayer()));
		context.waitTicks(5);
		server.runOnServer(s -> check(connection.getServerPlayer().getYRot() == 90, "the player would not look away"));
		Tables.start(server, connection, Kinds.CART_CROSSING, preset -> {
			preset.crossingLanes = 6;
			preset.crossingPace = Preset.CrossingPace.GENTLE;
			preset.crossingDispensers = 0;
		});
		context.waitTicks(10);
		boolean walking = false;
		boolean won = false;
		for (int tick = 0; tick < 2400 && !won; tick++) {
			boolean go = server.computeOnServer(s -> mayWalk(arena(s), connection.getServerPlayer()));
			if (go != walking) {
				if (go) context.getInput().holdKey(options -> options.keyUp);
				else context.getInput().releaseKey(options -> options.keyUp);
				walking = go;
			}
			context.waitTick();
			won = server.computeOnServer(s -> arena(s) == null || arena(s).closesAt > 0);
		}
		if (walking) context.getInput().releaseKey(options -> options.keyUp);
		check(won, "nobody reached the finish on foot");
		server.runOnServer(s -> {
			check(arena(s).winners.contains(connection.getServerPlayer().getUUID()), "the one who crossed did not win it");
			finish(s);
		});
	}

	private static void away(ServerPlayer player) {
		player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), 90, 0, true);
	}

	/** Set down out of a waiting room, and back from a death. */
	private static void facesTheRails(MinecraftServer server, ServerPlayer player) {
		Arena arena = arena(server);
		away(player);
		Travel.setDown(player, arena, arena.member(player.getUUID()));
		check(player.getYRot() == 0, "set down facing " + player.getYRot());
		away(player);
		var back = Combat.respawn(player, entity -> {});
		check(back != null && back.yRot() == 0, "back from a death facing " + (back == null ? "home" : back.yRot()));
	}

	private static boolean mayWalk(Arena arena, ServerPlayer player) {
		List<CrossingLanes.Lane> lanes = Crossing.lanes(arena);
		for (int i = 0; i < lanes.size(); i++) {
			BlockPos rail = arena.bases.get(i);
			double to = rail.getZ() + 0.5 - player.getZ();
			// Up to the edge of a rail, not yet on it: over only with the whole way clear.
			if (to > TOUCH && to < TOUCH + 0.35) {
				return clear(lanes.get(i), player.getX() - rail.getX() - 0.5, player.level().getGameTime() - 6, 18, 0.9);
			}
		}
		return true;
	}

	private static void finish(MinecraftServer server) {
		Arena arena = arena(server);
		ServerLevel level = Arenas.level(server, arena);
		AABB ground = ground(arena);
		Arenas.end(server, arena, "the test is done with it");
		check(level.getEntitiesOfClass(Minecart.class, ground, Entity::isAlive).isEmpty(), "carts left when it ended");
		check(level.getEntitiesOfClass(Display.ItemDisplay.class, ground, Entity::isAlive).isEmpty(), "bottles left when it ended");
	}

	private static int expected(MinecraftServer server) {
		return Crossing.lanes(arena(server)).stream().mapToInt(CrossingLanes.Lane::carts).sum();
	}

	private static List<Minecart> carts(MinecraftServer server) {
		return Arenas.level(server, arena(server)).getEntitiesOfClass(Minecart.class, ground(arena(server)), Entity::isAlive);
	}

	private static int signs(MinecraftServer server) {
		return Arenas.level(server, arena(server)).getEntitiesOfClass(Display.ItemDisplay.class, ground(arena(server)), Entity::isAlive).size();
	}

	private static AABB ground(Arena arena) {
		var footprint = arena.footprint();
		return new AABB(footprint.minX(), -64, footprint.minZ(), footprint.maxX(), 320, footprint.maxZ());
	}
}
