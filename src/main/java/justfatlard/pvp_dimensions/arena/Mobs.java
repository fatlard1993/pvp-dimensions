package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import justfatlard.pvp_dimensions.preset.MobKinds;
import justfatlard.pvp_dimensions.mixin.MobAccessor;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.Footprint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * An arena's hostile mobs are its own. The game's spawning is shut out of arenas altogether, and
 * each arena spawns what its preset asks for instead: at night only, or day and night, as many as
 * its rarity allows for the players inside, of the kinds left switched on, somewhere near a
 * player but not in their face.
 *
 * <p>A preset can hand spawning back to the game instead, and then darkness spawns monsters in its
 * arena as anywhere else, each taken for one of the arena's own as it loads.
 *
 * <p>Day and night means undead that would burn in daylight are spawned in a leather cap, which
 * they do not drop. Anything hostile the arena did not spawn itself, by darkness or by egg, is
 * sent away as it loads.
 *
 * <p>Each mob comes as exactly the kind asked for: a zombie grown and on foot, a baby zombie a
 * baby, a jockey on its mount, none of the game's own chance of a baby or a rider on top. A mob
 * that only fights back comes in angry at a player, and is kept that way; a giant, which the game
 * gives no mind at all, is given one that walks and hits.
 */
public final class Mobs {
	private Mobs() {}

	/** The mark on a mob the arena spawned, which is what lets it stay. */
	public static final String OURS = "pvp-dimensions.mob";
	/** The mark on the mount under one of the arena's own: let stay, but not a foe to clear. */
	private static final String MOUNT = "pvp-dimensions.mount";
	/** The mark naming the kind a mob was spawned as, for a hunt after a baby or a rider. */
	public static final String KIND = "pvp-dimensions.kind=";

	private static final RandomSource RANDOM = RandomSource.create();
	private static final int NEAREST = 12;
	private static final int FARTHEST = 28;

	private record Pace(long everyMillis, int perPlayer) {}

	private static Pace pace(Preset.Rarity rarity) {
		return switch (rarity) {
			case RARE -> new Pace(20_000, 2);
			case NORMAL -> new Pace(10_000, 4);
			case COMMON -> new Pace(6_000, 7);
			case SWARM -> new Pace(3_000, 12);
		};
	}

	/**
	 * Whether a mob loading in an arena dimension may stay there. One of the arena's own may, and so
	 * may what one of them brings with it, a slime's halves, an evoker's vexes, a spider's rider,
	 * which arrives right beside it and is marked as the arena's too.
	 *
	 * <p>In a demo, any may: the darkness spawns nothing there either, so a monster in one came from
	 * the player or the mod being shown, a spawner, an egg, a potted creeper, which is the point. And
	 * while the arena is creative, any may: nobody there can be hurt, so a monster in one is
	 * something a builder hatched or set a spawner going for, not a fight let in sideways.
	 */
	public static boolean allowed(Entity entity, ServerLevel level) {
		if (entity.getType().getCategory() != MobCategory.MONSTER) return true;
		if (entity.entityTags().contains(Balls.TAG)) return Balls.keeps(entity, level);
		if (entity.entityTags().contains(OURS) || entity.entityTags().contains(MOUNT)) return true;
		Arena here = Arenas.at(level, entity.getX(), entity.getZ());
		// Spawned the game's own way, which the arena asked for: one of its mobs like any it sends.
		if (here != null && here.preset.mobStyle == Preset.MobStyle.VANILLA) {
			String kind = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
			if (here.phase == Arena.Phase.LIVE && Days.withheld(here, kind)) return false;
			if (entity instanceof Mob mob && !entity.entityTags().contains(OURS)) Days.toughen(mob, here);
			entity.addTag(OURS);
			return true;
		}
		if (here != null && (!here.solo.isEmpty() || ModeChanges.current(here) == Preset.GameRule.CREATIVE)) return true;
		AABB beside = entity.getBoundingBox().inflate(OFFSPRING_REACH);
		if (level.getEntitiesOfClass(Mob.class, beside, mob -> mob != entity && mob.entityTags().contains(OURS)).isEmpty()) return false;
		entity.addTag(OURS);
		return true;
	}

	/** How far from one of the arena's own mobs what it brings with it turns up. */
	private static final double OFFSPRING_REACH = 4;

