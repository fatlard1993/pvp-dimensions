package justfatlard.pvp_dimensions.arena;

import java.util.Optional;
import java.util.Set;
import justfatlard.pandorical.api.Home;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.Pack;
import justfatlard.pvp_dimensions.Access;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.preset.ItemList;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.ui.ItemSessions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Going in and coming out, with everything that has to happen on the way: what a player carries
 * put aside or let through, a team and a game mode given and taken back, and home remembered.
 *
 * <p>Every way in and out comes through here: invitations, lit frames, exit portals, the leave
 * command, a death with nowhere to respawn inside, the arena ending, and a player logging back in
 * to an arena that finished while they were away. Each builds the trip and hands it to whatever
 * moves the player, since a portal does its own moving.
 */
public final class Travel {
	private Travel() {}

	public enum Why { COMMAND, PORTAL, ENDED, DEATH, LOGIN, MOVED }

	/** What an arena that keeps inventories apart puts aside at its door. */
	private static final java.util.EnumSet<Pack.Part> ISOLATED = java.util.EnumSet.of(
		Pack.Part.INVENTORY, Pack.Part.HANDS, Pack.Part.ADDED_SLOTS, Pack.Part.XP, Pack.Part.EFFECTS, Pack.Part.GAME_MODE);
	/** What one that lets things pass remembers: only the game mode, to give back. */
	private static final java.util.EnumSet<Pack.Part> PASSING = java.util.EnumSet.of(Pack.Part.GAME_MODE);

	// --- In ---

	/** From an invitation or a command: checked, then taken straight in. */
	public static void join(ServerPlayer player, Arena arena) {
		if (arena.phase == Arena.Phase.ENDED) {
			Say.to(player, arena.title() + " is over");
			return;
		}
		if (!arena.invitedOrOpen(player.getUUID()) && !Access.admin(player)) {
			Say.to(player, arena.title() + " is by invitation");
			return;
		}
		if (arena.phase == Arena.Phase.GENERATING) {
			Arenas.queue(arena, player);
			Say.to(player, arena.title() + " is still being made; you'll be taken in when it's ready");
			return;
		}
		TeleportTransition trip = enter(player, arena, Home.of(player));
		if (trip != null) door(player, trip);
	}

