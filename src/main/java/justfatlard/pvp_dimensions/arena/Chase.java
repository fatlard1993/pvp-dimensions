package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Tag, and hide and seek: somebody is it, everybody else is not, and being hit changes that.
 *
 * <p>Both are played in turns, everyone starting one as it, and both are scored the same way: every
 * tick somebody is free is a point, and the most points when everyone has had their turn wins. Tag is
 * played one of three ways: the tagged join in, stand frozen until a friend hits them, or are it
 * alone until they pass it on. Hide and seek is the first of those with a start of its own, the
 * seekers shut in a box while everyone hides, and a chime from every hider near the end.
 *
 * <p>Time is counted in ticks of the game's own clock, never the wall's, so somebody free for a whole
 * turn has exactly as many points as the turn has ticks, and two who were are level.
 *
 * <p>Whose turn it is and who has had one is kept on the arena. The turn itself is not: a game carried
 * over a restart starts a new one.
 */
public final class Chase {
	private Chase() {}

	/** Who somebody is in the turn being played. */
	public enum Role { FREE, IT, FROZEN }

	/** What stage a turn is at: nobody to play with, the head start, the chase, the look back at it. */
	public enum Step { WAITING, READY, CHASE, BREAK }

	private enum Way { JOIN, FREEZE, PASS }

	/** The head start in tag, and the look back after every turn, in seconds. */
	private static final int HEAD_START = 5;
	private static final int LOOK_BACK = 6;
	/** How long somebody just thawed, or who just passed it on, can't be caught, in ticks. */
	private static final int SAFE = 60;
	/** The end of a turn hiders give themselves away in, and how often, in ticks. */
	private static final int HINTS = 600;
	private static final int HINT_EVERY = 200;
	/** How long a game of one waits for somebody else, in ticks: anybody at all, or whoever just dropped out. */
	private static final int WAIT_FIRST = 2400;
	private static final int WAIT_BACK = 600;
	private static final double IT_SPEED = 0.1;

	private static final String BEEN = "been_it";
	private static final String GEAR = "pvp_dimensions_chase";
	private static final Identifier PACE = Identifier.fromNamespaceAndPath("pvp-dimensions", "chase_pace");
	private static final Identifier JUMP = Identifier.fromNamespaceAndPath("pvp-dimensions", "chase_jump");
	private static final Identifier UNSEEN = Identifier.fromNamespaceAndPath("pvp-dimensions", "chase_unseen");
	private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final Item[] LEATHER = {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
	private static final int RED = 0xB02E26;
	private static final RandomSource RANDOM = RandomSource.create();

	private static final class Game {
		Step step = Step.WAITING;
		/** This game's own clock, in ticks, and when on it the step ends; how long the step is. */
		long clock;
		long ends = WAIT_FIRST;
		long length = WAIT_FIRST;
		final Map<UUID, Role> roles = new LinkedHashMap<>();
		/** Who left in the middle of this turn, and as what: they come back to it. */
		final Map<UUID, Role> away = new HashMap<>();
		/** Who can't be caught yet, and until when. */
		final Map<UUID, Long> safe = new HashMap<>();
		/** Who is dressed or slowed by this game, so it is undone once. */
		final Set<UUID> marked = new HashSet<>();

		void step(Step next, int ticks) {
			step = next;
			ends = clock + ticks;
			length = ticks;
		}
	}

	private static final Map<String, Game> games = new HashMap<>();

	private static Game game(Arena arena) {
		return games.computeIfAbsent(arena.id, id -> new Game());
	}

	// --- What is being played ---

	/** Whether this arena is played this way at all. */
	public static boolean on(Arena arena) {
		return arena.preset.chases();
	}

	private static boolean hiding(Arena arena) {
		return arena.preset.activeGoal() == Preset.Goal.HIDE_AND_SEEK;
	}

	private static Way way(Arena arena) {
		if (hiding(arena)) return Way.JOIN;
		return switch (arena.preset.tagStyle) {
			case SPREADING -> Way.JOIN;
			case FREEZE -> Way.FREEZE;
			case PLAIN -> Way.PASS;
		};
	}

	/** Everyone here to play: online, on this ground, not watching. */
	private static List<ServerPlayer> playing(MinecraftServer server, ServerLevel level, Arena arena) {
		List<ServerPlayer> here = new ArrayList<>();
		for (Arena.Member member : arena.inside()) {
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player != null && player.level() == level && !member.watching && !member.out && !player.isSpectator()) here.add(player);
		}
		return here;
	}

