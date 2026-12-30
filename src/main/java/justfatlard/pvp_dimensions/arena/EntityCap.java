package justfatlard.pvp_dimensions.arena;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import justfatlard.pvp_dimensions.Access;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.integration.BetterCompanions;
import justfatlard.pvp_dimensions.mixin.FoxAccessor;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import org.jspecify.annotations.Nullable;

/**
 * How many creatures, boats and minecarts one arena holds. Full, it turns new ones away as they are
 * added to the world, whichever way they come; nothing already there is ever sent off for it.
 *
 * <p>Only what is newly made passes this way. A pet following its owner in, or anything loading
 * back with its chunk, is added by another road, and is counted but never refused.
 *
 * <p>Each arena's are counted as they load and unload, so asking whether one is full looks at no world.
 *
 * <p>While an arena is creative its loose things, items, orbs and whatever was thrown or shot, are held
 * to as many again, the oldest going first. In any other mode what lies about is somebody's, and is left.
 */
public final class EntityCap {
	private EntityCap() {}

	/** How long a player told an arena is full goes without hearing it again. */
	private static final long QUIET_MILLIS = 30_000;

	private static final class Held {
		final Set<Entity> creatures = new LinkedHashSet<>();
		/** Oldest first. */
		final Set<Entity> loose = new LinkedHashSet<>();
	}

	private static final Map<String, Held> held = new HashMap<>();
	private static final Map<UUID, Long> told = new HashMap<>();
	/** Above zero while a command or a creature turning into another adds what it likes. */
	private static int exempt;
	/** The mount last turned away, so its rider is turned away with it. */
	private static @Nullable Entity turnedAway;

	// --- Counting ---

	public static void loaded(Entity entity, ServerLevel level) {
		if (entity.isRemoved()) return;
		boolean creature = creature(entity);
		if (!creature && !loose(entity)) return;
		Arena arena = Arenas.at(level, entity.getX(), entity.getZ());
		if (arena == null || creature && arenasOwn(entity, arena)) return;
		Held here = held.computeIfAbsent(arena.id, id -> new Held());
		(creature ? here.creatures : here.loose).add(entity);
	}

	public static void unloaded(Entity entity) {
		for (Held here : held.values()) {
			if (here.creatures.remove(entity) || here.loose.remove(entity)) return;
		}
	}

	/** How many creatures, boats and minecarts are loaded in this arena, as its limit counts them. */
	public static int count(Arena arena) {
		Held here = held.get(arena.id);
		return here == null ? 0 : here.creatures.size();
	}

	/** Its limit just now, or 0 for none. */
	public static int limit(Arena arena) {
		if (!arena.solo.isEmpty() && arena.preset.entityCap < 0) return 0;
		return arena.preset.entityLimit(ModeChanges.current(arena));
	}

	/** What the limit is for: any mob, and the game's own boats and minecarts. Never a stand-in another mod holds still. */
	private static boolean creature(Entity entity) {
		if (entity instanceof Mob mob) return !mob.isNoAi();
		return entity instanceof VehicleEntity && vanilla(entity);
	}

	private static boolean loose(Entity entity) {
		if (!vanilla(entity) || entity.isNoGravity() || entity.hasCustomName() || !entity.entityTags().isEmpty()) return false;
		return entity instanceof ItemEntity || entity instanceof ExperienceOrb
			|| entity instanceof Projectile && !(entity instanceof FishingHook) && !(entity instanceof ThrownEnderpearl);
	}

	private static boolean vanilla(Entity entity) {
		return entity.getClass().getName().startsWith("net.minecraft.");
	}

	/** A game's piece, or one of the mobs the arena sends, which keep to numbers of their own. */
	private static boolean arenasOwn(Entity entity, Arena arena) {
		for (String tag : entity.entityTags()) {
			if (!tag.startsWith("pvp-dimensions.")) continue;
			// Where the world sends the mobs, each is marked as the arena's as it loads, and is what the limit is for.
			if (!tag.equals(Mobs.OURS) || arena.preset.mobStyle != Preset.MobStyle.VANILLA) return true;
		}
		return false;
	}

	// --- Turning away ---

	/** The arena standing here if it is being played and can hold no more; null where there is room. */
	public static @Nullable Arena full(ServerLevel level, double x, double z) {
		if (!Places.isArena(level.dimension())) return null;
		Arena arena = Arenas.at(level, x, z);
		if (arena == null || arena.phase != Arena.Phase.LIVE) return null;
		int limit = limit(arena);
		return limit > 0 && count(arena) >= limit ? arena : null;
	}