	/**
	 * Everything on the way in, short of moving: the visit written, the pack put aside if the
	 * arena keeps inventories apart, a team and game mode given. Null, with the reason said, when
	 * the player may not go in.
	 */
	public static @Nullable TeleportTransition enter(ServerPlayer player, Arena arena, Home home) {
		MinecraftServer server = player.level().getServer();
		ServerLevel level = Arenas.level(server, arena);
		if (level == null || !arena.open()) return null;
		Visit existing = Visit.of(player);
		if (existing != null) {
			if (!existing.arena().equals(arena.id)) Say.to(player, "You're already in an arena; /pvp leave first");
			return null;
		}
		if (ItemSessions.editing(player)) {
			Say.to(player, "Finish editing items first: /pvp done");
			return null;
		}
		if (player.isDeadOrDying()) return null;
		if (Places.heldElsewhere(player.level())) {
			Say.to(player, "Not from here: leave this world first");
			return null;
		}
		if (justfatlard.pvp_dimensions.integration.SpawnLock.held(player)) {
			Say.to(player, "Not while you're held at the spawn");
			return null;
		}

		Preset preset = arena.preset;
		boolean admin = Access.admin(player);
		Arena.Member before = arena.member(player.getUUID());
		boolean late = arena.phase == Arena.Phase.LIVE && before == null;
		if (late && preset.lateJoin == Preset.LateJoin.DENY && !admin) {
			Say.to(player, arena.title() + " has started and takes no late arrivals");
			return null;
		}
		boolean watching = late && preset.lateJoin == Preset.LateJoin.SPECTATE && !admin;
		boolean pays = !watching && !preset.entryFee.isEmpty() && (before == null || !before.paid);
		if (pays) {
			String shortOf = Fees.shortOf(player, preset.entryFee);
			if (shortOf != null) {
				Say.to(player, "It costs " + preset.entryFee.describe(6) + " to join " + arena.title() + "; you're short " + shortOf);
				return null;
			}
		}
		ItemList paid = pays ? Fees.take(player, preset.entryFee) : null;

		// Kept apart, everything they carry goes aside: the pack, what is on the pointer and in the
		// little crafting grid, the slots other mods add, experience and the effects running. The
		// game mode is always remembered, to hand back on the way out.
		Pack pack = Pack.take(player, preset.isolated() ? ISOLATED : PASSING);
		Visit.set(player, new Visit(arena.id, home, pack, Optional.empty()));
		player.removeAttached(Visit.LEFT_FROM);
		Asks.arrived(player, arena);

		Arena.Member member = arena.join(player.getUUID(), player.getGameProfile().name());
		member.inside = true;
		member.watching = watching;
		if (paid != null) {
			member.fee = paid;
			member.paid = true;
		}
		if (preset.teamsOn() && !watching) Teams.put(player, arena, member, member.team >= 0 ? member.team : Teams.smallest(arena));
		else if (!watching) Teams.hide(player, arena);
		Arenas.vault(server).touch();
		Arenas.wake(server, arena);

		GameType mode;
		if (watching) mode = GameType.SPECTATOR;
		else if (arena.phase == Arena.Phase.LOBBY) mode = GameType.ADVENTURE;
		else mode = playMode(arena);
		if (!watching && preset.activeGoal() == Preset.Goal.DESTRUCTION && member.team >= 0 && arena.fallen.contains(member.team)) {
			member.out = true;
			mode = GameType.SPECTATOR;
		}
		player.setGameMode(mode);
		Powers.give(player, arena);

		Vec3 destination;
		if (arena.phase == Arena.Phase.LOBBY && arena.lobbyStanding) destination = Lobby.arrivalFor(level, arena, player);
		else if (watching) destination = Vec3.atBottomCenterOf(arena.footprint().center(arena.highestY + 8));
		else destination = spread(player, level, Spawns.forPlayer(level, arena, member));

		boolean equip = arena.phase == Arena.Phase.LIVE && !watching;
		boolean zombie = member.zombie && preset.hordeOn() && arena.phase == Arena.Phase.LIVE;
		return new TeleportTransition(level, destination, Vec3.ZERO, Crossing.facing(arena, player), 0, Set.of(), entity -> {
			if (!(entity instanceof ServerPlayer arrived)) return;
			// A demo's guide hands the kit over itself, where one will meet them.
			boolean guided = !arena.solo.isEmpty()
				&& justfatlard.pvp_dimensions.integration.Guides.meets(arrived, justfatlard.pvp_dimensions.onboarding.Demos.of(arena));
			if (equip && !guided && !zombie) equip(arrived, arena, true);
			if (zombie) Horde.rise(arrived, arena, member);
			Borders.send(arrived, arena);
			Fog.show(arrived, arena);
			if (arena.solo.isEmpty()) Say.to(arrived, welcome(arena, watching));
			else justfatlard.pvp_dimensions.onboarding.Demos.arrived(arrived, arena);
			if (paid != null) Say.to(arrived, "You paid " + paid.describe(6) + " to come in"
				+ (preset.feesToWinners ? "; the winners share everyone's" : ""));
			if (!watching && !zombie) Loadouts.offer(arrived, arena);
			if (!watching && !zombie && arena.phase == Arena.Phase.LIVE) showSide(arrived, arena, member);
			if (!watching && arena.phase == Arena.Phase.LIVE) Games.joined(arrived, arena);
		});
	}

	/** Through a lit frame: in, and home is a step back out of the frame they walked into. */
	public static @Nullable TeleportTransition enterByGate(ServerPlayer player, Arena arena, BlockPos portal) {
		if (arena.phase == Arena.Phase.GENERATING) {
			Say.bar(player, arena.title() + " is still being made");
			return null;
		}
		if (!arena.open()) return null;
		ServerLevel level = player.level();
		return enter(player, arena, Portals.homeFromGate(level, portal, player.position(), player.getYRot(), player.getXRot()));
	}

	private static String welcome(Arena arena, boolean watching) {
		if (watching) return "You're watching " + arena.title() + ". /pvp leave to go home";
		String out = arena.preset.exitCommand ? " /pvp leave takes you home." : arena.preset.exitPortal ? " An exit portal takes you home." : "";
		if (arena.phase == Arena.Phase.LOBBY && arena.preset.waitingRoom) {
			String pick = arena.preset.teamsOn() ? " Stand on a colour to pick a team." : "";
			return "Welcome to " + arena.title() + "'s waiting room." + pick + out;
		}
		String stuck = playMode(arena) == GameType.ADVENTURE ? " Stuck? /pvp unstuck takes you back to your start." : "";
		return "Welcome to " + arena.title() + "." + out + stuck;
	}