	private static Set<UUID> been(Arena arena) {
		return arena.gameData.read(BEEN, UUIDUtil.CODEC_SET).orElse(Set.of());
	}

	private static List<String> names(Arena arena, Game game, Role role) {
		List<String> names = new ArrayList<>();
		game.roles.forEach((id, as) -> {
			Arena.Member member = arena.member(id);
			if (as == role && member != null) names.add(member.name);
		});
		return names;
	}

	private static List<UUID> are(Game game, Role role) {
		return game.roles.entrySet().stream().filter(entry -> entry.getValue() == role).map(Map.Entry::getKey).toList();
	}

	/** "Alex", "Alex and Sam", "Alex, Sam and Kit". */
	private static String list(List<String> names) {
		if (names.size() < 2) return names.isEmpty() ? "Nobody" : names.getFirst();
		return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
	}

	// --- Every tick ---

	static void begin(ServerLevel level, Arena arena) {
		Blackout.remove(level, arena);
		games.put(arena.id, new Game());
	}

	public static void physics(MinecraftServer server) {
		for (Arena arena : List.copyOf(Arenas.vault(server).arenas().values())) {
			if (arena.phase != Arena.Phase.LIVE || !on(arena)) continue;
			ServerLevel level = Arenas.level(server, arena);
			if (level != null) tick(server, level, arena, game(arena));
		}
	}

	private static void tick(MinecraftServer server, ServerLevel level, Arena arena, Game game) {
		List<ServerPlayer> here = playing(server, level, arena);
		if (arena.closesAt > 0) {
			Blackout.remove(level, arena);
			for (ServerPlayer player : here) unmark(game, player);
			return;
		}
		game.clock++;
		boolean turn = game.step == Step.READY || game.step == Step.CHASE;
		if (turn) {
			comings(server, level, arena, game, here);
			// Down to one player there is nobody to chase, whatever they were.
			if (here.size() < 2) alone(server, level, arena, game);
		}
		for (ServerPlayer player : here) keep(arena, game, player);
		switch (game.step) {
			case WAITING -> {
				if (here.size() >= 2) nextTurn(server, level, arena, game, here);
				else if (game.clock >= game.ends) close(server, arena);
			}
			case READY -> {
				if (hiding(arena)) for (ServerPlayer player : here) {
					if (game.roles.get(player.getUUID()) == Role.IT && !Blackout.holds(arena, player.position())) Blackout.putIn(level, arena, player);
				}
				long left = game.ends - game.clock;
				if (left > 0 && left <= 60 && left % 20 == 0) {
					title(here, String.valueOf(left / 20), "", ChatFormatting.YELLOW, 0, 20, 5);
					sound(here, SoundEvents.NOTE_BLOCK_PLING.value(), 1F);
				}
				if (left <= 0) go(level, arena, game, here);
			}
			case CHASE -> {
				for (ServerPlayer player : here) {
					Arena.Member member = arena.member(player.getUUID());
					if (member != null && game.roles.get(member.id) == Role.FREE && player.isAlive()) member.points++;
				}
				long left = game.ends - game.clock;
				if (hiding(arena) && left <= HINTS && left > 0 && left % HINT_EVERY == 0) chime(level, arena, game, here, left == HINTS);
				if (are(game, Role.FREE).isEmpty() || left <= 0) over(server, level, arena, game, here);
			}
			case BREAK -> {
				if (game.clock < game.ends) return;
				if (here.size() < 2) alone(server, level, arena, game);
				else if (upNext(arena, here).isEmpty()) close(server, arena);
				else nextTurn(server, level, arena, game, here);
			}
		}
	}