	public static void tick(MinecraftServer server, ServerLevel level, Arena arena, long now, java.util.Map<String, Long> last) {
		Preset preset = arena.preset;
		Preset.MobTime when = preset.activeMobs();
		if (when == Preset.MobTime.OFF) return;
		if (when == Preset.MobTime.NIGHT && !level.isDarkOutside() && !Days.byDay(arena)) return;
		Pace pace = pace(Days.rarity(arena));
		long previous = last.getOrDefault(arena.id, 0L);
		if (now - previous < pace.everyMillis()) return;
		last.put(arena.id, now);

		List<ServerPlayer> players = new ArrayList<>();
		for (Arena.Member member : arena.fighting()) {
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player != null && player.level() == level && !player.isSpectator()) players.add(player);
		}
		if (players.isEmpty()) return;

		// Each kind as many times over as its level: a common kind turns up six times as often as a rare one.
		List<String> kinds = new ArrayList<>();
		List<String> candidates = new ArrayList<>(MobKinds.of(preset.world));
		candidates.addAll(MobKinds.extra(preset));
		for (String id : candidates) {
			int weight = switch (preset.mobLevel(id)) {
				case OFF -> 0;
				case RARE -> 1;
				case NORMAL -> 3;
				case COMMON -> 6;
			};
			if (Days.withheld(arena, id)) weight = 0;
			for (int i = 0; i < weight; i++) kinds.add(id);
		}
		// The kind a hunt is for spawns whatever its level says, and makes up half of what spawns.
		String hunted = preset.activeGoal() == Preset.Goal.MOBS && candidates.contains(preset.mobGoalKind) ? preset.mobGoalKind : null;
		// A hunt for any mob with every kind switched off hunts all of them rather than nothing.
		if (kinds.isEmpty() && hunted == null && preset.activeGoal() == Preset.Goal.MOBS) kinds.addAll(MobKinds.of(preset.world));
		if (kinds.isEmpty() && hunted == null) return;

