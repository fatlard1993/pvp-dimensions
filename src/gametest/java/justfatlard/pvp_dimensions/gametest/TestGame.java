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

/** The test mod's game: two levels, each solved by arriving, a guide, and a gold block nobody may use. */
public final class TestGame implements ArenaGame {
	static final String ID = "pvp-dimensions-gametest:test_game";
	static int begun;
	static int firstLevel;
	static final Map<UUID, Integer> joined = new HashMap<>();
	static int left;
	static int ended;
	static GameRun.Guide guide;
	static BlockPos gold;

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Test game";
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
		gold = run.center().above(3);
		run.level().setBlockAndUpdate(gold, Blocks.GOLD_BLOCK.defaultBlockState());
		guide = run.guide("Tester", "minecraft:villager", run.center().east(2), 0F, player -> {});
		run.data().putInt("pvp-dimensions-gametest:level", run.firstLevel());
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
	public String status(GameRun run, ServerPlayer player) {
		return "Testing level " + run.firstLevel();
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
