package justfatlard.pvp_dimensions.gametest;

import justfatlard.pandorical.gametest.Pictures;
import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Chase;
import justfatlard.pvp_dimensions.arena.Chase.Role;
import justfatlard.pvp_dimensions.arena.Chase.Step;
import justfatlard.pvp_dimensions.arena.Lobby;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.arena.Unstuck;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

/**
 * Tag its three ways and hide and seek, each with a player at a client and others joined as
 * connections: who is it, what a catch does, the scoring, and everyone who comes, goes and comes back
 * in the middle of a turn.
 */
public final class ChasePlays implements FabricClientGameTest {
	private final List<ServerPlayer> joined = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(creation -> creation.setGenerateStructures(true)).create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.SURVIVAL);
				player.getInventory().clearContent();
				player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
				player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			});
			plain(context, server, connection);
			spreading(context, server, connection);
			freeze(context, server, connection);
			hiding(context, server, connection);
		}
		System.out.println("[pvp-dimensions test] PASSED ChasePlays");
	}

	// --- One it at a time: passed on by a real click, never straight back, and kept by whoever leaves with it ---

	private void plain(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		open(context, server, connection, Kinds.TAG, 2, preset -> preset.tagStyle = Preset.TagStyle.PLAIN);
		begun(server);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			// The client is made it, by whoever is, unless it already is.
			if (role(s, me) != Role.IT) Chase.hit(only(s, Role.IT), me);
			check(role(s, me) == Role.IT, "a tag did not make the tagged it: " + role(s, me));
			check(count(s, Role.IT) == 1, count(s, Role.IT) + " are it in plain tag");
		});
		context.waitTicks(70);
		ServerPlayer near = joined.get(0);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(me.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE), "whoever is it is not in red");
			check(me.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.105, "whoever is it is no quicker: " + me.getAttributeValue(Attributes.MOVEMENT_SPEED));
			beside(me, near);
		});
		face(context, server, connection, near);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(6);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(role(s, near) == Role.IT && role(s, me) == Role.FREE, "a click did not pass it on: " + role(s, near) + ", " + role(s, me));
			check(near.getHealth() == near.getMaxHealth(), "the tag hurt");
			check(me.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "still in red after passing it on");
			Chase.hit(near, me);
			check(role(s, me) == Role.FREE, "it was tagged straight back");
			me.hurtServer(me.level(), me.damageSources().fall(), 8);
			check(me.getHealth() == me.getMaxHealth(), "a fall hurt somebody playing tag");
		});
		inFront(context, server, connection);
		Tables.picture(context, connection, "tag");
		// Whoever is it logs out: somebody else has it, and gives it back when they return.
		server.runOnServer(s -> leave(near));
		context.waitTicks(4);
		server.runOnServer(s -> check(count(s, Role.IT) == 1, "nobody is it after whoever was left"));
		ServerPlayer again = server.computeOnServer(s -> back(s, near));
		context.waitTicks(4);
		server.runOnServer(s -> check(role(s, again) == Role.IT && count(s, Role.IT) == 1, "logging out was a way to stop being it: " + role(s, again)));
		close(context, server, connection);
	}

	// --- The tagged join in: latecomers and leavers too, everyone has a turn, the most time free wins ---

	private void spreading(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		open(context, server, connection, Kinds.TAG, 2, preset -> { });
		begun(server);
		context.waitTicks(40);
		ServerPlayer late = server.computeOnServer(s -> {
			ServerPlayer player = join(s, "Late");
			enter(s, player);
			return player;
		});
		context.waitTicks(4);
		server.runOnServer(s -> {
			check(role(s, late) == Role.IT, "a latecomer is not it: " + role(s, late));
			List<ServerPlayer> free = all(s, Role.FREE);
			check(free.size() == 2, free.size() + " of the first three are free, not two");
			check(points(s, free.get(0)) >= 40, "being free scores nothing: " + points(s, free.get(0)));
			check(points(s, late) == 0, "being it scored " + points(s, late));
			Chase.hit(late, free.get(0));
			check(role(s, free.get(0)) == Role.IT && role(s, late) == Role.IT, "a tag did not spread");
		});
		// Out of a tight corner by logging out: back, and it.
		ServerPlayer runner = server.computeOnServer(s -> all(s, Role.FREE).stream().filter(player -> joined.contains(player)).findFirst().orElse(null));
		if (runner != null) {
			server.runOnServer(s -> leave(runner));
			context.waitTicks(4);
			server.runOnServer(s -> back(s, runner));
			context.waitTicks(4);
			server.runOnServer(s -> check(all(s, Role.IT).stream().anyMatch(player -> player.getUUID().equals(runner.getUUID())) || Chase.step(arena(s)) != Step.CHASE,
				"logging out was a way to stay free"));
		} else {
			server.runOnServer(s -> Chase.hit(late, all(s, Role.FREE).get(0)));
		}
		context.waitTicks(4);
		server.runOnServer(s -> check(Chase.step(arena(s)) == Step.BREAK, "with nobody free the turn did not end: " + Chase.step(arena(s))));

		// The other three have a turn each, and then somebody has won.
		for (int turn = 2; turn <= 4; turn++) {
			chase(context, server);
			server.runOnServer(s -> check(count(s, Role.IT) == 1 && count(s, Role.FREE) == 3, "a turn began with " + count(s, Role.IT) + " it and " + count(s, Role.FREE) + " free"));
			context.waitTicks(30);
			server.runOnServer(s -> {
				check(arena(s).closesAt == 0, "it was won with turns still to come");
				Chase.hurry(arena(s), 0);
			});
			context.waitTicks(3);
		}
		server.runOnServer(s -> {
			Arena arena = arena(s);
			check(arena.closesAt > 0, "everyone has had a turn and nobody has won: " + Chase.step(arena));
			int best = arena.members.values().stream().mapToInt(member -> member.points).max().orElse(0);
			check(!arena.winners.isEmpty() && arena.winners.stream().allMatch(id -> arena.member(id).points == best), "the winner is not whoever was free longest");
		});
		Tables.shoot(context, "tag-won");
		close(context, server, connection);
	}

	// --- Frozen where they stand till somebody free hits them ---

	private void freeze(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		open(context, server, connection, Kinds.TAG, 3, preset -> preset.tagStyle = Preset.TagStyle.FREEZE);
		// Turn about until it is not the client's, so the client is there to be frozen.
		begun(server);
		if (server.computeOnServer(s -> role(s, connection.getServerPlayer()) == Role.IT)) {
			server.runOnServer(s -> Chase.hurry(arena(s), 0));
			context.waitTicks(3);
			chase(context, server);
		}
		float fov = context.computeOnClient(client -> client.player.getFieldOfViewModifier(true, 1F));
		server.runOnServer(s -> {
			clear(connection.getServerPlayer());
			Chase.hit(only(s, Role.IT), connection.getServerPlayer());
		});
		context.waitTicks(15);
		Vec3 stuck = server.computeOnServer(s -> connection.getServerPlayer().position());
		context.getInput().holdKeyFor(options -> options.keyUp, 20);
		context.getInput().holdKeyFor(options -> options.keyJump, 10);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(role(s, me) == Role.FROZEN, "a tag did not freeze: " + role(s, me));
			check(me.position().distanceTo(stuck) < 0.1, "a frozen player walked from " + stuck + " to " + me.position());
			check(me.getItemBySlot(EquipmentSlot.HEAD).is(Items.BLUE_ICE), "no ice on a frozen player");
		});
		float rooted = context.computeOnClient(client -> client.player.getFieldOfViewModifier(true, 1F));
		check(Math.abs(rooted - fov) < 0.05, "a frozen player's view narrowed from " + fov + " to " + rooted);
		Tables.shoot(context, "tag-frozen");
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			ServerPlayer friend = all(s, Role.FREE).get(0);
			Chase.hit(friend, me);
			check(role(s, me) == Role.FREE, "a friend's hit did not thaw");
			Chase.hit(only(s, Role.IT), me);
			check(role(s, me) == Role.FREE, "caught again the moment they were thawed");
		});
		context.waitTicks(70);
		context.getInput().holdKeyFor(options -> options.keyUp, 20);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(me.position().distanceTo(stuck) > 0.5, "a thawed player can't walk: " + role(s, me) + " at " + me.position()
				+ " facing " + me.getDirection() + ", before them " + me.level().getBlockState(me.blockPosition().relative(me.getDirection())));
			for (ServerPlayer free : all(s, Role.FREE)) Chase.hit(only(s, Role.IT), free);
		});
		context.waitTicks(3);
		server.runOnServer(s -> check(Chase.step(arena(s)) == Step.BREAK, "with everybody frozen the turn did not end"));
		close(context, server, connection);
	}

	// --- Hide and seek: shut in to count, let out, the found seeking too ---

	private void hiding(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		open(context, server, connection, Kinds.HIDE_AND_SEEK, 3, preset -> preset.nameTags = Preset.NameTags.SHOWN);
		server.waitFor(s -> Chase.step(arena(s)) == Step.READY, 200);
		context.waitTicks(5);
		server.runOnServer(s -> {
			Arena arena = arena(s);
			ServerPlayer seeker = only(s, Role.IT);
			check(doors(seeker.level(), arena) >= 6, "no village to hide in: " + doors(seeker.level(), arena) + " doors");
			BoxCheck.shut(seeker.level(), arena);
			check(seeker.position().distanceTo(Lobby.arrival(arena)) < 5, "the seeker is not shut in: " + seeker.position());
			for (ServerPlayer player : everyone(s)) {
				check(player.getAttributeValue(Attributes.WAYPOINT_TRANSMIT_RANGE) == 0, player.getScoreboardName() + " shows on the locator bar");
				var team = s.getScoreboard().getPlayersTeam(player.getScoreboardName());
				check(team != null && team.getNameTagVisibility() == net.minecraft.world.scores.Team.Visibility.NEVER, player.getScoreboardName() + "'s name shows");
			}
			for (ServerPlayer hider : all(s, Role.FREE)) check(hider.getY() < arena.lobbyY - 5, hider.getScoreboardName() + " starts up on the box: " + hider.position());
			// Out of the box by whatever way: straight back in.
			ServerPlayer hider = all(s, Role.FREE).get(0);
			seeker.teleportTo(hider.getX(), hider.getY(), hider.getZ());
			Chase.hit(seeker, hider);
			check(role(s, hider) == Role.FREE, "found before the counting was done");
		});
		context.waitTicks(3);
		server.runOnServer(s -> check(only(s, Role.IT).position().distanceTo(Lobby.arrival(arena(s))) < 5, "the seeker got out while counting"));
		// Logged out while hiding: back, and shut in with the seeker.
		ServerPlayer gone = server.computeOnServer(s -> all(s, Role.FREE).stream().filter(joined::contains).findFirst().orElseThrow());
		server.runOnServer(s -> leave(gone));
		context.waitTicks(3);
		server.runOnServer(s -> back(s, gone));
		context.waitTicks(4);
		server.runOnServer(s -> {
			check(count(s, Role.IT) == 2, "a hider who logged out is hiding again");
			for (ServerPlayer it : all(s, Role.IT)) check(it.position().distanceTo(Lobby.arrival(arena(s))) < 5, "somebody seeking is loose while the rest hide");
		});
		Tables.shoot(context, "hide-and-seek-counting");
		chase(context, server);
		server.runOnServer(s -> {
			Arena arena = arena(s);
			for (ServerPlayer it : all(s, Role.IT)) check(it.getY() < arena.lobbyY - 5, "a seeker was not let out: " + it.position());
			check(all(s, Role.IT).get(0).level().getBlockState(Lobby.floorCenter(arena)).isAir(), "the box is still there");
			Chase.hurry(arena, 31);
			check(all(s, Role.FREE).size() == 2, all(s, Role.FREE).size() + " hiding, not two");
			// A hider asks to be unstuck: it works, and gives them up.
			ServerPlayer stuck = all(s, Role.FREE).get(0);
			UnstuckReturns.anew(stuck);
			Unstuck.ask(stuck);
			check(Ago.by(5_000, Unstuck.class, "asked", stuck.getUUID()), "a hider can't ask to be unstuck");
		});
		context.waitTicks(130);
		server.runOnServer(s -> {
			check(count(s, Role.IT) == 3, "/pvp unstuck took a hider back to the middle and left them hiding");
			check(all(s, Role.FREE).stream().allMatch(hider -> points(s, hider) > 100), "hiding scores nothing");
		});
		if (Pictures.wanted()) village(context, server, connection);
		server.runOnServer(s -> Chase.hit(all(s, Role.IT).get(0), all(s, Role.FREE).get(0)));
		context.waitTicks(3);
		server.runOnServer(s -> check(Chase.step(arena(s)) == Step.BREAK, "with everybody found the turn did not end"));

		// Everybody else goes: nobody to play with, and then it is over and nobody is left waiting.
		server.runOnServer(s -> List.copyOf(joined).forEach(ChasePlays::leave));
		server.waitFor(s -> Chase.step(arena(s)) == Step.WAITING, 400);
		server.runOnServer(s -> Chase.hurry(arena(s), 1));
		context.waitTicks(30);
		server.runOnServer(s -> check(arena(s) == null || arena(s).closesAt > 0, "a game of one goes on"));
		joined.clear();
		close(context, server, connection);
	}

	/** The ground from over it, a picture of what there is to hide in. */
	private static void village(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		Vec3 middle = server.computeOnServer(s -> Vec3.atCenterOf(arena(s).footprint().center(arena(s).surfaceY)));
		server.runOnServer(s -> {
			connection.getServerPlayer().getAbilities().mayfly = true;
			connection.getServerPlayer().getAbilities().flying = true;
			connection.getServerPlayer().onUpdateAbilities();
		});
		Tables.look(context, server, connection, middle.add(-34, 26, -34), middle);
		Tables.picture(context, connection, "hide-and-seek");
		context.waitTicks(20);
		Tables.look(context, server, connection, middle.add(0, 45, 1), middle);
		Tables.shoot(context, "hide-and-seek-above");
	}

	/** The box the seekers count in, looked at a block at a time: a single gap is a peephole. */
	private static final class BoxCheck {
		static void shut(ServerLevel level, Arena arena) {
			var middle = Lobby.floorCenter(arena);
			for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = 0; dy <= 4; dy++) {
				if (Math.abs(dx) != 4 && Math.abs(dz) != 4 && dy != 0 && dy != 4) continue;
				var pos = middle.offset(dx, dy, dz);
				check(level.getBlockState(pos).canOcclude(), "the box can be seen out of at " + pos);
			}
		}
	}

	// --- The people ---

	/** A game of this kind with the client and so many others in it, begun from its waiting room. */
	private void open(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, Kinds kind, int others, Consumer<Preset> tweak) {
		server.runOnServer(s -> {
			Preset preset = kind.make();
			tweak.accept(preset);
			check(Arenas.start(s, connection.getServerPlayer(), kind.name().toLowerCase() + "-test", preset,
				new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
					throw new AssertionError("the arena would not start: " + complaint);
				}) != null, "no arena");
		});
		server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LOBBY
			&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
		server.runOnServer(s -> {
			joined.clear();
			for (int i = 0; i < others; i++) {
				ServerPlayer player = join(s, List.of("Ann", "Ben", "Cat").get(i));
				joined.add(player);
				enter(s, player);
			}
			check(connection.getServerPlayer().getInventory().countItem(Items.DIAMOND) == 0, "what was carried came in");
			Arenas.goLive(s, arena(s));
		});
		// Before the client has drawn the ground, which can take longer than a head start.
		server.waitFor(s -> Chase.step(arena(s)) == Step.READY, 400);
		connection.waitForChunksRender();
	}

	/** The first turn come to its chase, which it may have by itself while the client was drawing the ground. */
	private static void begun(TestServerContext server) {
		server.runOnServer(s -> {
			if (Chase.step(arena(s)) == Step.READY) Chase.hurry(arena(s), 1);
		});
		server.waitFor(s -> Chase.step(arena(s)) == Step.CHASE, 100);
	}

	/** The head start, or the hiding, hurried through to the chase. */
	static void chase(ClientGameTestContext context, TestServerContext server) {
		server.waitFor(s -> Chase.step(arena(s)) == Step.READY, 400);
		context.waitTicks(3);
		server.runOnServer(s -> Chase.hurry(arena(s), 1));
		server.waitFor(s -> Chase.step(arena(s)) == Step.CHASE, 100);
	}

	/** Everyone out, and the client's own things back on them with nothing of the game's. */
	private void close(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(s -> {
			if (arena(s) != null) Arenas.end(s, arena(s), "the test is done with it");
		});
		server.waitFor(s -> connection.getServerPlayer().level() == s.overworld(), 400);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(me.getInventory().getItem(3).is(Items.DIAMOND) && me.getInventory().getItem(3).getCount() == 7, "what was carried in did not come back: " + me.getInventory().getItem(3));
			check(me.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET), "the helmet worn in did not come back: " + me.getItemBySlot(EquipmentSlot.HEAD));
			check(me.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "went home in " + me.getItemBySlot(EquipmentSlot.CHEST));
			for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.WAYPOINT_TRANSMIT_RANGE)) {
				check(me.getAttribute(attribute).getModifiers().stream().noneMatch(modifier -> modifier.id().getPath().startsWith("chase")), "went home still changed: " + attribute);
			}
			for (ServerPlayer player : List.copyOf(s.getPlayerList().getPlayers())) if (player != me) leave(player);
		});
		context.waitTicks(10);
	}

	static ServerPlayer join(MinecraftServer server, String name) {
		return connect(server, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
	}

	/** Joined to the server's list as a login does it: what was saved of them read back, in the level they left from. */
	private static ServerPlayer connect(MinecraftServer server, GameProfile profile) {
		var saved = server.getPlayerList().loadPlayerData(new NameAndId(profile))
			.map(tag -> TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
		ServerLevel level = saved.flatMap(input -> input.read(ServerPlayer.SavedPosition.MAP_CODEC))
			.flatMap(ServerPlayer.SavedPosition::dimension).map(server::getLevel).orElse(server.overworld());
		ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
		saved.ifPresent(player::load);
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
		return player;
	}

	static void leave(ServerPlayer player) {
		if (player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == null) return;
		player.connection.onDisconnect(new DisconnectionDetails(Component.literal("gone")));
	}

	private ServerPlayer back(MinecraftServer server, ServerPlayer gone) {
		ServerPlayer player = connect(server, gone.getGameProfile());
		joined.replaceAll(one -> one == gone ? player : one);
		return player;
	}

	static void enter(MinecraftServer server, ServerPlayer player) {
		arena(server).invited.add(player.getUUID());
		Travel.join(player, arena(server));
	}

	private static List<ServerPlayer> everyone(MinecraftServer server) {
		return arena(server).inside().stream().map(member -> server.getPlayerList().getPlayer(member.id)).filter(java.util.Objects::nonNull).toList();
	}

	static List<ServerPlayer> all(MinecraftServer server, Role role) {
		return everyone(server).stream().filter(player -> role(server, player) == role).toList();
	}

	private static int count(MinecraftServer server, Role role) {
		return all(server, role).size();
	}

	private static ServerPlayer only(MinecraftServer server, Role role) {
		List<ServerPlayer> found = all(server, role);
		check(found.size() == 1, found.size() + " are " + role + ", not one");
		return found.get(0);
	}

	private static Role role(MinecraftServer server, ServerPlayer player) {
		return Chase.role(arena(server), player.getUUID());
	}

	private static int points(MinecraftServer server, ServerPlayer player) {
		return arena(server).member(player.getUUID()).points;
	}

	/** Half doors on the arena's ground, a village's houses told from a field. */
	private static int doors(ServerLevel level, Arena arena) {
		var ground = arena.footprint();
		int doors = 0;
		for (int x = ground.minX(); x < ground.maxX(); x++) for (int z = ground.minZ(); z < ground.maxZ(); z++) for (int y = arena.surfaceY - 24; y < arena.lobbyY; y++) {
			if (level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.DOORS)) doors++;
		}
		return doors;
	}

	/** The others stood where the client sees them, with nothing between, wearing what they have on. */
	private void inFront(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		Vec3 at = server.computeOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			for (int turn = 0; turn < 32; turn++) {
				Vec3 ahead = new Vec3(Math.cos(turn * Math.PI / 16), 0, Math.sin(turn * Math.PI / 16));
				Vec3 aside = new Vec3(-ahead.z, 0, ahead.x);
				boolean clear = true;
				for (int step = 1; step <= 6; step++) for (int side = -2; side <= 2; side++) for (int up = 0; up < 3; up++) {
					clear &= me.level().getBlockState(BlockPos.containing(me.position().add(ahead.scale(step)).add(aside.scale(side)).add(0, up, 0))).isAir();
				}
				if (!clear) continue;
				Vec3 middle = me.position().add(ahead.scale(4.5));
				for (int i = 0; i < joined.size(); i++) {
					ServerPlayer other = joined.get(i);
					Vec3 spot = middle.add(aside.scale(i == 0 ? -1.1 : 1.1));
					other.teleportTo(me.level(), spot.x, spot.y, spot.z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(ahead.x, -ahead.z)), 0, true);
					other.doTick();
				}
				return middle.add(0, 1.2, 0);
			}
			return me.position().add(4, 1.2, 0);
		});
		context.waitTicks(10);
		Tables.look(context, server, connection, server.computeOnServer(s -> connection.getServerPlayer().position()), at);
	}

	/** The ground is a different hill each time: nothing of it in a player's way. */
	private static void clear(ServerPlayer player) {
		for (int x = -5; x <= 5; x++) for (int y = 0; y <= 2; y++) for (int z = -5; z <= 5; z++) {
			player.level().setBlockAndUpdate(player.blockPosition().offset(x, y, z), Blocks.AIR.defaultBlockState());
		}
	}

	private static void beside(ServerPlayer me, ServerPlayer other) {
		clear(me);
		other.teleportTo(me.getX() + 2, me.getY(), me.getZ());
	}

	/** The client turned to look them in the chest, until they are what it would hit. */
	private static void face(ClientGameTestContext context, TestServerContext server, TestServerConnection connection, ServerPlayer other) {
		Vec3 from = server.computeOnServer(s -> connection.getServerPlayer().position());
		Vec3 at = server.computeOnServer(s -> other.position().add(0, 1.2, 0));
		Tables.look(context, server, connection, from, at);
		int id = other.getId();
		context.waitFor(client -> client.hitResult instanceof EntityHitResult hit && hit.getEntity().getId() == id, 200);
	}
}
