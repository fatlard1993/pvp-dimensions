package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A race across the rails: one walled course with everyone on the same line at one end, the finish
 * the whole width of the other, and minecarts dashing back and forth between, in lanes that come
 * thicker and faster toward the finish with safe strips between them.
 *
 * <p>Some carts carry a dispenser and lob a splash potion at whoever is near, where they stood when
 * it was thrown. The bottle floats over the cart: outlined aqua where it helps, red where it harms.
 *
 * <p>{@link Arena#bases} is the middle of each lane, start to finish, saved with the arena; the rest
 * is worked out from those, so a course carries on after a restart.
 */
public final class Crossing {
	private Crossing() {}

	private static final String OWNER = "race";
	private static final int WALL = CrossingLanes.HALF_TRACK + 1;
	private static final int WALL_HEIGHT = 4;
	/** Nothing to see over the walls, but nobody jumps out, however high a potion sends them. */
	private static final int HEADROOM = 8;

	/** Between a player and a cart, middle to middle: half of each, and a graze let go. */
	private static final double TOUCH = 0.74;
	private static final double CART_TOP = 0.7;
	private static final int GRACE = 20;
	/** How far behind the server a client draws a cart. */
	private static final int DRAWN_BEHIND = 3;
	private static final int MOST_LAG = 10;

	private static final double THROW_REACH = 10;
	private static final int THROW_EVERY = 60;
	private static final int THROW_WARNING = 12;
	private static final int THROW_FLIGHT = 16;
	private static final double THROW_GRAVITY = 0.05;

	private static final int HELPS = 0x33E6FF;
	private static final int HARMS = 0xFF3322;

	/** What a dispenser cart throws. */
	enum Brew {
		SLOWNESS(false, MobEffects.SLOWNESS, 120, 2),
		SPEED(true, MobEffects.SPEED, 160, 2),
		HARMING(false, MobEffects.INSTANT_DAMAGE, 1, 0),
		SUPER_JUMP(true, MobEffects.JUMP_BOOST, 160, 3);

		final boolean helps;
		final Holder<MobEffect> effect;
		final int ticks;
		final int strength;

		Brew(boolean helps, Holder<MobEffect> effect, int ticks, int strength) {
			this.helps = helps;
			this.effect = effect;
			this.ticks = ticks;
			this.strength = strength;
		}

		ItemStack bottle() {
			ItemStack stack = new ItemStack(Items.SPLASH_POTION);
			stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.empty(),
				List.of(new MobEffectInstance(effect, ticks, strength)), Optional.empty()));
			return stack;
		}

		static List<Brew> of(Preset.CrossingThrows wanted) {
			List<Brew> brews = new ArrayList<>();
			for (Brew brew : values()) {
				if (wanted == Preset.CrossingThrows.BOTH || brew.helps == (wanted == Preset.CrossingThrows.HELPFUL)) brews.add(brew);
			}
			return brews;
		}
	}

	private static final class Slot {
		final CrossingLanes.Lane lane;
		final int number;
		final Vec3 middle;
		final @Nullable Brew brew;
		@Nullable CrossingCart cart;

		Slot(CrossingLanes.Lane lane, int number, Vec3 middle, @Nullable Brew brew) {
			this.lane = lane;
			this.number = number;
			this.middle = middle;
			this.brew = brew;
		}
	}

	private static final class Course {
		/** The middle of the first row, at standing height. */
		final BlockPos start;
		final List<CrossingLanes.Lane> lanes;
		final List<Slot> slots = new ArrayList<>();
		final Map<UUID, Long> spared = new HashMap<>();

		Course(BlockPos start, List<CrossingLanes.Lane> lanes) {
			this.start = start;
			this.lanes = lanes;
		}
	}

	private static final Map<String, Course> courses = new HashMap<>();

	static boolean chosen(Preset preset) {
		return preset.activeGoal() == Preset.Goal.RACE && preset.finishStyle == Preset.FinishStyle.CROSSING;
	}

	/** Which way a player set down faces: down the course on one, as they were anywhere else. */
	static float facing(Arena arena, ServerPlayer player) {
		return on(arena) ? 0 : player.getYRot();
	}

	/** Whether this arena is being raced across rails: chosen, and there was room to lay them. */
	static boolean on(Arena arena) {
		return chosen(arena.preset) && arena.phase == Arena.Phase.LIVE && arena.marker != null && !arena.bases.isEmpty();
	}

	// --- Laying it ---

	/** The course laid, with as many of its lanes as the ground has room for; false where it has none. */
	static boolean build(ServerLevel level, Arena arena) {
		arena.bases.clear();
		int middleX = Spawns.middleX(arena);
		int middleZ = Spawns.middleZ(arena);
		for (int count = arena.preset.crossingLanes; count >= CrossingLanes.FEWEST; count--) {
			List<CrossingLanes.Lane> lanes = lanes(arena, count);
			int length = CrossingLanes.length(lanes);
			int reach = Math.max(WALL, length / 2 + 1);
			Layout.Site site = Layout.claim(level, arena, OWNER, middleX, middleZ, reach, HEADROOM, Layout.Levelling.ALL, true);
			if (site == null) continue;
			BlockPos start = new BlockPos(site.x(), site.y(), site.z() - length / 2);
			lay(level, start, lanes, length);
			for (CrossingLanes.Lane lane : lanes) arena.bases.add(start.offset(0, 0, lane.row()));
			arena.marker = start.offset(0, -1, CrossingLanes.finishRow(lanes) + 1);
			return true;
		}
		return false;
	}

	private static void lay(ServerLevel level, BlockPos start, List<CrossingLanes.Lane> lanes, int length) {
		int finish = CrossingLanes.finishRow(lanes);
		BlockState safe = Blocks.MOSS_BLOCK.defaultBlockState();
		BlockState ballast = Blocks.GRAVEL.defaultBlockState();
		BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
		BlockState emerald = Blocks.EMERALD_BLOCK.defaultBlockState();
		for (int row = -1; row <= length; row++) {
			boolean track = false;
			for (CrossingLanes.Lane lane : lanes) {
				track |= row == lane.row() || row == lane.row() + 1 && lanes.stream().anyMatch(next -> next.row() == lane.row() + 2);
			}
			BlockState floor = row >= finish ? emerald : track ? ballast : safe;
			for (int dx = -WALL; dx <= WALL; dx++) {
				boolean wall = Math.abs(dx) == WALL || row < 0 || row == length;
				put(level, start.offset(dx, -2, row), bricks);
				put(level, start.offset(dx, -1, row), wall ? bricks : floor);
				if (!wall) continue;
				for (int up = 0; up < HEADROOM; up++) {
					put(level, start.offset(dx, up, row), up < WALL_HEIGHT ? bricks : Blocks.BARRIER.defaultBlockState());
				}
			}
		}
		BlockState rail = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST);
		for (CrossingLanes.Lane lane : lanes) {
			for (int dx = -CrossingLanes.HALF_TRACK; dx <= CrossingLanes.HALF_TRACK; dx++) put(level, start.offset(dx, 0, lane.row()), rail);
		}
		// The beacon stands level with the finish, its base under it, as every finish's does.
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) put(level, start.offset(dx, -2, finish + 1 + dz), emerald);
		}
		put(level, start.offset(0, -1, finish + 1), Blocks.BEACON.defaultBlockState());
	}

	private static void put(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	private static List<CrossingLanes.Lane> lanes(Arena arena, int count) {
		return CrossingLanes.of(count, arena.preset.crossingPace, arena.id.hashCode() * 31L + arena.round);
	}

	/** The lanes as they were laid, start to finish. */
	public static List<CrossingLanes.Lane> lanes(Arena arena) {
		return lanes(arena, arena.bases.size());
	}

	/** On the start line, anywhere along it: every place on it is as far from the finish as the next. */
	static Vec3 start(ServerLevel level, Arena arena) {
		int along = level.getRandom().nextInt(CrossingLanes.HALF_TRACK * 2 - 1) - CrossingLanes.HALF_TRACK + 1;
		return Vec3.atBottomCenterOf(first(arena).offset(along, 0, 2));
	}

	private static BlockPos first(Arena arena) {
		return arena.bases.get(0).offset(0, 0, -CrossingLanes.START_DEEP);
	}

	// --- Every tick ---

	static void physics(MinecraftServer server) {
		for (Arena arena : Arenas.running(server)) {
			if (!on(arena)) continue;
			ServerLevel level = Arenas.level(server, arena);
			if (level == null) continue;
			Course course = courses.computeIfAbsent(arena.id, id -> course(arena));
			long now = level.getGameTime();
			if (now % 20 == 0 || course.slots.get(0).cart == null) putOut(level, course);
			if (arena.closesAt > 0) continue;
			List<ServerPlayer> racers = new ArrayList<>();
			for (Arena.Member member : arena.fighting()) {
				ServerPlayer player = server.getPlayerList().getPlayer(member.id);
				if (player == null || player.level() != level || !player.isAlive() || player.isSpectator()) continue;
				if (home(course, player)) {
					Race.won(server, arena, member);
					break;
				}
				racers.add(player);
				run(level, arena, course, player, now);
			}
			if (arena.closesAt == 0) throwing(level, course, racers, now);
		}
	}

	private static Course course(Arena arena) {
		List<CrossingLanes.Lane> lanes = lanes(arena);
		Course course = new Course(first(arena), lanes);
		int wanted = Math.min(arena.preset.crossingDispensers, lanes.size());
		List<Brew> brews = Brew.of(arena.preset.crossingThrows);
		for (int i = 0; i < lanes.size(); i++) {
			CrossingLanes.Lane lane = lanes.get(i);
			// Spread over the lanes, the last always one of them.
			int before = i * wanted / lanes.size();
			boolean dispenses = (i + 1) * wanted / lanes.size() > before;
			Vec3 middle = Vec3.atBottomCenterOf(course.start.offset(0, 0, lane.row())).add(0, 0.0625, 0);
			int carrier = Math.floorMod(lane.phase(), lane.carts());
			for (int n = 0; n < lane.carts(); n++) {
				course.slots.add(new Slot(lane, n, middle, dispenses && n == carrier ? brews.get(before % brews.size()) : null));
			}
		}
		return course;
	}

	/** Every cart the course is short of, where its chunk is running: at the start, or loaded again. */
	private static void putOut(ServerLevel level, Course course) {
		for (Slot slot : course.slots) {
			if (slot.cart != null && !slot.cart.isRemoved()) continue;
			CrossingCart cart = new CrossingCart(level, slot.lane, slot.number, slot.middle);
			if (!level.isPositionEntityTicking(cart.blockPosition())) continue;
			if (slot.brew != null) {
				cart.setCustomDisplayBlockState(Optional.of(Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP)));
			}
			if (!level.addFreshEntity(cart)) continue;
			slot.cart = cart;
			if (slot.brew != null) sign(level, cart, slot.brew);
		}
	}

	/** The bottle over a dispenser cart, big enough to know from the start line. */
	private static void sign(ServerLevel level, CrossingCart cart, Brew brew) {
		Display.ItemDisplay bottle = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
		bottle.setItemStack(brew.bottle());
		bottle.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		bottle.setTransformation(new com.mojang.math.Transformation(new org.joml.Vector3f(0, 1.3f, 0), null, new org.joml.Vector3f(1.3f), null));
		bottle.setGlowColorOverride(brew.helps ? HELPS : HARMS);
		bottle.setGlowingTag(true);
		bottle.setPos(cart.position());
		if (level.addFreshEntity(bottle)) bottle.startRiding(cart, true, false);
	}

	private static boolean home(Course course, ServerPlayer player) {
		return player.getZ() >= course.start.getZ() + CrossingLanes.finishRow(course.lanes) && inside(course, player);
	}

	private static boolean inside(Course course, ServerPlayer player) {
		return Math.abs(player.getX() - course.start.getX() - 0.5) < WALL
			&& player.getZ() < course.start.getZ() + CrossingLanes.length(course.lanes)
			&& player.getY() > course.start.getY() - 1 && player.getY() < course.start.getY() + HEADROOM;
	}

	/** Whether a cart has this player, judged by where they saw it: a dodge that looked good was one. */
	private static void run(ServerLevel level, Arena arena, Course course, ServerPlayer player, long now) {
		if (player.isCreative() || player.getY() > course.start.getY() + CART_TOP || !inside(course, player)) return;
		if (course.spared.getOrDefault(player.getUUID(), 0L) > now) return;
		long seen = now - DRAWN_BEHIND - Math.min(MOST_LAG, player.connection.latency() / 50);
		for (Slot slot : course.slots) {
			if (Math.abs(player.getZ() - slot.middle.z) > TOUCH) continue;
			if (Math.abs(player.getX() - slot.middle.x - slot.lane.at(slot.number, seen)) > TOUCH) continue;
			course.spared.put(player.getUUID(), now + GRACE);
			hit(level, arena, course, player, slot.lane, slot.lane.heading(seen));
			return;
		}
	}

	private static void hit(ServerLevel level, Arena arena, Course course, ServerPlayer player, CrossingLanes.Lane lane, int way) {
		level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5f, 1.4f);
		switch (arena.preset.crossingHit) {
			case BACK -> {
				double z = course.start.getZ() + lane.strip() + CrossingLanes.STRIP_DEEP / 2.0;
				player.teleportTo(level, player.getX(), course.start.getY(), z, java.util.Set.of(), player.getYRot(), player.getXRot(), true);
				player.setDeltaMovement(Vec3.ZERO);
				Say.bar(player, "Run over! Back to the last safe strip");
			}
			case KNOCKED -> fling(player, way);
			case HURT -> {
				player.hurtServer(level, level.damageSources().generic(), 6);
				fling(player, way);
			}
		}
	}

	private static void fling(ServerPlayer player, int way) {
		player.setDeltaMovement(way * 0.9, 0.45, -0.5);
		player.syncVelocity = true;
	}

	// --- Throwing ---

	private static void throwing(ServerLevel level, Course course, List<ServerPlayer> racers, long now) {
		for (Slot slot : course.slots) {
			if (slot.brew == null || slot.cart == null || slot.cart.isRemoved()) continue;
			int clock = (int) Math.floorMod(now + slot.lane.phase(), (long) THROW_EVERY);
			if (clock != 0 && clock != THROW_EVERY - THROW_WARNING) continue;
			ServerPlayer nearest = null;
			for (ServerPlayer racer : racers) {
				double away = racer.distanceToSqr(slot.cart);
				if (away <= THROW_REACH * THROW_REACH && (nearest == null || away < nearest.distanceToSqr(slot.cart))) nearest = racer;
			}
			if (nearest == null) continue;
			if (clock != 0) level.playSound(null, slot.cart.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 1, slot.brew.helps ? 1.6f : 0.6f);
			else lob(level, slot.cart, slot.brew, nearest.position());
		}
	}

	/** Thrown to land where they are standing now: walk off and it misses, stay and it doesn't. */
	private static void lob(ServerLevel level, CrossingCart cart, Brew brew, Vec3 at) {
		Vec3 from = cart.position().add(0, 1.3, 0);
		Vec3 way = at.subtract(from);
		ThrownSplashPotion potion = new ThrownSplashPotion(level, from.x, from.y, from.z, brew.bottle());
		potion.setDeltaMovement(way.x / THROW_FLIGHT, way.y / THROW_FLIGHT + THROW_GRAVITY * THROW_FLIGHT / 2, way.z / THROW_FLIGHT);
		level.addFreshEntity(potion);
		level.playSound(null, cart.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1, 1);
	}

	// --- Taking it up ---

	static void forget(Arena arena) {
		Course course = courses.remove(arena.id);
		if (course == null) return;
		for (Slot slot : course.slots) {
			if (slot.cart == null) continue;
			slot.cart.getPassengers().forEach(net.minecraft.world.entity.Entity::discard);
			slot.cart.discard();
		}
	}

	static void clear() {
		courses.clear();
	}
}
