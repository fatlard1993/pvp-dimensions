package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.util.List;
import java.util.Map;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.onboarding.Demo;
import justfatlard.pvp_dimensions.onboarding.Demos;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/**
 * With npcd installed, a demo's player is met by its guide: an NPC a few steps ahead, named for the demo,
 * the explanation on the dialog screen, and the kit not in their pockets until they take it there. Clicked
 * again, the guide speaks again; leaving, it goes. Skipped where npcd is not installed, as it is not in
 * this mod's own test runs.
 */
public final class GuideMeets implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded("npcd-justfatlard")) {
			System.out.println("[pvp-dimensions test] GuideMeets skipped: npcd is not installed");
			return;
		}
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				player.getInventory().clearContent();
				Demos.play(player, PvpDimensions.MOD_ID);
			});
			server.waitFor(s -> Visit.of(connection.getServerPlayer()) != null, 2400);
			server.waitFor(s -> guide(connection.getServerPlayer()) != null && dialogOpen(connection.getServerPlayer()), 100);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Arenas.of(player);
				Demo demo = Demos.get(PvpDimensions.MOD_ID);
				check(arena != null, "the player is not in the demo");
				Entity guide = guide(player);
				check(guide != null, "no guide met the player");
				check(guide.getName().getString().equals(demo.guide().name()), "the guide is called " + guide.getName().getString());
				check(demo.guide().disguise() != null, "this demo's guide has no disguise to test");
				var disguise = justfatlard.pandorical.api.PandoricalApi.disguises().get((net.minecraft.world.entity.LivingEntity) guide);
				check(disguise != null && net.minecraft.world.entity.EntityType.getKey(disguise).toString().equals(demo.guide().disguise()),
					"the guide is disguised as " + disguise + ", not " + demo.guide().disguise());
				check(dialogOpen(player), "the guide said nothing on the dialog screen");
				check(player.getInventory().isEmpty(), "the kit came with the player instead of from the guide");
				check(!arena.preset.entryKit.isEmpty(), "this demo has no kit to hand over");
				press(player, "answer:0");
			});
			// With Player Trade the kit is shown on its trade screen first: nothing until it is accepted there.
			if (FabricLoader.getInstance().isModLoaded("player-trade")) {
				server.waitFor(s -> {
					String open = PandoricalApi.screensImpl().openScreenId(connection.getServerPlayer().getUUID());
					// Trade screens are given random ids: the dialog gone and another screen up is the trade screen.
					return open != null && !open.startsWith("pandorical_dialog:");
				}, 40);
				server.runOnServer(s -> {
					ServerPlayer player = connection.getServerPlayer();
					check(player.getInventory().isEmpty(), "the kit came before it was accepted on the trade screen");
					press(player, "accept_btn");
				});
				System.out.println("[pvp-dimensions test] the kit was shown on the trade screen and accepted there");
			}
			server.waitFor(s -> !connection.getServerPlayer().getInventory().isEmpty(), 40);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				Arena arena = Arenas.of(player);
				ItemStack first = arena.preset.entryKit.stacks().stream().filter(stack -> !stack.isEmpty()).findFirst().orElseThrow();
				check(player.getInventory().countItem(first.getItem()) > 0, "taking the kit did not give "
					+ BuiltInRegistries.ITEM.getKey(first.getItem()));
				check(!dialogOpen(player), "the dialog stayed open after the kit was taken");
				UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, guide(player), null);
				check(dialogOpen(player), "clicking the guide again opened no dialog");
				System.out.println("[pvp-dimensions test] the guide met the player, handed the kit over on the dialog, and spoke again when clicked");
				Travel.goHome(player, arena, Travel.Why.COMMAND);
			});
			server.waitFor(s -> Arenas.demos(s).isEmpty(), 200);
			server.runOnServer(s -> check(npcs(s).isEmpty(), "the guide stayed after its player left: " + npcs(s)));
		}
		System.out.println("[pvp-dimensions test] PASSED GuideMeets");
	}

	private static Entity guide(ServerPlayer player) {
		return player.level().getEntities((Entity) null, player.getBoundingBox().inflate(6), Entity::isAlive).stream()
			.filter(entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("npcd-justfatlard"))
			.findFirst().orElse(null);
	}

	private static List<String> npcs(net.minecraft.server.MinecraftServer server) {
		try {
			Object loaded = Class.forName("justfatlard.npcd.Npcd").getMethod("loaded").invoke(null);
			return ((java.util.Collection<?>) loaded).stream().map(Object::toString).toList();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean dialogOpen(ServerPlayer player) {
		String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		return screen != null && screen.startsWith("pandorical_dialog:");
	}

	private static void press(ServerPlayer player, String component) {
		String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", Map.of()));
	}
}
