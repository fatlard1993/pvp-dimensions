package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.Properties;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Chase;
import justfatlard.pvp_dimensions.arena.Chase.Role;
import justfatlard.pvp_dimensions.arena.Chase.Step;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Whoever is it, in red and quicker, goes in the middle of a turn: by /pvp leave, and by logging out
 * and coming back once the arena has ended. Nothing of the game's goes home with them, what is theirs
 * is home once, and the others play on with somebody it.
 */
public final class TagLeavers implements FabricClientGameTest {
	private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(onFreePort())) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				server.runOnServer(s -> {
					ServerPlayer me = connection.getServerPlayer();
					me.setGameMode(GameType.SURVIVAL);
					me.getInventory().clearContent();
					me.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 7));
					me.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
					me.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
				});
				itInRed(context, server, connection);
				context.runOnClient(client -> client.player.connection.sendCommand("pvp leave"));
				server.waitFor(s -> connection.getServerPlayer().level() == s.overworld(), 200);
				context.waitTicks(20);
				home(context, server, connection, "by /pvp leave");
				playedOn(server, "/pvp leave");
				end(context, server);

				itInRed(context, server, connection);
			}
			context.waitTicks(20);
			server.runOnServer(s -> check(s.getPlayerList().getPlayerCount() == 3, "the leaver is still on the server"));
			playedOn(server, "logging out");
			end(context, server);
			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				context.waitTicks(20);
				home(context, server, connection, "after logging out");
			}
		}
		System.out.println("[pvp-dimensions test] PASSED TagLeavers");
	}

	/** A turn of plain tag with three others, the client the one who is it. */
	private static void itInRed(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection) {
		server.runOnServer(s -> {
			Preset preset = Kinds.TAG.make();
			preset.tagStyle = Preset.TagStyle.PLAIN;
			check(Arenas.start(s, connection.getServerPlayer(), "leavers", preset,
				new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
					throw new AssertionError("the arena would not start: " + complaint);
				}) != null, "no arena");
		});
		server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LOBBY
			&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
		server.runOnServer(s -> {
			for (String name : List.of("Ann", "Ben", "Cat")) ChasePlays.enter(s, ChasePlays.join(s, name));
			Arenas.goLive(s, arena(s));
		});
		ChasePlays.chase(context, server);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			if (Chase.role(arena(s), me.getUUID()) != Role.IT) Chase.hit(ChasePlays.all(s, Role.IT).get(0), me);
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(Chase.step(arena(s)) == Step.CHASE && Chase.role(arena(s), me.getUUID()) == Role.IT, "the client is not it in the middle of a turn");
			check(me.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE), "whoever is it is not in red");
			check(me.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0.105, "whoever is it is no quicker");
			check(me.getInventory().countItem(Items.DIAMOND) == 0, "their own things came in with them");
		});
	}

	private static void playedOn(TestDedicatedServerContext server, String how) {
		server.runOnServer(s -> {
			check(arena(s) != null && Chase.step(arena(s)) == Step.CHASE, how + " stopped the turn for the rest");
			check(ChasePlays.all(s, Role.IT).size() == 1 && ChasePlays.all(s, Role.FREE).size() == 2,
				"after " + how + " " + ChasePlays.all(s, Role.IT).size() + " are it and " + ChasePlays.all(s, Role.FREE).size() + " free, not one and two");
		});
	}

	/** The arena over and gone, and the three others off the server. */
	private static void end(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> Arenas.end(s, arena(s), "the test is done with it"));
		server.waitFor(s -> arena(s) == null, 1200);
		server.runOnServer(s -> {
			for (ServerPlayer player : List.copyOf(s.getPlayerList().getPlayers())) {
				if (List.of("Ann", "Ben", "Cat").contains(player.getScoreboardName())) ChasePlays.leave(player);
			}
		});
		context.waitTicks(10);
	}

	private static void home(ClientGameTestContext context, TestDedicatedServerContext server, TestDedicatedServerConnection connection, String how) {
		server.runOnServer(s -> {
			ServerPlayer me = connection.getServerPlayer();
			check(me.level() == s.overworld() && Visit.of(me) == null, how + ": not home, but in " + me.level().dimension());
			for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.WAYPOINT_TRANSMIT_RANGE)) {
				check(me.getAttribute(attribute).getModifiers().stream().noneMatch(modifier -> modifier.id().getPath().startsWith("chase")),
					how + ": went home still changed, " + attribute.getRegisteredName() + " " + me.getAttributeValue(attribute));
			}
			check(me.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && me.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),
				how + ": not in their own armour but " + WORN.stream().map(slot -> me.getItemBySlot(slot).toString()).toList());
			check(me.getInventory().getItem(3).is(Items.DIAMOND), how + ": the diamonds are not back in their slot");
			for (Item red : List.of(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS)) {
				check(held(me, red) == 0, how + ": went home with " + red);
			}
			check(held(me, Items.DIAMOND) == 7 && held(me, Items.IRON_HELMET) == 1 && held(me, Items.IRON_CHESTPLATE) == 1,
				how + ": not home once each: " + held(me, Items.DIAMOND) + " diamonds, " + held(me, Items.IRON_HELMET) + " helmets, " + held(me, Items.IRON_CHESTPLATE) + " chestplates");
			check(me.level().getEntitiesOfClass(ItemEntity.class, me.getBoundingBox().inflate(32)).isEmpty(), how + ": things were dropped at the door");
		});
		double pace = context.computeOnClient(client -> client.player.getAttributeValue(Attributes.MOVEMENT_SPEED));
		check(Math.abs(pace - 0.1) < 0.001, how + ": the client still walks at " + pace);
	}

	/** How many of a thing are on them, worn or carried, on the pointer or in the grid. */
	private static int held(ServerPlayer player, Item item) {
		int count = player.inventoryMenu.getCarried().is(item) ? player.inventoryMenu.getCarried().getCount() : 0;
		count += player.inventoryMenu.getCraftSlots().countItem(item);
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.is(item)) count += stack.getCount();
		}
		return count;
	}

	/** Its own port, so a server already on this machine is no clash. */
	private static Properties onFreePort() {
		try (ServerSocket socket = new ServerSocket(0)) {
			Properties properties = new Properties();
			properties.setProperty("server-port", String.valueOf(socket.getLocalPort()));
			return properties;
		} catch (IOException e) {
			throw new AssertionError("no free port", e);
		}
	}
}
