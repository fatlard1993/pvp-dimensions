package justfatlard.pvp_dimensions.gametest;

import java.lang.reflect.Method;
import java.util.List;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Mobs;
import justfatlard.pvp_dimensions.preset.MobKinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Frostbite;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The frostbite is offered in the editor, grown and as a baby, and an arena can spawn both.
 *
 * <p>The editor only offers the kinds it lists, so a mob the game added and the list never named is
 * one nobody can put in an arena: 26.4's frostbite, the cold zombie, was missing beside every other
 * zombie and its baby.
 */
public final class FrostbitesCome implements FabricClientGameTest {

	private static final String BABY = "pvp-dimensions-justfatlard:baby_frostbite";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		context.runOnClient(client -> {
			List<String> offered = MobKinds.of(Preset.World.OVERWORLD);
			check(offered.contains("minecraft:frostbite"), "the editor does not offer the frostbite");
			check(offered.contains(BABY), "the editor does not offer a baby frostbite");
			check(MobKinds.variant(BABY) != null && MobKinds.variant(BABY).baby(), "the baby frostbite is not a baby");
			check(MobKinds.egg("minecraft:frostbite").equals("minecraft:frostbite_spawn_egg"), "the frostbite has no picture of its own");
		});

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(s -> {
				ServerPlayer player = s.getPlayerList().getPlayers().get(0);
				ServerLevel level = player.level();
				Vec3 spot = player.position().add(3, 0, 0);
				try {
					Method spawnAt = Mobs.class.getDeclaredMethod("spawnAt", ServerLevel.class, String.class, Vec3.class, boolean.class, ServerPlayer.class);
					spawnAt.setAccessible(true);
					spawnAt.invoke(null, level, "minecraft:frostbite", spot, true, null);
					spawnAt.invoke(null, level, BABY, spot, true, null);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("could not spawn an arena mob", e);
				}
				List<Frostbite> come = level.getEntitiesOfClass(Frostbite.class, new AABB(spot, spot).inflate(4),
					f -> f.entityTags().contains(Mobs.OURS));
				check(come.stream().filter(f -> !f.isBaby()).count() == 1, "no grown frostbite came: " + come.size() + " in all");
				check(come.stream().filter(Frostbite::isBaby).count() == 1, "no baby frostbite came: " + come.size() + " in all");
			});
		}
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
