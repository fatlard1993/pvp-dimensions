package justfatlard.pvp_dimensions.gametest;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * A snowball in a hits game lands and does nothing else.
 *
 * <p>26.4 put the snowball in {@code #knocks_back_players_even_with_zero_damage}: a harmless hit
 * that still pushes a player and gives them a moment of invulnerability. A snowball fight is built
 * on a snowball doing nothing, over the void, so there it is stopped short. With the arena's
 * fighting off the game refuses it already; in a fight that is played for kills, the push is the
 * game's own and left alone. All three are thrown here, the last because a test that never saw a
 * snowball push anybody would pass whether or not the push was being stopped.
 */
public final class SnowballsOnlyLand implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			server.runOnServer(s -> {
				Preset preset = Kinds.DEATHMATCH.make();
				preset.waitingRoom = false;
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "snowball-test", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);

			// Played for kills, fighting on: the game's own push.
			check(throwAt(context, server, connection, Preset.Goal.KILLS, true), "a snowball pushed nobody in a deathmatch, so nothing here can tell a push from none");
			// A snowball fight, fighting on: the landing only.
			check(!throwAt(context, server, connection, Preset.Goal.HITS, true), "a snowball pushed a player in a snowball fight");
			// A snowball fight, fighting off: the landing only.
			check(!throwAt(context, server, connection, Preset.Goal.HITS, false), "a snowball pushed a player in a snowball fight with fighting off");
		}
	}

	/** Throws a snowball at the player from a stranger's hand; whether it landed as a hit, which is what pushes. */
	private static boolean throwAt(ClientGameTestContext context, TestServerContext server, TestServerConnection connection,
			Preset.Goal goal, boolean pvp) {
		server.runOnServer(s -> {
			Arena arena = arena(s);
			arena.preset.goal = goal;
			arena.preset.hitKind = Preset.HitKind.THROWN;
			arena.preset.pvp = pvp;
			ServerPlayer player = connection.getServerPlayer();
			player.setGameMode(GameType.SURVIVAL);
			player.setHealth(player.getMaxHealth());
			player.setDeltaMovement(Vec3.ZERO);
		});
		// Long enough for the last throw's cooldown to wear off.
		context.waitTicks(25);
		int[] most = {0};
		server.runOnServer(s -> {
			ServerPlayer player = connection.getServerPlayer();
			check(player.hurtTime == 0, "still reeling from the last throw");
			ServerLevel level = player.level();
			FakePlayer thrower = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "Thrower"));
			Vec3 from = player.getEyePosition().add(-2, -0.4, 0);
			Snowball ball = new Snowball(level, from.x, from.y, from.z, new ItemStack(Items.SNOWBALL));
			ball.setOwner(thrower);
			ball.setDeltaMovement(1.0, 0, 0);
			level.addFreshEntity(ball);
		});
		for (int t = 0; t < 10; t++) {
			context.waitTick();
			server.runOnServer(s -> most[0] = Math.max(most[0], connection.getServerPlayer().hurtTime));
		}
		return most[0] > 0;
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.get(0);
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
