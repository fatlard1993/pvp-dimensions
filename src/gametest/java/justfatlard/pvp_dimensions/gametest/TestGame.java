package justfatlard.pvp_dimensions.gametest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import justfatlard.pvp_dimensions.api.ArenaGame;
import justfatlard.pvp_dimensions.api.GameRun;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/** The test mod's game: two levels, each solved by arriving, a guide, and a gold block nobody may use. */
public final class TestGame implements ArenaGame {
	/** As long as a hint is asked to be, to fill the board as far as one should. */
	static final String HINT = "Join the lever to the lamp and keep it lit. Tamsin can help";
	static final String ID = "pvp-dimensions-gametest:test_game";
	static int begun;
	static int firstLevel;
	static final Map<UUID, Integer> joined = new HashMap<>();
	static int left;
	static int ended;
	static GameRun.Guide guide;
	static BlockPos gold;
	/** Two pieces asked for at the same spot, which the layout must stand apart. */
	static final BlockPos[] pads = new BlockPos[2];
	/** A pond dug before a piece is asked for on it, wider than the piece, so the piece stands on water alone. */
	static final int POOL = 4;
	static final int DOCK = 2;
	static @Nullable BlockPos dock;
	static final java.util.List<String> heard = new java.util.ArrayList<>();
	/** What the game knew of its teams as it began, before anyone was set down. */
	static int teams;
	static final java.util.List<String> teamNames = new java.util.ArrayList<>();
	static final java.util.List<BlockPos> starts = new java.util.ArrayList<>();
	static int secondsLeft;
	/** An entity no hit lands on. */
	static final String UNTOUCHABLE = "pvp-dimensions-gametest.untouchable";
	static int respawned;
	static final justfatlard.pvp_dimensions.api.Setting.Number PAD = new justfatlard.pvp_dimensions.api.Setting.Number(
		"pvp-dimensions-gametest:pad", "Pad reach", "How far a test pad reaches", 2, 1, 4, 1, "blocks");

	@Override
	public java.util.List<justfatlard.pvp_dimensions.api.Setting> settings() {
		return java.util.List.of(PAD);
	}

	@Override
	public boolean chat(GameRun run, ServerPlayer player, String message) {
		if (!message.startsWith("guess")) return false;
		heard.add(message);
		return true;
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Test game";
	}

	@Override
	public boolean hidesNames() {
		return true;
	}

	@Override
	public String icon() {
		return "minecraft:gold_block";
	}

	@Override
	public String about() {
		return "Arrive to win";
	}

	@Override
	public int levels() {
		return 2;
	}

	@Override
	public void begin(GameRun run) {
		begun++;
		firstLevel = run.firstLevel();
		teams = run.teams();
		teamNames.clear();
		starts.clear();
		for (int team = 0; team < teams; team++) {
			teamNames.add(run.teamName(team));
			starts.add(run.start(team));
		}
		secondsLeft = run.secondsLeft();
		gold = run.center().above(3);
		run.level().setBlockAndUpdate(gold, Blocks.GOLD_BLOCK.defaultBlockState());
		guide = run.guide("Tester", "minecraft:villager", run.center().east(2), 0F, player -> {});
		run.data().putInt("pvp-dimensions-gametest:level", run.firstLevel());
		int middle = run.width() / 2;
		for (int i = 0; i < pads.length; i++) {
			pads[i] = run.place("test_pad", middle + 12, middle, run.number(PAD), 3, true);
			if (pads[i] != null) run.level().setBlockAndUpdate(pads[i], Blocks.EMERALD_BLOCK.defaultBlockState());
		}
		BlockPos pool = run.at(middle - 12, 0, middle);
		int top = run.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pool.getX(), pool.getZ());
		for (int dx = -POOL; dx <= POOL; dx++) {
			for (int dz = -POOL; dz <= POOL; dz++) {
				for (int down = 1; down <= 2; down++) run.level().setBlockAndUpdate(new BlockPos(pool.getX() + dx, top - down, pool.getZ() + dz), Blocks.WATER.defaultBlockState());
			}
		}
		dock = run.place("test_dock", middle - 12, middle, DOCK, 3, false);
	}

	@Override
	public void joined(GameRun run, ServerPlayer player) {
		joined.merge(player.getUUID(), 1, Integer::sum);
	}

	@Override
	public void tick(GameRun run) {
		for (ServerPlayer player : run.players()) run.solve(player, run.data().getIntOr("pvp-dimensions-gametest:level", 0));
	}

	@Override
	public InteractionResult useBlock(GameRun run, ServerPlayer player, BlockPos pos, InteractionHand hand) {
		return pos.equals(gold) ? InteractionResult.FAIL : InteractionResult.PASS;
	}

	@Override
	public InteractionResult hit(GameRun run, ServerPlayer attacker, net.minecraft.world.entity.Entity target) {
		return target.entityTags().contains(UNTOUCHABLE) ? InteractionResult.FAIL : InteractionResult.PASS;
	}

	@Override
	public void respawned(GameRun run, ServerPlayer player) {
		respawned++;
	}

	@Override
	public String status(GameRun run, ServerPlayer player) {
		return "Testing level " + run.firstLevel();
	}

	@Override
	public String hint(GameRun run, ServerPlayer player) {
		return HINT;
	}

	@Override
	public void left(GameRun run, ServerPlayer player) {
		left++;
	}

	@Override
	public void end(GameRun run) {
		ended++;
	}
}