		Footprint footprint = arena.footprint();
		AABB area = new AABB(footprint.minX(), level.getMinY(), footprint.minZ(), footprint.maxX(), level.getMaxY(), footprint.maxZ());
		int ours = level.getEntitiesOfClass(Mob.class, area, mob -> mob.entityTags().contains(OURS)).size();
		int room = Math.min(60, (pace.perPlayer() + Days.extraPerPlayer(arena)) * players.size()) - ours;
		for (int spawned = 0; spawned < Math.min(room, 1 + players.size() / 2); spawned++) {
			ServerPlayer near = players.get(RANDOM.nextInt(players.size()));
			String kind = hunted != null && (kinds.isEmpty() || RANDOM.nextBoolean()) ? hunted : kinds.get(RANDOM.nextInt(kinds.size()));
			spawnNear(level, arena, near, kind, players, false);
		}
	}

	/** One of the kind somewhere near a player but not on top of anyone; false where no spot was found. */
	static boolean spawnNear(ServerLevel level, Arena arena, ServerPlayer near, String kind, List<ServerPlayer> players, boolean stays) {
		for (int attempt = 0; attempt < 8; attempt++) {
			double angle = RANDOM.nextDouble() * Math.PI * 2;
			double distance = NEAREST + RANDOM.nextDouble() * (FARTHEST - NEAREST);
			int x = (int) Math.floor(near.getX() + Math.cos(angle) * distance);
			int z = (int) Math.floor(near.getZ() + Math.sin(angle) * distance);
			Vec3 spot = swims(kind) ? Spawns.swimAt(level, arena, x, z) : Spawns.standAt(level, arena, x, z);
			if (spot == null) continue;
			boolean crowded = false;
			for (ServerPlayer player : players) {
				if (player.position().distanceToSqr(spot) < NEAREST * NEAREST) crowded = true;
			}
			if (crowded) continue;
			Entity spawned = spawnAt(level, kind, spot, stays, near);
			// A fresh mob is toughened as the days have made it; tied to the dawns, so a fight that does not grow is untouched.
			if (spawned instanceof Mob mob) Days.toughen(mob, arena);
			return true;
		}
		return false;
	}

	/**
	 * One of the arena's own, of this kind, here, on its mount if it has one, and angry at
	 * {@code foe} if it only fights back. One that {@code stays} never wanders off and despawns,
	 * which a wave's must not, or the wave could never be cleared.
	 */
	static @Nullable Entity spawnAt(ServerLevel level, String kind, Vec3 spot, boolean stays, @Nullable ServerPlayer foe) {
		MobKinds.Variant variant = MobKinds.variant(kind);
		Entity rider = create(level, variant != null ? variant.rider() : kind, spot);
		if (rider == null) return null;
		rider.addTag(OURS);
		rider.addTag(KIND + kind);
		if (rider instanceof Mob mob) {
			prepare(level, mob, spot, variant != null && variant.baby(), stays);
			// A cap against the sun is for the arena's undead; a mod's own creature or an animal goes bare.
			if (MobKinds.listed(kind) && level.isBrightOutside() && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				mob.setDropChance(EquipmentSlot.HEAD, 0);
			}
		}
		Entity root = rider;
		if (variant != null && variant.mount() != null) {
			Entity mount = create(level, variant.mount(), spot);
			if (mount != null) {
				if (mount instanceof Mob mob) prepare(level, mob, spot, false, stays);
				if (mount instanceof AbstractHorse horse) horse.setTamed(true);
				// A hostile mount, a spider, is a foe in its own right; a chicken or a horse isn't.
				mount.addTag(mount.getType().getCategory() == MobCategory.MONSTER ? OURS : MOUNT);
				rider.startRiding(mount, true, false);
				root = mount;
			}
		}
		level.addFreshEntityWithPassengers(root);
		// Only the arena kinds come angry; a creature a demo brings along behaves as itself.
		if (foe != null && MobKinds.listed(kind)) anger(rider, foe);
		return rider;
	}

	private static @Nullable Entity create(ServerLevel level, String id, Vec3 spot) {
		Identifier parsed = Identifier.tryParse(id);
		EntityType<?> type = parsed == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).orElse(null);
		Entity entity = type == null ? null : type.create(level, EntitySpawnReason.NATURAL);
		if (entity != null) entity.snapTo(spot.x, spot.y, spot.z, RANDOM.nextFloat() * 360, 0);
		return entity;
	}

	/**
	 * Readied as the game readies a natural spawn, then made exactly the kind asked for: grown or a
	 * baby, and alone, with none of the game's chance of a chicken under it or a skeleton on top.
	 */
	private static void prepare(ServerLevel level, Mob mob, Vec3 spot, boolean baby, boolean stays) {
		SpawnGroupData data = mob instanceof Zombie ? new Zombie.ZombieGroupData(baby, false) : null;
		mob.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(spot)), EntitySpawnReason.NATURAL, data);
		mob.setBaby(baby);
		Entity vehicle = mob.getVehicle();
		if (vehicle != null) {
			mob.stopRiding();
			vehicle.discard();
		}
		for (Entity passenger : List.copyOf(mob.getPassengers())) {
			passenger.stopRiding();
			passenger.discard();
		}
		if (stays) mob.setPersistenceRequired();
	}

	/** A creature that lives in water, a demo's shark or fish, put in water rather than on the ground. */
	private static boolean swims(String kind) {
		Identifier parsed = Identifier.tryParse(kind);
		EntityType<?> type = parsed == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).orElse(null);
		if (type == null) return false;
		MobCategory category = type.getCategory();
		return category == MobCategory.WATER_CREATURE || category == MobCategory.WATER_AMBIENT || category == MobCategory.UNDERGROUND_WATER_CREATURE;
	}

	/** Whether this is one of the arena kinds, rather than a creature a demo brought along that is left to behave as itself. */
	private static boolean arenaKind(Mob mob) {
		for (String tag : mob.entityTags()) {
			if (tag.startsWith(KIND)) return MobKinds.listed(tag.substring(KIND.length()));
		}
		return true;
	}

	/** Angry at a player, for a mob that would otherwise only fight back. Endermen keep their own rules. */
	static void anger(Entity entity, ServerPlayer foe) {
		if (!(entity instanceof NeutralMob neutral) || entity instanceof Enderman || !(entity instanceof Mob mob)) return;
		neutral.setPersistentAngerTarget(EntityReference.of(foe));
		neutral.startPersistentAngerTimer();
		mob.setTarget(foe);
	}

	/** Whether both are on the arena's side, mobs, mounts or the horde: the same side, which never fights itself. */
	public static boolean sameSide(Entity one, Entity other) {
		return arenaSide(one) && arenaSide(other);
	}

	private static boolean arenaSide(Entity entity) {
		var tags = entity.entityTags();
		return tags.contains(OURS) || tags.contains(MOUNT) || tags.contains(Horde.TAG);
	}

	/**
	 * Every so often, the arena's mobs are set on the players again: one that has picked another
	 * of the arena's own to fight by a way round {@link Mob#setTarget}, as piglins and hoglins do,
	 * lets it be; and one that only fights back is made angry again at the nearest player fighting,
	 * since anger in the game runs out after half a minute.
	 */
	public static void turnOnPlayers(MinecraftServer server, ServerLevel level, Arena arena) {
		List<ServerPlayer> players = new ArrayList<>();
		for (Arena.Member member : arena.fighting()) {
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player != null && player.level() == level && !player.isSpectator() && player.isAlive()) players.add(player);
		}
		if (players.isEmpty()) return;
		Footprint footprint = arena.footprint();
		AABB area = new AABB(footprint.minX(), level.getMinY(), footprint.minZ(), footprint.maxX(), level.getMaxY(), footprint.maxZ());
		for (Mob mob : level.getEntitiesOfClass(Mob.class, area, mob -> mob.entityTags().contains(OURS))) {
			if (mob.getTarget() != null && sameSide(mob, mob.getTarget())) {
				mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
				mob.setTarget(null);
			}
			if (!(mob instanceof NeutralMob neutral) || mob instanceof Enderman || !arenaKind(mob)) continue;
			if (neutral.isAngry() && mob.getTarget() != null && mob.getTarget().isAlive()) continue;
			ServerPlayer nearest = players.get(0);
			for (ServerPlayer player : players) {
				if (player.distanceToSqr(mob) < nearest.distanceToSqr(mob)) nearest = player;
			}
			anger(mob, nearest);
		}
	}

	private static final float HARDEST = 20;

	/**
	 * Whether one of the arena's mobs may break this block, a giant's smash or a zombie's fists:
	 * not anything holding something (chests, pinatas, a Dead Heads head, beds), anything a creeper
	 * couldn't break either, a wall still standing, a flag chest or a base cube, or anything outside
	 * its own arena.
	 */
	public static boolean mayBreak(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
		if (state.getDestroySpeed(level, pos) < 0 || state.getBlock().getExplosionResistance() > HARDEST) return false;
		Arena arena = Arenas.at(level, pos.getX(), pos.getZ());
		if (arena == null || Goals.protectedBlock(arena, pos, null)) return false;
		Footprint footprint = arena.footprint();
		BlockState wall = arena.wallsDown ? null : footprint.terrain().wallAt(footprint, pos.getX(), pos.getZ());
		return wall == null || state != wall;
	}

	/** Those given their goals already: the same mob is loaded again each time its chunk comes back into view. */
	private static final Set<Entity> minded = Collections.newSetFromMap(new WeakHashMap<>());

	/**
	 * One of the arena's own loaded, freshly spawned or back from disk: a giant is given a mind,
	 * which the game leaves it without and which doesn't keep across a save, and a zombie fists
	 * for where its arena lets it break through.
	 */
	public static void loaded(Entity entity) {
		if (!entity.entityTags().contains(OURS) || !minded.add(entity)) return;
		if (entity instanceof Zombie zombie) ((MobAccessor) zombie).pvpDimensions$goals().addGoal(1, new ZombieBreaks(zombie));
		if (!(entity instanceof Giant giant)) return;
		MobAccessor mind = (MobAccessor) giant;
		mind.pvpDimensions$goals().addGoal(1, new GiantSmash(giant));
		mind.pvpDimensions$goals().addGoal(2, new WaterAvoidingRandomStrollGoal(giant, 0.5));
		mind.pvpDimensions$goals().addGoal(3, new LookAtPlayerGoal(giant, Player.class, 16));
		mind.pvpDimensions$targets().addGoal(1, new NearestAttackableTargetGoal<>(giant, Player.class, true));
	}
}
