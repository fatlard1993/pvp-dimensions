package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Loadouts;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Whoever comes into a fight with loadouts is left looking at the choice, however they came in, and is
 * asked again if it is lost or put away; and a first pick is handed over whenever it is made.
 */
public final class EveryonePicks implements FabricClientGameTest {
	private static final String CHOICE = "Pick a loadout";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			start(server, connection, true, true);
			choosing(context, "in the waiting room");
			// Put away with no pick, the start of the fight asks again.
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
			context.waitFor(c -> c.gui.screen() == null);
			server.runOnServer(s -> check(!member(connection).picked, "putting the choice away counts as making it"));
			server.runOnServer(s -> Arenas.goLive(s, arena(s)));
			choosing(context, "as the fight starts");
			holds(server, connection, Items.OAK_SAPLING);
			// Near the end of the fifteen seconds, a kit can still be swapped.
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.getInventory().clearContent();
				Loadouts.equip(player, arena(s), member(connection), true);
				check(Ago.by(13_000, Loadouts.class, "handed", player.getUUID()), "no kit was handed over");
				check(Loadouts.fresh(player), "a kit handed over thirteen seconds ago can't be swapped");
			});
			// Late: past the moments when a change of mind swaps the kit.
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
			later(context, server, connection);
			server.runOnServer(s -> Loadouts.pick(connection.getServerPlayer(), arena(s), member(connection), 1));
			holds(server, connection, Items.IRON_SWORD);
			// The pick is made, so a second thought this late is refused, and said to be: nobody comes back with a kit here.
			later(context, server, connection);
			server.runOnServer(s -> Loadouts.pick(connection.getServerPlayer(), arena(s), member(connection), 2));
			holds(server, connection, Items.IRON_SWORD);
			server.runOnServer(s -> check(member(connection).loadout == 1, "a pick that can never be handed over is kept as theirs"));
			over(context, server);

			start(server, connection, false, false);
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE, 2400);
			server.runOnServer(s -> Travel.join(connection.getServerPlayer(), arena(s)));
			choosing(context, "late, into the fight");
			context.takeScreenshot("pick-before");
			// Dropped and back again before picking.
			context.runOnClient(c -> c.gui.setScreen(null));
			server.runOnServer(s -> Travel.loggedIn(connection.getServerPlayer()));
			choosing(context, "back after dropping out");
			// Lost to something else on their client, which tells the server nothing: walking about gives it away.
			context.runOnClient(c -> c.gui.setScreen(null));
			context.waitTicks(60);
			check(!context.computeOnClient(EveryonePicks::shown), "the choice comes back to somebody standing still");
			// Sneaking as they go: One chunk's edge is near, and nobody sneaks off one.
			context.getInput().holdKey(options -> options.keyShift);
			context.getInput().holdKey(options -> options.keyUp);
			context.waitFor(EveryonePicks::shown, 100);
			context.getInput().releaseKey(options -> options.keyUp);
			server.runOnServer(s -> Loadouts.pick(connection.getServerPlayer(), arena(s), member(connection), 2));
			holds(server, connection, Items.BONE);
			server.runOnServer(s -> Loadouts.offer(connection.getServerPlayer(), arena(s)));
			context.waitTicks(20);
			context.takeScreenshot("pick-after");
			context.runOnClient(c -> c.gui.setScreen(null));
			context.getInput().holdKey(options -> options.keyShift);
			context.getInput().holdKey(options -> options.keyUp);
			context.waitTicks(80);
			context.getInput().releaseKey(options -> options.keyUp);
			context.getInput().releaseKey(options -> options.keyShift);
			server.runOnServer(s -> check(connection.getServerPlayer().isAlive(), "they died walking about, so nothing after this means anything"));
			check(!context.computeOnClient(EveryonePicks::shown), "somebody who has picked is asked again");
			over(context, server);

			for (boolean seeThrough : new boolean[] {false, true}) {
				server.runOnServer(s -> justfatlard.pandorical.portal.ImmersivePortals.choose(s, seeThrough));
				// Clear, level ground of its own for each frame, wherever the last part left them.
				server.runOnServer(s -> connection.getServerPlayer().teleportTo(s.overworld(), seeThrough ? 80.5 : 40.5, -60, 0.5, java.util.Set.of(), 0, 0, true));
				connection.waitForChunksRender();
				net.minecraft.core.BlockPos by = server.computeOnServer(s -> connection.getServerPlayer().blockPosition());
				server.runCommand("fill %d %d %d %d %d %d obsidian".formatted(by.getX() - 1, by.getY() - 1, by.getZ() + 4, by.getX() + 2, by.getY() + 3, by.getZ() + 4));
				server.runCommand("fill %d %d %d %d %d %d air".formatted(by.getX(), by.getY(), by.getZ() + 4, by.getX() + 1, by.getY() + 2, by.getZ() + 4));
				start(server, connection, false, false, true);
				server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE, 2400);
				net.minecraft.core.BlockPos gate = server.computeOnServer(s -> gate(s, connection.getServerPlayer().blockPosition()));
				server.runOnServer(s -> {
					var player = connection.getServerPlayer();
					player.setPortalCooldown(0);
					player.teleportTo(s.overworld(), gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
				});
				server.waitFor(s -> Arenas.of(connection.getServerPlayer()) != null, 600);
				choosing(context, "through the gate, see-through " + seeThrough);
				over(context, server);
			}
			System.out.println("[pvp-dimensions test] PASSED EveryonePicks");
		}
	}

	private static void later(ClientGameTestContext context, TestServerContext server, TestServerConnection connection) {
		server.runOnServer(s -> {
			Ago.by(16_000, Loadouts.class, "handed", connection.getServerPlayer().getUUID());
			check(!Loadouts.fresh(connection.getServerPlayer()), "a kit handed over sixteen seconds ago still swaps");
		});
		context.waitTicks(25);
	}

	private static boolean shown(net.minecraft.client.Minecraft client) {
		return client.gui.screen() != null && client.gui.screen().getTitle().getString().equals(CHOICE);
	}

	/** The choice is in front of them, and stays there. */
	private static void choosing(ClientGameTestContext context, String when) {
		context.waitTicks(80);
		check(context.computeOnClient(EveryonePicks::shown), when + ", the player is not looking at the choice");
	}

	private static void holds(TestServerContext server, TestServerConnection connection, net.minecraft.world.item.Item item) {
		server.runOnServer(s -> {
			var pack = connection.getServerPlayer().getInventory();
			for (var each : List.of(Items.OAK_SAPLING, Items.IRON_SWORD, Items.BONE)) {
				check(pack.contains(new ItemStack(each)) == (each == item), "given " + item + ", they have" + (each == item ? " none" : " " + each));
			}
		});
	}

	private static Arena.Member member(TestServerConnection connection) {
		return Arenas.of(connection.getServerPlayer()).member(connection.getServerPlayer().getUUID());
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}

	private static net.minecraft.core.BlockPos gate(MinecraftServer server, net.minecraft.core.BlockPos near) {
		for (net.minecraft.core.BlockPos at : net.minecraft.core.BlockPos.betweenClosed(near.offset(-8, -4, -8), near.offset(8, 6, 8))) {
			if (justfatlard.pvp_dimensions.arena.Portals.gateAt(server.overworld(), at) != null) return at.immutable();
		}
		throw new AssertionError("no gate was lit");
	}

	private static void start(TestServerContext server, TestServerConnection connection, boolean room, boolean in) {
		start(server, connection, room, in, false);
	}

	private static void start(TestServerContext server, TestServerConnection connection, boolean room, boolean in, boolean lit) {
		server.runOnServer(s -> {
			Preset preset = Kinds.ONE_CHUNK.make();
			preset.waitingRoom = room;
			preset.lateJoin = Preset.LateJoin.ALLOW;
			preset.entryKit = new justfatlard.pvp_dimensions.preset.Kit();
			preset.entryKit.put(0, new ItemStack(Items.OAK_SAPLING));
			for (var item : List.of(Items.IRON_SWORD, Items.BONE)) {
				Preset.Loadout loadout = new Preset.Loadout();
				loadout.name = item.toString();
				loadout.respawn = Preset.RespawnKit.NONE;
				loadout.kit.put(0, new ItemStack(item));
				preset.loadouts.add(loadout);
			}
			Arenas.start(s, connection.getServerPlayer(), "picks", preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), lit, in), complaint -> {
				throw new AssertionError("the arena would not start: " + complaint);
			});
		});
		if (in) server.waitFor(s -> Arenas.of(connection.getServerPlayer()) != null, 2400);
	}

	private static void over(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Arenas.end(s, arena(s), "the test is over"));
		server.waitFor(s -> Arenas.running(s).isEmpty(), 2400);
		context.waitTicks(60);
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.getFirst();
	}
}
