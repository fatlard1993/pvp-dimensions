package justfatlard.pvp_dimensions.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/**
 * A piece built at another column's height than its middle's, as a goal is at its mouth before its
 * net: on a step in the ground, the yard it is given stands where it does. In the arena package for
 * {@link Builds#claim}.
 */
public final class Slopes {
	private Slopes() {}

	private static final int STEP = 3;
	private static final int REACH = 3;

	/** A mouth on a step three blocks over the ground at the middle of its yard; what was wrong, or null. */
	public static String mouthOnAStep(ServerLevel level, Arena arena) {
		int x = arena.footprint().minX() + arena.footprint().width() / 2 - 14;
		int z = arena.footprint().minZ() + arena.footprint().width() / 2 + 14;
		int ground = Builds.ground(level, arena, x, z);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int up = 0; up < STEP; up++) level.setBlockAndUpdate(new BlockPos(x - REACH + 1 + dx, ground + up, z + dz), Blocks.STONE.defaultBlockState());
			}
		}
		BlockPos mouth = new BlockPos(x - REACH + 1, Builds.ground(level, arena, x - REACH + 1, z), z);
		if (mouth.getY() != ground + STEP) return "the step was not built: the mouth's ground is " + mouth.getY() + ", the middle's " + ground;
		BlockPos at = Builds.claim(level, arena, "slope_test", mouth, REACH - 1, 0, REACH, 3, mouth.getY());
		if (at.getX() != mouth.getX() || at.getZ() != mouth.getZ()) return "the step's yard was moved off it, to " + at + ", so it shows nothing";
		boolean floor = Spawns.solid(level.getBlockState(at.below()));
		boolean room = !Spawns.solid(level.getBlockState(at)) && !Spawns.solid(level.getBlockState(at.above()));
		return floor && room ? null : "a piece asked for on a step stands " + (floor ? "buried" : "over a drop") + " at " + at
			+ ": " + level.getBlockState(at.below()) + " under it, " + level.getBlockState(at) + " in it";
	}
}
