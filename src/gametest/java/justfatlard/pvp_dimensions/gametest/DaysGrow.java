package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Days;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;

/**
 * Days lived through, counted at each dawn: the difficulty growing with them, tougher kinds held
 * back till their day, armour arriving, and a goal of days won at the dawn that ends the last.
 */
public final class DaysGrow implements FabricClientGameTest {
	private static final String CREEPER = "minecraft:creeper";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				Preset preset = Kinds.ONE_CHUNK.make();
				check(preset.difficultyGrows == Preset.Grows.SLOWLY, "one chunk does not grow harder: " + preset.difficultyGrows);
				preset.waitingRoom = false;
				preset.difficultyGrows = Preset.Grows.QUICKLY;
				preset.goal = Preset.Goal.DAYS;
				preset.dayGoal = 9;
				check(Arenas.start(s, connection.getServerPlayer(), "days", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					}) != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);
			server.runOnServer(s -> {
				Arena arena = arena(s);
				check(arena.daysSurvived == 0, "a fresh fight has lived through " + arena.daysSurvived + " days");
				check(Days.withheld(arena, CREEPER), "creepers come on the first day");
				check(!Days.withheld(arena, "minecraft:zombie"), "zombies are held back on the first day");
			});

			// Night, then dawn: one day lived through.
			for (int day = 1; day <= 2; day++) {
				server.runCommand("time set midnight");
				context.waitTicks(30);
				check(server.computeOnServer(s -> arena(s).dark), "midnight is not dark in the arena");
				server.runCommand("time set day");
				context.waitTicks(30);
				int seen = day;
				check(server.computeOnServer(s -> arena(s).daysSurvived) == seen, "after dawn " + day + " the arena counts "
					+ server.computeOnServer(s -> arena(s).daysSurvived) + " days");
			}
			server.runOnServer(s -> {
				Arena arena = arena(s);
				check(!Days.withheld(arena, CREEPER), "creepers are still held back on day three");
				check(Days.withheld(arena, "minecraft:ravager"), "ravagers come on day three");
				Zombie zombie = EntityTypes.ZOMBIE.create(connection.getServerPlayer().level(), EntitySpawnReason.NATURAL);
				Days.toughen(zombie, arena);
				check(zombie.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE), "no leather on day three: " + zombie.getItemBySlot(EquipmentSlot.CHEST));
				check(zombie.getMaxHealth() > 20, "no more health on day three: " + zombie.getMaxHealth());
				// The last dawn ends the fight in a win.
				arena.daysSurvived = arena.preset.dayGoal - 1;
			});
			server.runCommand("time set midnight");
			context.waitTicks(30);
			server.runCommand("time set day");
			context.waitTicks(40);
			server.runOnServer(s -> check(arena(s) == null || arena(s).phase != Arena.Phase.LIVE || arena(s).closesAt > 0, "the last dawn did not end the fight"));
		}
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.getFirst();
	}

	private static void check(boolean ok, String failure) {
		if (!ok) throw new AssertionError(failure);
	}
}
