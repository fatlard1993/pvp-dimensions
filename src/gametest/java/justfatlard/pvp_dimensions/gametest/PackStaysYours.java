package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Horde;
import justfatlard.pvp_dimensions.arena.ModeChanges;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * Where inventories pass freely, what a player brought in is still theirs after a respawn's kit, a
 * game mode change's, and rising with the horde, and the horde's things alone are taken back. Where
 * they are kept apart, a respawn's kit still starts from an empty pack.
 */
public final class PackStaysYours implements FabricClientGameTest {
	private final StringBuilder wrong = new StringBuilder();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.SURVIVAL);
				bring(player);
			});
			Tables.start(server, connection, Kinds.DEATHMATCH, preset -> {
				preset.pvp = false;
				preset.shape = Preset.Shape.FLAT;
				preset.size = 2;
				preset.traversal = Preset.Traversal.FREE;
				preset.modeChanges.add(new Preset.ModeChange());
			});
			server.waitFor(s -> connection.getServerPlayer().level().dimension().equals(Tables.arena(s).dimension)
				&& Tables.arena(s).phase == Arena.Phase.LIVE, 1200);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Tables.arena(s);
				Arena.Member member = arena.member(player.getUUID());
				kept(player, "coming in");

				Travel.equip(player, arena, false);
				kept(player, "a respawn");
				bring(player);

				arena.modesChanged = 0;
				ModeChanges.tick(s, arena, arena.liveAt + 60 * 60_000L);
				check(arena.modesChanged == 1, "the game mode did not change: the scene is wrong");
				kept(player, "a game mode change");
				bring(player);

				Horde.rise(player, arena, member);
				check(player.getItemBySlot(EquipmentSlot.HEAD).is(Items.ZOMBIE_HEAD), "a zombie has no zombie's head on: " + player.getItemBySlot(EquipmentSlot.HEAD));
				kept(player, "rising with the horde");
				Horde.rise(player, arena, member);
				kept(player, "rising again");
				Horde.leave(player);
				kept(player, "leaving the horde");
				if (player.getInventory().countItem(Items.ZOMBIE_HEAD) != 0) wrong.append("the horde's head was kept; ");

				member.zombie = false;
				arena.preset.traversal = Preset.Traversal.ISOLATED;
				Travel.equip(player, arena, false);
				if (player.getInventory().countItem(Items.DIAMOND_PICKAXE) != 0) wrong.append("kept apart, a respawn's kit went on top of a full pack; ");
				check(wrong.isEmpty(), wrong.toString());
			});
		}
		System.out.println("[pvp-dimensions test] PASSED PackStaysYours");
	}

	private static void bring(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		inventory.clearContent();
		inventory.setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
		inventory.setItem(20, new ItemStack(Items.EMERALD, 7));
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
	}

	private void kept(ServerPlayer player, String after) {
		Inventory inventory = player.getInventory();
		int pickaxes = inventory.countItem(Items.DIAMOND_PICKAXE), emeralds = inventory.countItem(Items.EMERALD), helmets = inventory.countItem(Items.DIAMOND_HELMET);
		if (pickaxes != 1 || emeralds != 7 || helmets != 1) {
			wrong.append("after ").append(after).append(" the player has ").append(pickaxes).append(" of 1 pickaxe, ").append(emeralds).append(" of 7 emeralds and ").append(helmets).append(" of 1 helmet; ");
		}
	}
}