	/** Whether something newly made is to be turned away. */
	public static boolean refuses(ServerLevel level, Entity entity) {
		if (exempt > 0 || !creature(entity)) return false;
		if (entity.isPassenger()) return entity.getRootVehicle() == turnedAway;
		Arena arena = full(level, entity.getX(), entity.getZ());
		if (arena == null || arenasOwn(entity, arena) || owned(entity) || entity.hasPassenger(Player.class::isInstance)) return false;
		// A monster in an arena that sends its own is that arena's or is sent away as it loads: see Mobs.allowed.
		if (entity.getType().getCategory() == MobCategory.MONSTER && arena.preset.mobStyle != Preset.MobStyle.VANILLA
			&& ModeChanges.current(arena) != Preset.GameRule.CREATIVE) return false;
		turnedAway = entity;
		return true;
	}

	/** Whether a player's own egg, bucket, boat or cart is to be turned away here; they are told, and keep it. */
	public static boolean refuses(ServerLevel level, BlockPos pos, @Nullable Entity by) {
		Arena arena = full(level, pos.getX(), pos.getZ());
		if (arena == null) return false;
		if (by instanceof ServerPlayer player) {
			tell(player, arena);
			// The player's own game has already taken one off the stack.
			player.containerMenu.sendAllDataToRemote();
		}
		return true;
	}

	/** Whether a golem or a wither about to rise from its blocks is to be left as blocks; whoever is beside it is told. */
	public static boolean refusesBuilt(ServerLevel level, BlockPos pos) {
		return refuses(level, pos, level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, false));
	}

	private static void tell(ServerPlayer player, Arena arena) {
		long now = System.currentTimeMillis();
		Long last = told.get(player.getUUID());
		if (last != null && now - last < QUIET_MILLIS) return;
		told.put(player.getUUID(), now);
		Say.to(player, "No room for more: " + arena.title() + " holds " + limit(arena) + " animals, boats and carts"
			+ (mayClear(player, arena) ? ". /pvp clear sends off the animals nobody owns" : ""));
	}

	/** What a command summons, and what one creature turns into, comes in however full it is. */
	public static void exempt(boolean on) {
		exempt += on ? 1 : -1;
	}

	// --- Clearing ---

	public static boolean mayClear(ServerPlayer player, Arena arena) {
		return arena.host.equals(player.getUUID()) || Access.admin(player);
	}

	/** Whether this animal is somebody's own: tamed by the game's way or Better Companions', or won over. */
	private static boolean owned(Entity entity) {
		if (entity instanceof OwnableEntity ownable && ownable.getOwnerReference() != null) return true;
		if (entity instanceof Fox fox && ((FoxAccessor) fox).pvpDimensions$trusted().findAny().isPresent()) return true;
		if (entity instanceof Allay allay && allay.getBrain().hasMemoryValue(MemoryModuleType.LIKED_PLAYER)) return true;
		return entity instanceof Mob && BetterCompanions.owned(entity);
	}

	private static boolean clears(Entity entity) {
		return entity instanceof Mob mob && !mob.isNoAi() && !owned(mob) && !mob.hasCustomName() && !mob.isLeashed() && !mob.isSaddled()
			&& !mob.hasPassenger(Player.class::isInstance);
	}

	/** How many animals {@link #clear} would send off. */
	public static int clearable(Arena arena) {
		Held here = held.get(arena.id);
		return here == null ? 0 : (int) here.creatures.stream().filter(EntityCap::clears).count();
	}

	/** Every animal nobody owns, has named, leashed or saddled sent off, and everyone inside told; how many went. */
	public static int clear(MinecraftServer server, Arena arena, String by) {
		Held here = held.get(arena.id);
		if (here == null) return 0;
		List<Entity> going = here.creatures.stream().filter(EntityCap::clears).toList();
		going.forEach(Entity::discard);
		if (!going.isEmpty()) {
			Arenas.tellInside(server, arena, by + " cleared " + going.size() + (going.size() == 1 ? " animal" : " animals")
				+ " nobody owned. Pets, and any with a name, lead or saddle, stay");
		}
		return going.size();
	}

	// --- Every tick ---

	/** From the end of the server's tick, never as something loads: the oldest loose things over the limit go. */
	static void tick(MinecraftServer server) {
		turnedAway = null;
		for (Map.Entry<String, Held> entry : List.copyOf(held.entrySet())) {
			Set<Entity> loose = entry.getValue().loose;
			if (loose.isEmpty()) continue;
			Arena arena = Arenas.get(server, entry.getKey());
			if (arena == null || arena.phase != Arena.Phase.LIVE || ModeChanges.current(arena) != Preset.GameRule.CREATIVE) continue;
			int limit = limit(arena);
			if (limit > 0 && loose.size() > limit) loose.stream().limit(loose.size() - limit).toList().forEach(Entity::discard);
		}
	}

	static void forget(Arena arena) {
		held.remove(arena.id);
	}

	public static void forget(UUID player) {
		told.remove(player);
	}

	public static void clearAll() {
		held.clear();
		told.clear();
		turnedAway = null;
		exempt = 0;
	}
}
