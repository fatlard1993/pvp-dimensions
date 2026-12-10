package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.Leaving;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/**
 * Another mod taking a player out of an arena ({@link Leaving#takeOut}) is the whole of
 * {@code /pvp leave}, even from an arena with no leave command: their own things back in their
 * own slots, the arena's kit gone, their game mode back, set down where they stood before they
 * went in, and the game counting them out. A {@code /tp} out of such an arena is refused, not offered as leaving.
 */
public final class TakenOut implements FabricClientGameTest {
	private static final double HOME_X = 12.5, HOME_Z = -7.5;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			double[] homeY = new double[1];
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.SURVIVAL);
				int y = s.overworld().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 12, -8);
				homeY[0] = y;
				player.teleportTo(s.overworld(), HOME_X, y, HOME_Z, Set.<Relative>of(), 0, 0, true);
				Inventory inventory = player.getInventory();
				inventory.clearContent();
				inventory.setItem(3, new ItemStack(Items.DIAMOND_PICKAXE));
				inventory.setItem(12, new ItemStack(Items.EMERALD, 7));
			});

			// No leave command and no exit portal: only something outranking the game gets anyone out.
			Tables.start(server, connection, Kinds.DEATHMATCH, preset -> {
				preset.pvp = false;
				preset.shape = Preset.Shape.FLAT;
				preset.size = 2;
				preset.traversal = Preset.Traversal.ISOLATED;
				preset.exitCommand = false;
				preset.exitPortal = false;
			});
			server.waitFor(s -> connection.getServerPlayer().level().dimension().equals(Tables.arena(s).dimension), 600);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				check(Leaving.inArena(player), "the player is not in the arena");
				check(player.getInventory().countItem(Items.DIAMOND_PICKAXE) == 0, "the player's own things came into the arena");
				// With no way out by choice, a /tp out is refused outright: no offer to leave, nobody moved.
				// (Not as an admin, who may always leave.)
				s.getPlayerList().deop(new net.minecraft.server.players.NameAndId(player.getGameProfile()));
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "execute in minecraft:overworld run tp "
					+ player.getGameProfile().name() + " " + HOME_X + " 100 " + HOME_Z);
				check(Leaving.inArena(player) && player.level().dimension().equals(Tables.arena(s).dimension), "/tp took the player out of the arena");
				check(justfatlard.pandorical.realm.LeaveOffers.pending(player) == null, "/tp offered leaving an arena with no way out by choice");
			});
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.setGameMode(GameType.ADVENTURE);
			});

			String[] arenaId = new String[1];
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Tables.arena(s);
				arenaId[0] = arena.id;
				check(Leaving.takeOut(player), "takeOut said the player was not taken out");
				check(!Leaving.inArena(player) && Visit.of(player) == null, "the visit is still open");
				check(player.level().dimension().equals(Level.OVERWORLD), "not back in the overworld but in " + player.level().dimension());
				check(Math.abs(player.getX() - HOME_X) < 1.5 && Math.abs(player.getZ() - HOME_Z) < 1.5,
					"not set down where they stood before: " + player.position());
				Inventory inventory = player.getInventory();
				check(inventory.getItem(3).is(Items.DIAMOND_PICKAXE), "the pickaxe is not back in its slot: " + inventory.getItem(3));
				check(inventory.getItem(12).is(Items.EMERALD) && inventory.getItem(12).getCount() == 7,
					"the emeralds are not back in their slot: " + inventory.getItem(12));
				int stacks = 0;
				for (int slot = 0; slot < inventory.getContainerSize(); slot++) if (!inventory.getItem(slot).isEmpty()) stacks++;
				check(stacks == 2, "the arena's kit came out with them: " + stacks + " stacks");
				check(player.gameMode() == GameType.SURVIVAL, "game mode not handed back: " + player.gameMode());
				Arena.Member member = arena.member(player.getUUID());
				check(member == null || !member.inside, "the game still counts them inside");
				check(!Leaving.takeOut(player), "taken out twice");
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				check(player.level().dimension().equals(Level.OVERWORLD) && Visit.of(player) == null, "pulled back into the arena");
				check(player.getInventory().getItem(3).is(Items.DIAMOND_PICKAXE), "their things went again");
			});
		}
	}
}
