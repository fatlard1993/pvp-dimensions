package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.Set;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/**
 * An arena that keeps inventories apart puts aside everything a player carries, not only the pack:
 * what is on the pointer, what is in the little crafting grid, and another mod's added slot (a stand-in
 * for Map Plus Plus's map) go aside at the door, as do the effects running, none of it comes into the
 * arena, and all of it comes home at the way out. A {@code /tp} out of the arena offers leaving, the visit and the player staying put until they choose.
 */
public final class PackAside implements FabricClientGameTest {
	private static final double HOME_X = 12.5, HOME_Z = -7.5;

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
				int y = s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 12, -8);
				player.teleportTo(s.overworld(), HOME_X, y, HOME_Z, Set.<Relative>of(), 0, 0, true);
				Inventory inventory = player.getInventory();
				inventory.clearContent();
				inventory.setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
				player.inventoryMenu.setCarried(new ItemStack(Items.GOLD_INGOT, 5));
				player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.OAK_PLANKS, 3));
				PandoricalApi.playerInventory().setSlot(player, TestRealms.POCKET, 0, new ItemStack(Items.COMPASS));
				player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * 60 * 10));
			});

			Tables.start(server, connection, Kinds.DEATHMATCH, preset -> {
				preset.pvp = false;
				preset.shape = Preset.Shape.FLAT;
				preset.size = 2;
				preset.traversal = Preset.Traversal.ISOLATED;
			});
			server.waitFor(s -> connection.getServerPlayer().level().dimension().equals(Tables.arena(s).dimension), 600);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				check(Visit.of(player) != null, "the player is not in the arena");
				check(player.inventoryMenu.getCarried().isEmpty(), "what was on the pointer came into the arena: " + player.inventoryMenu.getCarried());
				check(player.inventoryMenu.getCraftSlots().isEmpty(), "the crafting grid came into the arena");
				check(PandoricalApi.playerInventory().getSlot(player, TestRealms.POCKET, 0).isEmpty(), "the added slot came into the arena");
				check(player.getInventory().countItem(Items.GOLD_INGOT) == 0 && player.getInventory().countItem(Items.OAK_PLANKS) == 0
					&& player.getInventory().countItem(Items.DIAMOND_PICKAXE) == 0, "the player's own things came into the arena");
				check(!player.hasEffect(MobEffects.NIGHT_VISION), "the player's night vision came into the arena");

				// A teleport out is offered as leaving, this arena having a leave command: asked, not moved.
				String name = player.getGameProfile().name();
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),
					"execute in minecraft:overworld run tp " + name + " " + HOME_X + " 100 " + HOME_Z);
				check(player.level().dimension().equals(Tables.arena(s).dimension), "/tp took the player out of the arena");
				check(Visit.of(player) != null, "/tp ended the visit");
				check(justfatlard.pandorical.realm.LeaveOffers.pending(player) != null, "/tp out of an arena that may be left did not offer leaving");
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				check(player.level().dimension().equals(Tables.arena(s).dimension) && Visit.of(player) != null,
					"a moment after the /tp the player is out after all");
				s.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pvp leave");
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) == null
				&& connection.getServerPlayer().level().dimension().equals(Level.OVERWORLD), 200);
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Inventory inventory = player.getInventory();
				check(inventory.getItem(3).is(Items.DIAMOND_PICKAXE), "the pickaxe is not back in its slot: " + inventory.getItem(3));
				check(inventory.countItem(Items.GOLD_INGOT) == 5, "what was on the pointer did not come home: " + inventory.countItem(Items.GOLD_INGOT));
				check(inventory.countItem(Items.OAK_PLANKS) == 3, "what was in the crafting grid did not come home: " + inventory.countItem(Items.OAK_PLANKS));
				ItemStack pocket = PandoricalApi.playerInventory().getSlot(player, TestRealms.POCKET, 0);
				check(pocket.is(Items.COMPASS), "the added slot's compass is not back in its slot: " + pocket);
				check(player.hasEffect(MobEffects.NIGHT_VISION), "the night vision running at the door did not come home");
			});
		}
	}
}
