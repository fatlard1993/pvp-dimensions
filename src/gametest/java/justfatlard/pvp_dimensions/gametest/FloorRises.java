package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import java.util.function.Consumer;

import justfatlard.pvp_dimensions.rules.FloorIsLava;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

/**
 * The floor-is-lava rule, driven a second at a time over a square of open sky with a stone floor
 * and a pillar on it: each rise fills one layer of the open space and nothing solid, the pillar
 * stands through it, and the lava stops where its setting says.
 */
public final class FloorRises implements FabricClientGameTest {
	private static final int WIDTH = 12;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			world.getConnection().waitForChunksRender();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = s.getPlayerList().getPlayers().get(0);
				BlockPos corner = player.blockPosition().offset(20, 40, 0);
				Run run = new Run(level, corner);
				for (int east = 0; east < WIDTH; east++) {
					for (int south = 0; south < WIDTH; south++) level.setBlockAndUpdate(run.at(east, corner.getY() - 1, south), Blocks.STONE.defaultBlockState());
				}
				for (int up = 0; up < 8; up++) level.setBlockAndUpdate(run.at(2, corner.getY() + up, 2), Blocks.STONE.defaultBlockState());

				FloorIsLava rule = new FloorIsLava();
				rule.begin(run);
				int seconds = 0;
				// Ten seconds a rise; six rises bring it from under the floor to the floor's top.
				for (; seconds < 60; seconds++) rule.tick(run);
				int y = corner.getY();
				check(level.getBlockState(run.at(5, y, 5)).is(Blocks.LAVA), "the lava has not reached the top of the floor after six rises");
				check(level.getBlockState(run.at(2, y, 2)).is(Blocks.STONE), "the lava took the pillar's foot");
				check(level.getBlockState(run.at(5, y - 1, 5)).is(Blocks.STONE), "the lava took the floor itself");
				check(level.getBlockState(run.at(5, y + 1, 5)).isAir(), "the lava came up a layer early");
				for (; seconds < 200; seconds++) rule.tick(run);
				check(level.getBlockState(run.at(5, y + 4, 5)).is(Blocks.LAVA), "the lava stopped short of where its setting puts it");
				check(level.getBlockState(run.at(5, y + 5, 5)).isAir(), "the lava rose past where its setting stops it");
				check(level.getBlockState(run.at(2, y + 4, 2)).is(Blocks.STONE), "the lava took the pillar");

				// A preset saved while Lava Walker brought the rule names this one now; its boots go in its kit, where Lava Walker is.
				var old = com.google.gson.JsonParser.parseString("{\"name\":\"Old lava\",\"rules\":[\"" + FloorIsLava.WAS
					+ "\"],\"settings\":{\"lava-walker:rise_every\":\"20\",\"lava-walker:rise_to\":\"8\"}}").getAsJsonObject();
				var carried = justfatlard.pvp_dimensions.preset.Presets.read(old);
				check(carried.rules.equals(List.of(FloorIsLava.ID)), "an old lava preset reads as " + carried.rules);
				check("20".equals(carried.settings.get(FloorIsLava.EVERY.key())) && "8".equals(carried.settings.get(FloorIsLava.HIGHEST.key()))
					&& carried.settings.keySet().stream().noneMatch(key -> key.startsWith("lava-walker:")), "an old lava preset's settings read as " + carried.settings);
			});
		}
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}

	/** Just enough of an arena for a rule: a square of ground, its settings, and somewhere to keep its count. */
	private record Run(ServerLevel level, BlockPos corner, CompoundTag data) implements GameRun {
		Run(ServerLevel level, BlockPos corner) {
			this(level, corner, new CompoundTag());
		}

		@Override public String id() { return "floor-rises"; }
		@Override public List<ServerPlayer> players() { return List.of(); }
		@Override public boolean alone() { return true; }
		@Override public int firstLevel() { return 0; }
		@Override public BlockPos center() { return corner.offset(WIDTH / 2, 0, WIDTH / 2); }
		@Override public BlockPos at(int east, int y, int south) { return new BlockPos(corner.getX() + east, y, corner.getZ() + south); }
		@Override public int width() { return WIDTH; }
		@Override public int team(ServerPlayer player) { return -1; }
		@Override public int teams() { return 0; }
		@Override public String teamName(int team) { return "Team " + (team + 1); }
		@Override public BlockPos start(int team) { return center(); }
		@Override public int secondsLeft() { return -1; }
		@Override public void title(ServerPlayer player, String title, @Nullable String subtitle) {}
		@Override public void keep(net.minecraft.world.entity.Entity mob) {}
		@Override public void watch(net.minecraft.server.level.ServerPlayer player) {}
		@Override public @Nullable BlockPos placed(String name) { return null; }
		@Override public void release(String name) {}
		@Override public void tell(String words) {}
		@Override public boolean toggle(Setting.Toggle setting) { return false; }
		@Override public String choice(Setting.Choice setting) { return setting.byDefault(); }

		/** Rising every ten seconds, the fewest the setting allows, and stopping four blocks up. */
		@Override
		public int number(Setting.Number setting) {
			return setting.key().endsWith("rise_every") ? 10 : setting.key().endsWith("rise_to") ? 4 : setting.byDefault();
		}

		@Override public void winPlayer(ServerPlayer player, String how) { throw new UnsupportedOperationException(); }
		@Override public void winTeam(int team, String how) { throw new UnsupportedOperationException(); }
		@Override public void winTogether(String how) { throw new UnsupportedOperationException(); }
		@Override public void end(String why) { throw new UnsupportedOperationException(); }
		@Override public int solved(ServerPlayer player) { return 0; }
		@Override public void solve(ServerPlayer player, int level) {}
		@Override public Guide guide(String name, @Nullable String disguise, BlockPos at, float yaw, Consumer<ServerPlayer> clicked) { throw new UnsupportedOperationException(); }
		@Override public @Nullable BlockPos place(String name, int east, int south, int reach, int headroom, boolean guarded) { return null; }
	}
}