	private static void alone(MinecraftServer server, ServerLevel level, Arena arena, Game game) {
		Blackout.remove(level, arena);
		game.roles.clear();
		game.step(Step.WAITING, WAIT_BACK);
		Arenas.tellInside(server, arena, "Nobody left to play with. Waiting half a minute for somebody");
	}

	// --- A turn ---

	/** Whoever is here and has not started a turn as it. */
	private static List<ServerPlayer> upNext(Arena arena, List<ServerPlayer> here) {
		Set<UUID> been = been(arena);
		return here.stream().filter(player -> !been.contains(player.getUUID())).toList();
	}

	private static void nextTurn(MinecraftServer server, ServerLevel level, Arena arena, Game game, List<ServerPlayer> here) {
		List<ServerPlayer> waiting = upNext(arena, here);
		if (waiting.isEmpty()) {
			close(server, arena);
			return;
		}
		ServerPlayer first = waiting.get(RANDOM.nextInt(waiting.size()));
		Set<UUID> been = new HashSet<>(been(arena));
		been.add(first.getUUID());
		arena.gameData.store(BEEN, UUIDUtil.CODEC_SET, been);
		Arenas.vault(server).touch();

		game.roles.clear();
		game.away.clear();
		game.safe.clear();
		boolean hiding = hiding(arena);
		game.step(Step.READY, (hiding ? arena.preset.hideSeconds : HEAD_START) * 20);
		for (ServerPlayer player : here) {
			game.roles.put(player.getUUID(), player == first ? Role.IT : Role.FREE);
			if (player != first || !hiding) setDown(level, arena, player);
		}
		// The ground is looked for from the sky down, so the box goes up once everybody is on it.
		if (hiding) {
			Blackout.build(level, arena);
			Blackout.putIn(level, arena, first);
		}
		for (ServerPlayer player : here) {
			player.setHealth(player.getMaxHealth());
			keep(arena, game, player);
		}
		String who = first.getGameProfile().name();
		List<ServerPlayer> others = here.stream().filter(player -> player != first).toList();
		if (hiding) {
			title(List.of(first), "You're seeking", "They have " + arena.preset.hideSeconds + " seconds to hide", ChatFormatting.RED, 5, 50, 15);
			title(others, "Hide!", who + " comes looking in " + arena.preset.hideSeconds + " seconds", ChatFormatting.GREEN, 5, 50, 15);
		} else {
			title(List.of(first), "You're it!", "Hit somebody to tag them", ChatFormatting.RED, 5, 30, 10);
			title(others, "Run!", who + " is it", ChatFormatting.GREEN, 5, 30, 10);
		}
	}