	/** Set down on the fighting ground, when the waiting room gives way to the fight. */
	public static void setDown(ServerPlayer player, Arena arena, Arena.Member member) {
		ServerLevel level = Arenas.level(player.level().getServer(), arena);
		if (level == null) return;
		player.setGameMode(playMode(arena));
		Powers.give(player, arena);
		Vec3 spot = spread(player, level, Spawns.forPlayer(level, arena, member));
		player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), Crossing.facing(arena, player), 0, true);
		equip(player, arena, true);
		Borders.send(player, arena);
		if (!member.picked && arena.preset.picksLoadout()) Loadouts.offer(player, arena);
		showSide(player, arena, member);
		Games.joined(player, arena);
	}

	/**
	 * Which side this player is on, across the middle of their screen in its colour, as they are
	 * set down in a fight with teams, and where their side's own piece of it is where it has one.
	 */
	static void showSide(ServerPlayer player, Arena arena, Arena.Member member) {
		if (!arena.preset.teamsOn() || member.team < 0) return;
		String side = CopsRobbers.side(arena, member.team);
		String where = switch (arena.preset.activeGoal()) {
			case BOWLING -> "Your lane is the " + side.toLowerCase(java.util.Locale.ROOT) + " one, right in front of you";
			case BATTLESHIP, MINESWEEPER, MASTERMIND, GUESS_WHO -> "Your board is the one right in front of you";
			default -> "";
		};
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 50, 15));
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
			net.minecraft.network.chat.Component.literal(where).withStyle(net.minecraft.ChatFormatting.YELLOW)));
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
			net.minecraft.network.chat.Component.literal(arena.preset.activeGoal() == Preset.Goal.COPS_AND_ROBBERS ? side : side + " team")
				.withStyle(style -> style.withColor(justfatlard.pvp_dimensions.preset.TeamColors.of(member.team).team().textColor()))));
	}

	/**
	 * Onto another team just after arriving in a live fight, where that keeps the teams even: no
	 * more on it than on the smallest. Put down at the new team's spawn, with a compass for it.
	 * What went wrong, or null.
	 */
	public static @Nullable String changeTeam(ServerPlayer player, Arena arena, Arena.Member member, int team) {
		if (arena.phase != Arena.Phase.LIVE || !arena.preset.teamsOn() || team < 0 || team >= arena.preset.teams) return "No team to change to";
		if (member.team == team) return null;
		if (!Loadouts.fresh(player)) return "Teams are picked in the moments after you arrive";
		if (!Teams.open(arena, team, member)) return "Too many on " + justfatlard.pvp_dimensions.preset.TeamColors.of(team).name() + " already";
		ServerLevel level = Arenas.level(player.level().getServer(), arena);
		if (level == null) return "The arena isn't there";
		Teams.put(player, arena, member, team);
		Teams.dress(player, arena, member);
		Vec3 spot = spread(player, level, Spawns.forPlayer(level, arena, team));
		player.teleportTo(level, spot.x, spot.y, spot.z, Set.of(), player.getYRot(), 0, true);
		GoalCompass.give(player, arena, member);
		Say.to(player, "You're on " + justfatlard.pvp_dimensions.preset.TeamColors.of(team).name());
		showSide(player, arena, member);
		return null;
	}

	/**
	 * Beside anyone already standing at this spot rather than inside them, the way every teleport
	 * of Pandorical's landing puts people down: a whole waiting room or team sent to one spot ends
	 * up shoulder to shoulder. The spot itself where nothing near it will do.
	 */
	public static Vec3 spread(ServerPlayer player, ServerLevel level, Vec3 spot) {
		justfatlard.pandorical.api.LandingApi.Spot landed = PandoricalApi.landing().near(player, level, spot.x, spot.y, spot.z);
		return landed.found() ? landed.at() : spot;
	}

	/** Adventure only where the goal needs no digging or building; custom is survival, its powers given by {@link Powers}. */
	public static GameType playMode(Arena arena) {
		Preset preset = arena.preset;
		return switch (ModeChanges.current(arena)) {
			case CREATIVE -> GameType.CREATIVE;
			case ADVENTURE -> preset.needsSurvival() ? GameType.SURVIVAL : GameType.ADVENTURE;
			case SURVIVAL, CUSTOM -> GameType.SURVIVAL;
		};
	}

	/**
	 * What a player holds taken off them before a kit goes on, only where the arena took their own
	 * things off them at the door. Where it did not, what is in their hands is their own, and the kit
	 * goes on top of it.
	 */
	public static void empty(ServerPlayer player, Arena arena) {
		if (arena.preset.isolated()) player.getInventory().clearContent();
	}

	/** The entry kit, or on a respawn whatever the preset says a respawn gets; healed and fed either way. */
	public static void equip(ServerPlayer player, Arena arena, boolean entering) {
		Preset preset = arena.preset;
		Arena.Member member = arena.member(player.getUUID());
		if (member != null) {
			Loadouts.equip(player, arena, member, entering);
		} else if (entering) {
			preset.entryKit.give(player);
		} else if (preset.respawnKit != Preset.RespawnKit.NONE) {
			empty(player, arena);
			(preset.respawnKit == Preset.RespawnKit.CUSTOM ? preset.respawnCustom : preset.entryKit).give(player);
		}
		if (member != null) {
			Goals.supply(player, arena, member);
			GoalCompass.give(player, arena, member);
			Teams.dress(player, arena, member);
		}
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5);
		Powers.handOut(player, arena);
		player.containerMenu.broadcastChanges();
	}

	// --- Out ---

	/** Out and home now: the leave command. */
	public static void goHome(ServerPlayer player, @Nullable Arena arena, Why why) {
		TeleportTransition trip = leave(player, arena, why);
		if (trip != null) door(player, trip);
	}

	/**
	 * Out and home once the ground there has loaded, which is a tick or two later where it was
	 * already loaded: the arena ending, with everyone in it going at once. Until then nothing is
	 * handed back and the visit stands, so a player who logs out on the way comes home at their
	 * next login the way anyone away from an ended arena does. If the server stops first, anyone
	 * still waiting goes at once, their ground loaded on the spot.
	 * {@code then} runs once they have gone, or once they no longer can.
	 */
	public static void goHomeWhenLoaded(ServerPlayer player, Arena arena, Why why, Runnable then) {
		MinecraftServer server = player.level().getServer();
		Visit visit = Visit.of(player);
		if (visit == null) {
			then.run();
			return;
		}
		ServerLevel level = server.getLevel(visit.home().dimension());
		Vec3 at;
		if (level == null || Places.isArena(visit.home().dimension())) {
			level = server.overworld();
			at = Vec3.atBottomCenterOf(level.getRespawnData().pos());
		} else {
			at = new Vec3(visit.home().x(), visit.home().y(), visit.home().z());
		}
		java.util.UUID id = player.getUUID();
		Landing.whenLoaded(player, level, at, () -> {
			ServerPlayer now = server.getPlayerList().getPlayer(id);
			Visit still = now != null ? Visit.of(now) : null;
			if (still != null && still.arena().equals(arena.id) && !now.isDeadOrDying()) goHome(now, arena, why);
			then.run();
		});
	}

	/**
	 * Everything on the way out, short of moving: the arena's pack traded back for the one put
	 * aside, keeping whatever the preset lets out and a winner's prize, team and game mode handed
	 * back. The trip home, or null where the player is already somewhere else.
	 */
	public static @Nullable TeleportTransition leave(ServerPlayer player, @Nullable Arena arena, Why why) {
		Visit visit = Visit.of(player);
		if (visit == null) return null;
		// Off on a side trip (a Miniature Bench's workshop, from a demo), they are holding that
		// mod's pack with the arena's put aside under it: back here first, with the arena's pack.
		if (away(player)) PandoricalApi.sideTrips().callBack(player);
		MinecraftServer server = player.level().getServer();
		Preset preset = arena != null ? arena.preset : null;
		boolean winner = arena != null && arena.winners.remove(player.getUUID());
		ItemList prize = winner ? arena.prizeItems() : null;
		Horde.leave(player);
		if (arena != null) Chase.left(player, arena);
		GoalCompass.strip(player);
		Arena.Member leaving = arena != null ? arena.member(player.getUUID()) : null;
		if (leaving != null) Fees.leftEarly(arena, leaving);
		ItemList owed = arena != null ? arena.owed.remove(player.getUUID()) : null;

		if (visit.isolated()) {
			// Their own things back over the arena's, which go, but what the preset lets out.
			boolean keepsAny = preset != null && !preset.makesItems();
			visit.pack().restore(player, true, stack -> keepsAny
				&& (winner && preset.winnersKeepPack || preset.rewardsOut() && preset.rewards.allows(stack.getItem())));
			if (prize != null) for (ItemStack stack : prize.stacks()) ItemList.giveStack(player, stack);
			if (owed != null) for (ItemStack stack : owed.stacks()) ItemList.giveStack(player, stack);
			// The arena's effects go; those running at the door come back with the pack. A visit begun
			// before effects were put aside has none to hand back.
			if (!visit.pack().has(Pack.Part.EFFECTS)) player.removeAllEffects();
		} else {
			if (prize != null) prize.give(player);
			if (owed != null) owed.give(player);
		}
		if (prize != null) Say.to(player, "Your prize from " + arena.title() + ": " + prize.describe(8));
		if (owed != null) Say.to(player, "From " + arena.title() + "'s entry fees: " + owed.describe(8));
		Fog.show(player, null);
		justfatlard.pvp_dimensions.ui.GameHud.hide(player);
		player.containerMenu.broadcastChanges();

		GameType before = visit.pack().has(Pack.Part.GAME_MODE) ? visit.pack().savedGameMode() : GameType.SURVIVAL;
		if (player.gameMode() != before) player.setGameMode(before);
		before.updatePlayerAbilities(player.getAbilities());
		player.onUpdateAbilities();
		Powers.take(player);
		Teams.restore(player, visit.team().orElse(null));
		Visit.set(player, null);
		if (why == Why.MOVED) player.setAttached(Visit.LEFT_FROM, visit.home());
		else player.removeAttached(Visit.LEFT_FROM);

		if (arena != null) {
			Arena.Member member = arena.member(player.getUUID());
			if (member != null) {
				member.inside = false;
				member.watching = false;
			}
			Arenas.unbar(arena, player);
			Arenas.vault(server).touch();
			Arenas.forgetIfSettled(server, arena);
			justfatlard.pvp_dimensions.onboarding.Demos.left(player, arena, winner);
			Games.left(player, arena);
		}

		// Only someone still standing in an arena dimension needs taking home; a respawn or
		// another mod's teleport has already put them somewhere else.
		return Places.isArena(player.level().dimension()) ? home(server, visit.home()) : null;
	}

	/** Stepped out to another mod's world from a demo, and coming back: still in the arena. */
	public static boolean away(ServerPlayer player) {
		return PandoricalApi.sideTrips().away(player);
	}

	/**
	 * Whether this player may step out to another mod's world and come back. Only from a demo:
	 * nothing comes home from one, and it is played alone, so nobody waits on them or fights them
	 * while they are gone. From a game, the trip would be a way out of the fight that keeps the kit.
	 */
	public static boolean mayStepAside(ServerPlayer player) {
		Visit visit = Visit.of(player);
		if (visit == null) return false;
		Arena arena = Arenas.get(player.level().getServer(), visit.arena());
		return arena != null && !arena.solo.isEmpty() && arena.phase == Arena.Phase.LIVE
			&& player.level().dimension().equals(arena.dimension);
	}

	/** The trip home, for a respawn that must come out there. */
	public static TeleportTransition homeTrip(MinecraftServer server, Home home) {
		return home(server, home);
	}

	/** The world's spawn, for anyone whose own home is gone, unknown, or nowhere safe to stand. */
	public static TeleportTransition spawnTrip(MinecraftServer server) {
		ServerLevel level = server.overworld();
		Vec3 spawn = Vec3.atBottomCenterOf(level.getRespawnData().pos());
		TeleportTransition.PostTeleportTransition told = entity -> {
			if (entity instanceof ServerPlayer player) Say.to(player, "Home");
		};
		TeleportTransition trip = Landing.to(level, spawn, 0, 0, told);
		return trip != null ? trip : new TeleportTransition(level, spawn, Vec3.ZERO, 0, 0, Set.of(), told);
	}

	/** Back where they came from, set down safely, or at spawn where that is gone or over the void. */
	private static TeleportTransition home(MinecraftServer server, Home home) {
		ServerLevel level = server.getLevel(home.dimension());
		if (level == null || Places.isArena(home.dimension())) return spawnTrip(server);
		TeleportTransition trip = Landing.to(level, new Vec3(home.x(), home.y(), home.z()), home.yaw(), home.pitch(), TeleportTransition.DO_NOTHING);
		return trip != null ? trip : spawnTrip(server);
	}

	// --- Loose ends ---

	/**
	 * Logging in. A visit to an arena that ended while they were away, or that no longer exists,
	 * ends now, and they are put back where they came from. Anyone standing in an arena dimension
	 * with no visit at all is put at spawn: there is nothing under them.
	 *
	 * <p>Someone back on the death screen is handed nothing: whatever goes into a body is lost when
	 * it respawns. Their visit ends at the respawn instead.
	 */
	public static void loggedIn(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		boolean dead = player.isDeadOrDying();
		Visit visit = Visit.of(player);
		if (visit != null) {
			Arena arena = Arenas.get(server, visit.arena());
			boolean here = player.level().dimension().equals(arena == null ? null : arena.dimension);
			if (arena == null || arena.phase == Arena.Phase.ENDED || !here && !away(player)) {
				if (!dead) {
					TeleportTransition trip = leave(player, arena, Why.LOGIN);
					if (trip != null) door(player, trip);
				}
				if (arena != null) Say.to(player, arena.title() + " ended while you were away");
			} else {
				Arena.Member member = arena.join(player.getUUID(), player.getGameProfile().name());
				member.inside = true;
				Arenas.wake(server, arena);
				if (!here) return;
				Fog.show(player, arena);
				Powers.give(player, arena);
				if (!dead && !arena.footprint().containsBlock(player.getX(), player.getZ())) {
					ServerLevel level = player.level();
					Vec3 back = arena.lobbyStanding ? Lobby.arrivalFor(level, arena, player) : spread(player, level, Spawns.forPlayer(level, arena, member));
					player.teleportTo(level, back.x, back.y, back.z, Set.of(), player.getYRot(), 0, true);
				}
				Borders.send(player, arena);
				Loadouts.askWhenBack(player, arena, member);
			}
		} else if (!dead && Places.isArena(player.level().dimension())
				&& (!Access.admin(player) || Arenas.at(player.level(), player.getX(), player.getZ()) == null)) {
			// Nobody is left standing where no arena is: that ground is gone, or about to be.
			door(player, turnedAway(server, player));
		}
	}

	private static final java.util.Map<java.util.UUID, Long> strayed = new java.util.HashMap<>();

	/**
	 * Anyone whose visit says they are in an arena but who has been somewhere else for a few
	 * seconds has left it, whatever took them: their own things come back. Every way out this
	 * mod knows of ends the visit itself; this is for the ways it does not.
	 */
	public static void sweep(MinecraftServer server) {
		long now = System.currentTimeMillis();
		java.util.Set<java.util.UUID> seen = new java.util.HashSet<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Visit visit = Visit.of(player);
			if (visit == null || player.isDeadOrDying() || Landing.waiting(player.getUUID())) continue;
			Arena arena = Arenas.get(server, visit.arena());
			if (arena != null && arena.phase != Arena.Phase.ENDED && (player.level().dimension().equals(arena.dimension) || away(player))) continue;
			seen.add(player.getUUID());
			long since = strayed.computeIfAbsent(player.getUUID(), id -> now);
			if (now - since < 3000) continue;
			strayed.remove(player.getUUID());
			TeleportTransition trip = leave(player, arena, Why.MOVED);
			if (trip != null) door(player, trip);
		}
		strayed.keySet().retainAll(seen);
	}

	/**
	 * Why no teleport may set this player down on arena ground, or null where this mod has no
	 * rule against it: Pandorical's crossing guard asks it (see {@link ArenaKeeper}).
	 *
	 * <p>Coming in is refused with the door named, because the door does work a teleport skips:
	 * {@link #enter} is where the stash is taken, the fee paid, a team and a game mode given.
	 * Teleporting in leaves a player standing in an arena holding their own things where nobody else
	 * has theirs, owing an entry nobody collected. An admin is not stopped: somebody has to be able to
	 * get in and build.
	 *
	 * <p>Going out is not answered here: a teleport out is offered to the player as leaving, the same
	 * for every doors-only world, where this arena lets them go by choice ({@link #mayLeaveByChoice}),
	 * and refused where it does not.
	 */
	public static @Nullable String refuseEntry(ServerPlayer player, ServerLevel level, double x, double z) {
		if (Visit.of(player) != null || !Places.isArena(level.dimension()) || Access.admin(player)) return null;
		String who = player.getGameProfile().name();
		Arena arena = Arenas.at(level, x, z);
		if (arena == null) {
			return who + " has no arena to be put down in: arena ground is entered by invitation or through a lit frame";
		}

		String fee = "charges " + arena.preset.entryFee.describe(6) + " at the door";
		String door = arena.preset.isolated()
			? arena.preset.entryFee.isEmpty() ? "puts what a player carries aside at the door"
				: "puts what a player carries aside and " + fee
			: arena.preset.entryFee.isEmpty() ? null : fee;
		return who + " has no invitation to " + arena.title() + (door == null ? "" : ", which " + door)
			+ ". Ask them in instead: /pvp invite " + who + " " + arena.id;
	}

	/**
	 * Whether a teleport that is not one of this mod's doors may carry this player across arena
	 * ground's edge to {@code to}. Into the arena their visit is for (their door already wrote it: a lit
	 * gate's trip, a respawn's); out of ground whose arena is gone, or that they stand on with no visit,
	 * to an ordinary world; and in, for an admin, from an ordinary world.
	 */
	public static boolean mayCross(ServerPlayer player, ServerLevel to) {
		boolean fromArena = Places.isArena(player.level().dimension());
		boolean toArena = Places.isArena(to.dimension());
		if (fromArena == toArena) return false;
		Visit visit = Visit.of(player);
		if (visit != null) {
			Arena arena = Arenas.get(player.level().getServer(), visit.arena());
			return arena == null ? fromArena : to.dimension().equals(arena.dimension);
		}
		boolean elsewhereClosed = PandoricalApi.realms().has(fromArena ? to.dimension() : player.level().dimension(),
			justfatlard.pandorical.api.RealmApi.Trait.DOORS_ONLY);
		if (elsewhereClosed) return false;
		return fromArena || Access.admin(player);
	}

	/**
	 * Whether this player may leave their arena because they choose to: by its leave command or an
	 * exit portal, where the preset has either. Pandorical's {@code Keeper.mayLeave} asks it before a
	 * teleport out is offered to the player as leaving; where it is false, the teleport is refused.
	 */
	public static boolean mayLeaveByChoice(ServerPlayer player) {
		Visit visit = Visit.of(player);
		if (visit == null) return true;
		Arena arena = Arenas.get(player.level().getServer(), visit.arena());
		return arena == null || arena.preset.exitCommand || arena.preset.exitPortal || Access.admin(player);
	}

	/**
	 * Moved between dimensions by something that is not this mod's door: one let through by
	 * another mod's own door. Out of an arena that way still counts as leaving it.
	 */
	public static void changedLevel(ServerPlayer player, ServerLevel from, ServerLevel to) {
		Visit visit = Visit.of(player);
		if (visit == null) return;
		Arena arena = Arenas.get(player.level().getServer(), visit.arena());
		if (arena == null) return;
		if (from.dimension().equals(arena.dimension) && !to.dimension().equals(arena.dimension) && !away(player)) {
			leave(player, arena, Why.MOVED);
		} else if (to.dimension().equals(arena.dimension) && !from.dimension().equals(arena.dimension)) {
			// Back from a side trip: the trip there drew that world's border and reach for them.
			Borders.send(player, arena);
			Fog.show(player, arena);
		}
	}

	/**
	 * Come onto arena ground with no visit, by whatever let them: turned round. Told by
	 * Pandorical once the move is over, never from inside it, where turning them round recurses.
	 */
	public static void enteredArena(ServerPlayer player) {
		if (!Places.isArena(player.level().dimension()) || Visit.of(player) != null || Access.admin(player)) return;
		Say.to(player, player.hasAttached(Visit.LEFT_FROM) ? "That arena is behind you; back to where you were before it"
			: "Arenas are entered by invitation or through a lit frame");
		door(player, turnedAway(player.level().getServer(), player));
	}

	/** One of this mod's own trips across arena ground's edge, which Pandorical's guard lets through. */
	public static @Nullable ServerPlayer door(ServerPlayer player, TeleportTransition trip) {
		return PandoricalApi.visits().throughDoor(() -> player.teleport(trip));
	}

	/** Off arena ground with no visit: to where their last visit began, if something else ended it, or to the overworld. */
	private static TeleportTransition turnedAway(MinecraftServer server, ServerPlayer player) {
		Home before = player.removeAttached(Visit.LEFT_FROM);
		return home(server, before != null ? before : new Home(Places.OVERWORLD, 0, 0, 0, 0, 0));
	}
}