	private static void setDown(ServerLevel level, Arena arena, ServerPlayer player) {
		Vec3 spot = Travel.spread(player, level, Spawns.forPlayer(level, arena, arena.member(player.getUUID())));
		player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), 0, true);
		player.fallDistance = 0;
	}

	/** The head start is over: the chase is on, the seekers let out. */
	private static void go(ServerLevel level, Arena arena, Game game, List<ServerPlayer> here) {
		boolean hiding = hiding(arena);
		game.step(Step.CHASE, (hiding ? arena.preset.seekSeconds : arena.preset.tagSeconds) * 20);
		if (hiding) {
			Blackout.remove(level, arena);
			for (ServerPlayer player : here) if (game.roles.get(player.getUUID()) == Role.IT) setDown(level, arena, player);
		}
		List<ServerPlayer> it = here.stream().filter(player -> game.roles.get(player.getUUID()) == Role.IT).toList();
		List<ServerPlayer> free = here.stream().filter(player -> game.roles.get(player.getUUID()) == Role.FREE).toList();
		title(it, "Go!", hiding ? free.size() + " to find: hit them" : "", ChatFormatting.RED, 0, 30, 10);
		title(free, hiding ? "Stay hidden!" : "Go!", hiding ? list(names(arena, game, Role.IT)) + " is looking" : "", ChatFormatting.GREEN, 0, 30, 10);
		sound(here, SoundEvents.NOTE_BLOCK_PLING.value(), 2F);
	}

	/** Near the end every hider gives themselves away a little: a chime from where they are, heard right across. */
	private static void chime(ServerLevel level, Arena arena, Game game, List<ServerPlayer> here, boolean first) {
		if (first) Arenas.tellInside(level.getServer(), arena, "Half a minute left: every hider chimes, so listen");
		float reach = Math.max(1F, arena.footprint().width() / 16F);
		for (ServerPlayer player : here) {
			if (game.roles.get(player.getUUID()) != Role.FREE) continue;
			level.playSound(null, player.getX(), player.getY() + 1, player.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, reach, 1.4F);
		}
	}

	/** The turn is done: who it never got, and where they were. */
	private static void over(MinecraftServer server, ServerLevel level, Arena arena, Game game, List<ServerPlayer> here) {
		List<String> free = names(arena, game, Role.FREE);
		Way way = way(arena);
		String words = free.isEmpty() ? hiding(arena) ? "Everybody's found" : way == Way.FREEZE ? "Everybody's frozen" : "Everybody's caught" : "Time's up!";
		String beneath = free.isEmpty() || way == Way.PASS ? "" : list(free) + (hiding(arena) ? " never found" : " still free");
		if (hiding(arena)) {
			for (ServerPlayer player : here) {
				if (game.roles.get(player.getUUID()) == Role.FREE) player.addEffect(new MobEffectInstance(MobEffects.GLOWING, LOOK_BACK * 20, 0, false, false));
			}
		}
		Arenas.vault(server).touch();
		if (upNext(arena, here).isEmpty() && finish(server, arena)) return;
		title(here, words, beneath, ChatFormatting.GOLD, 5, 70, 15);
		sound(here, SoundEvents.NOTE_BLOCK_BELL.value(), 1F);
		Arenas.tellInside(server, arena, words + (beneath.isEmpty() ? "" : " " + beneath + ".") + " " + tally(arena));
		game.roles.replaceAll((id, role) -> Role.FREE);
		game.step(Step.BREAK, LOOK_BACK * 20);
	}

	// --- Coming and going ---

	/**
	 * Whoever has turned up, and whoever has gone, since the last tick. Arriving in the middle of a
	 * turn is arriving caught where the caught join in, so nobody logs out of a tight corner; where
	 * they don't, whoever left comes back as what they were.
	 */
	private static void comings(MinecraftServer server, ServerLevel level, Arena arena, Game game, List<ServerPlayer> here) {
		Way way = way(arena);
		Set<UUID> present = here.stream().map(Entity::getUUID).collect(Collectors.toSet());
		for (UUID id : List.copyOf(game.roles.keySet())) {
			if (present.contains(id)) continue;
			game.away.put(id, game.roles.remove(id));
			game.marked.remove(id);
		}
		for (ServerPlayer player : here) {
			UUID id = player.getUUID();
			if (game.roles.containsKey(id)) continue;
			Role was = game.away.remove(id);
			Role now = way == Way.JOIN ? Role.IT : was != null ? was : Role.FREE;
			if (now == Role.IT && way != Way.JOIN) {
				// Somebody has been it in their place; it is theirs again.
				for (UUID stand : are(game, Role.IT)) game.roles.put(stand, Role.FREE);
				Arenas.tellInside(server, arena, player.getGameProfile().name() + " is back, and still it");
			}
			game.roles.put(id, now);
			if (now == Role.FREE) game.safe.put(id, game.clock + SAFE);
			if (now == Role.IT) title(List.of(player), hiding(arena) ? "You're seeking" : "You're it!",
				hiding(arena) ? "Hit a hider to find them" : "Hit somebody to tag them", ChatFormatting.RED, 5, 40, 10);
		}
		if (here.size() < 2 || !are(game, Role.IT).isEmpty()) return;
		// Nobody is it any more: somebody else has to be.
		List<UUID> free = are(game, Role.FREE);
		List<UUID> from = free.isEmpty() ? List.copyOf(game.roles.keySet()) : free;
		UUID next = from.get(RANDOM.nextInt(from.size()));
		game.roles.put(next, Role.IT);
		ServerPlayer player = server.getPlayerList().getPlayer(next);
		if (player == null) return;
		title(List.of(player), hiding(arena) ? "You're seeking now" : "You're it now!", "Whoever was it has gone", ChatFormatting.RED, 5, 40, 10);
		Arenas.tellInside(server, arena, "Whoever was it has gone: " + player.getGameProfile().name() + (hiding(arena) ? " is seeking now" : " is it now"));
	}

	// --- Caught ---

	/**
	 * One player hit another, or right-clicked them.
	 *
	 * @return whether it was between two players of this game, so the hit itself goes no further
	 */
	public static boolean hit(ServerPlayer by, Entity target) {
		if (!(target instanceof ServerPlayer hit)) return false;
		Arena arena = Arenas.of(by);
		if (arena == null || arena.phase != Arena.Phase.LIVE || !on(arena)) return false;
		Game game = game(arena);
		if (arena.closesAt > 0 || game.step != Step.CHASE || !by.isAlive() || !hit.isAlive()) return true;
		Role from = game.roles.get(by.getUUID());
		Role to = game.roles.get(hit.getUUID());
		if (from == Role.IT && to == Role.FREE) catchThem(arena, game, by, hit);
		else if (from == Role.FREE && to == Role.FROZEN) thaw(arena, game, by, hit);
		return true;
	}

	private static void catchThem(Arena arena, Game game, ServerPlayer by, ServerPlayer hit) {
		if (game.safe.getOrDefault(hit.getUUID(), 0L) > game.clock) {
			Say.bar(by, way(arena) == Way.PASS ? "No tagging straight back" : "Give them a moment");
			return;
		}
		MinecraftServer server = by.level().getServer();
		String catcher = by.getGameProfile().name();
		String caught = hit.getGameProfile().name();
		ServerLevel level = by.level();
		switch (way(arena)) {
			case JOIN -> {
				game.roles.put(hit.getUUID(), Role.IT);
				title(List.of(hit), hiding(arena) ? "Found!" : "Tagged!", hiding(arena) ? "You're seeking now" : "You're it too", ChatFormatting.RED, 3, 35, 10);
			}
			case FREEZE -> {
				game.roles.put(hit.getUUID(), Role.FROZEN);
				title(List.of(hit), "Frozen!", "Somebody free can hit you to thaw you", ChatFormatting.AQUA, 3, 35, 10);
				level.playSound(null, hit.getX(), hit.getY(), hit.getZ(), SoundEvents.PLAYER_HURT_FREEZE, SoundSource.PLAYERS, 1F, 1F);
			}
			case PASS -> {
				game.roles.put(hit.getUUID(), Role.IT);
				game.roles.put(by.getUUID(), Role.FREE);
				game.safe.put(by.getUUID(), game.clock + SAFE);
				title(List.of(hit), "You're it!", "Hit somebody to tag them", ChatFormatting.RED, 3, 35, 10);
			}
		}
		level.sendParticles(ParticleTypes.CRIT, hit.getX(), hit.getY() + 1, hit.getZ(), 12, 0.3, 0.5, 0.3, 0.2);
		level.playSound(null, hit.getX(), hit.getY(), hit.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1F, 1F);
		int left = are(game, Role.FREE).size();
		Arenas.tellInside(server, arena, catcher + (hiding(arena) ? " found " : way(arena) == Way.FREEZE ? " froze " : " tagged ") + caught
			+ (way(arena) == Way.PASS || left == 0 ? "" : ": " + left + (hiding(arena) ? " still hiding" : " still free")));
	}

	private static void thaw(Arena arena, Game game, ServerPlayer by, ServerPlayer hit) {
		game.roles.put(hit.getUUID(), Role.FREE);
		game.safe.put(hit.getUUID(), game.clock + SAFE);
		ServerLevel level = hit.level();
		title(List.of(hit), "Thawed!", "Run!", ChatFormatting.GREEN, 3, 25, 8);
		level.playSound(null, hit.getX(), hit.getY(), hit.getZ(), SoundEvents.GLASS.breakSound().orElseThrow().value(), SoundSource.PLAYERS, 1F, 1.2F);
		Arenas.tellInside(level.getServer(), arena, by.getGameProfile().name() + " thawed " + hit.getGameProfile().name());
	}

	/**
	 * What going back to their start costs somebody in this game, or null for nothing: it is a way out
	 * from under a seeker's nose, so a hider who takes it is found.
	 */
	static @Nullable String unstuckCosts(Arena arena, UUID player) {
		if (!on(arena)) return null;
		Game game = game(arena);
		return hiding(arena) && game.step == Step.CHASE && game.roles.get(player) == Role.FREE ? "it gives you up to the seekers" : null;
	}

	/** Back at their start: a hider who asked for it has given themselves up. */
	static void unstuck(Arena arena, ServerPlayer player) {
		if (unstuckCosts(arena, player.getUUID()) == null) return;
		Game game = game(arena);
		game.roles.put(player.getUUID(), Role.IT);
		Arenas.tellInside(player.level().getServer(), arena, player.getGameProfile().name() + " got stuck and gave themselves up");
	}

	/** Nobody is hurt in either game, by anybody or anything, short of what nothing survives: the void, /kill. */
	public static boolean sheltered(Entity entity, DamageSource source) {
		if (!(entity instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
		Arena arena = Arenas.of(player);
		return arena != null && arena.phase == Arena.Phase.LIVE && on(arena);
	}

	// --- What everyone wears, and how fast they go ---

	/**
	 * One player kept as their role has them: red leather and a little quicker while it, ice on their
	 * head and rooted while frozen, off the locator bar in hide and seek, on foot, and fed.
	 */
	private static void keep(Arena arena, Game game, ServerPlayer player) {
		Role role = game.step == Step.READY || game.step == Step.CHASE ? game.roles.get(player.getUUID()) : null;
		boolean frozen = role == Role.FROZEN;
		boolean first = game.marked.add(player.getUUID());
		boolean wasRooted = has(player, Attributes.JUMP_STRENGTH, JUMP);
		modify(player, Attributes.MOVEMENT_SPEED, PACE, frozen ? -1 : role == Role.IT && !hiding(arena) ? IT_SPEED : 0);
		modify(player, Attributes.JUMP_STRENGTH, JUMP, frozen ? -1 : 0);
		modify(player, Attributes.WAYPOINT_TRANSMIT_RANGE, UNSEEN, hiding(arena) ? -1 : 0);
		if (frozen != wasRooted) view(player, frozen);
		// A ride, or a friend's, is a way to outrun everybody.
		if (player.isPassenger()) player.stopRiding();
		if (player.isVehicle()) player.ejectPassengers();
		if (player.getFoodData().needsFood()) player.getFoodData().setFoodLevel(20);
		if (first || game.clock % 10 == 0 || !dressedAs(player, role)) dress(player, role);
		if (frozen && game.clock % 10 == 0) {
			player.level().sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 4, 0.3, 0.6, 0.3, 0);
		}
	}

	private static boolean has(ServerPlayer player, Holder<Attribute> attribute, Identifier id) {
		AttributeInstance instance = player.getAttribute(attribute);
		return instance != null && instance.hasModifier(id);
	}

	/** One of this game's own changes to a player, never saved with them; nothing at nought. */
	private static void modify(ServerPlayer player, Holder<Attribute> attribute, Identifier id, double by) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) return;
		AttributeModifier now = instance.getModifier(id);
		if (by == 0) {
			if (now != null) instance.removeModifier(id);
		} else if (now == null || now.amount() != by) {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, by, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/**
	 * A player's view narrows with their speed, all the way down for one who can't move. The client
	 * measures that against the walking speed it was last told, so one rooted is told a speed of
	 * nothing too: only told, since what the server keeps is saved with them.
	 */
	private static void view(ServerPlayer player, boolean rooted) {
		if (!rooted) {
			player.onUpdateAbilities();
			return;
		}
		Abilities told = new Abilities();
		told.apply(player.getAbilities().pack());
		told.setWalkingSpeed(0);
		player.connection.send(new ClientboundPlayerAbilitiesPacket(told));
	}

	private static boolean ours(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().getBooleanOr(GEAR, false);
	}

	private static @Nullable Item worn(@Nullable Role role, int slot) {
		if (role == Role.IT) return LEATHER[slot];
		return role == Role.FROZEN && slot == 0 ? Items.BLUE_ICE : null;
	}

	private static boolean dressedAs(ServerPlayer player, @Nullable Role role) {
		for (int i = 0; i < WORN.length; i++) {
			ItemStack stack = player.getItemBySlot(WORN[i]);
			Item want = worn(role, i);
			if (want == null ? ours(stack) : !ours(stack) || !stack.is(want)) return false;
		}
		return true;
	}

	private static void dress(ServerPlayer player, @Nullable Role role) {
		// Anything of this game's that has found its way off a body and into a pack is nobody's.
		for (int slot = 0; slot < player.getInventory().getNonEquipmentItems().size(); slot++) {
			if (ours(player.getInventory().getItem(slot))) player.getInventory().setItem(slot, ItemStack.EMPTY);
		}
		if (dressedAs(player, role)) return;
		for (int i = 0; i < WORN.length; i++) {
			ItemStack stack = player.getItemBySlot(WORN[i]);
			Item want = worn(role, i);
			if (want == null) {
				if (ours(stack)) player.setItemSlot(WORN[i], ItemStack.EMPTY);
			} else if (!ours(stack) || !stack.is(want)) {
				if (!stack.isEmpty() && !ours(stack)) justfatlard.pvp_dimensions.preset.ItemList.giveStack(player, stack.copy());
				player.setItemSlot(WORN[i], gear(player, want));
			}
		}
	}

	/** A piece nobody can take off, wear out or carry away. */
	private static ItemStack gear(ServerPlayer player, Item item) {
		ItemStack stack = new ItemStack(item);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(GEAR, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
		if (item != Items.BLUE_ICE) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(RED));
		stack.enchant(player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.BINDING_CURSE), 1);
		return stack;
	}

	private static void unmark(Game game, ServerPlayer player) {
		if (game.marked.remove(player.getUUID())) plain(player);
	}

	/** Everything this game does to a player, undone; nothing for one it never touched. */
	private static void plain(ServerPlayer player) {
		boolean rooted = has(player, Attributes.JUMP_STRENGTH, JUMP);
		modify(player, Attributes.MOVEMENT_SPEED, PACE, 0);
		modify(player, Attributes.JUMP_STRENGTH, JUMP, 0);
		modify(player, Attributes.WAYPOINT_TRANSMIT_RANGE, UNSEEN, 0);
		if (rooted) view(player, false);
		dress(player, null);
	}

	/** On the way out of the arena, before their own things come back. */
	static void left(ServerPlayer player, Arena arena) {
		if (!on(arena)) return;
		Game game = games.get(arena.id);
		if (game != null) game.marked.remove(player.getUUID());
		plain(player);
	}

	// --- Won ---

	private static List<Arena.Member> ahead(Arena arena) {
		int best = arena.members.values().stream().filter(member -> member.inside && !member.watching).mapToInt(member -> member.points).max().orElse(0);
		if (best <= 0) return List.of();
		return arena.members.values().stream().filter(member -> member.inside && !member.watching && member.points == best).toList();
	}

	private static String how(Arena arena, int points) {
		return (hiding(arena) ? "hidden for " : "free for ") + clock(points);
	}

	/** Everyone has had their turn, or nobody is left to have one. @return whether anybody won */
	private static boolean finish(MinecraftServer server, Arena arena) {
		List<Arena.Member> best = ahead(arena);
		if (best.isEmpty() || arena.members.size() < 2) return false;
		Goals.winPlayers(server, arena, best, how(arena, best.getFirst().points));
		return true;
	}

	/** The end of it, whether or not there is anybody to call the winner. */
	private static void close(MinecraftServer server, Arena arena) {
		if (!finish(server, arena)) Arenas.end(server, arena, "there was nobody to play with");
	}

	/** The arena's own clock ran out first: whoever is ahead has it. */
	static boolean timeUp(MinecraftServer server, Arena arena) {
		return finish(server, arena);
	}

	// --- Said ---

	private static String clock(long ticks) {
		return Arenas.clock(ticks * 50);
	}

	/** "Hidden: Alex 3:02, Sam 2:40", the best first, for the end of a turn and of the game. */
	static String tally(Arena arena) {
		List<Arena.Member> ranked = new ArrayList<>(arena.members.values());
		ranked.removeIf(member -> member.points == 0);
		if (ranked.isEmpty()) return "";
		ranked.sort(Comparator.comparingInt((Arena.Member member) -> member.points).reversed());
		return (hiding(arena) ? "Hidden: " : "Free: ") + ranked.stream().limit(5).map(member -> member.name + " " + clock(member.points)).collect(Collectors.joining(", "));
	}

	/** Which turn this is, of how many as things stand: "2 of 4". */
	static String turn(Arena arena) {
		Set<UUID> been = been(arena);
		long still = arena.inside().stream().filter(member -> !member.watching && !been.contains(member.id)).count();
		return Math.max(1, been.size()) + " of " + Math.max(1, been.size() + still);
	}

	/** One line for whoever has no board: who is it, who is left, and what to do about it. */
	static String status(Arena arena, Arena.@Nullable Member viewer) {
		Game game = game(arena);
		boolean hiding = hiding(arena);
		int free = are(game, Role.FREE).size();
		Role mine = viewer == null ? null : game.roles.get(viewer.id);
		return switch (game.step) {
			case WAITING -> "Waiting for somebody to play with";
			case BREAK -> "Next turn coming up";
			case READY -> mine == Role.IT ? hiding ? "Counting: they're hiding" : "You're it: get ready" : hiding ? "Hide!" : "Get away!";
			case CHASE -> {
				String it = list(names(arena, game, Role.IT));
				if (mine == Role.IT) yield way(arena) == Way.PASS ? "You're it: hit somebody" : free + (hiding ? " still hiding" : " still free") + ": hit them";
				if (mine == Role.FROZEN) yield "Frozen: somebody free can thaw you";
				yield (are(game, Role.IT).size() > 2 ? are(game, Role.IT).size() + (hiding ? " seeking" : " are it") : it + (hiding ? " seeking" : " it"))
					+ (way(arena) == Way.PASS ? "" : " · " + free + (hiding ? " hidden" : " free"));
			}
		};
	}

	/** The bar's words and how much of it is left, for a game whose turns have the clock; null outside a turn. */
	record Bar(String words, float left) {}

	static @Nullable Bar bar(Arena arena) {
		if (!on(arena)) return null;
		Game game = game(arena);
		if (game.step != Step.READY && game.step != Step.CHASE) return null;
		long left = Math.max(0, game.ends - game.clock);
		String what = game.step == Step.READY ? hiding(arena) ? "hiding, " : "get away, " : "";
		return new Bar(what + clock(left + 19) + " left", left / (float) Math.max(1, game.length));
	}

	static boolean isIt(Arena arena, UUID player) {
		return role(arena, player) == Role.IT;
	}

	/** What somebody is just now; null for nobody in the turn. */
	public static @Nullable Role role(Arena arena, UUID player) {
		return game(arena).roles.get(player);
	}

	public static Step step(Arena arena) {
		return game(arena).step;
	}

	/** Seconds left of this step, for the tests. */
	public static int secondsLeft(Arena arena) {
		Game game = game(arena);
		return (int) Math.max(0, (game.ends - game.clock) / 20);
	}

	/** The step cut short to this many seconds, for the tests. */
	public static void hurry(Arena arena, int seconds) {
		Game game = game(arena);
		game.ends = Math.min(game.ends, game.clock + seconds * 20L);
	}

	private static void title(Collection<ServerPlayer> to, String words, String beneath, ChatFormatting colour, int in, int stay, int out) {
		for (ServerPlayer player : to) {
			player.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
			player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(beneath).withStyle(ChatFormatting.YELLOW)));
			player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(words).withStyle(colour)));
		}
	}

	/** Heard by each of them where they stand, and by nobody else. */
	private static void sound(Collection<ServerPlayer> to, SoundEvent sound, float pitch) {
		for (ServerPlayer player : to) {
			player.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1F, pitch, RANDOM.nextLong()));
		}
	}

	static void forget(Arena arena) {
		games.remove(arena.id);
		Blackout.forget(arena);
	}

	static void clear() {
		games.clear();
		Blackout.clear();
	}
}
