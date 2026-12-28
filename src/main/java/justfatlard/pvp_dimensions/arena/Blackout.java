package justfatlard.pvp_dimensions.arena;

import java.util.HashMap;
import java.util.Map;
import justfatlard.pvp_dimensions.world.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where the seekers count: a shut black box up over the middle, where the waiting room stood, taken
 * down as they are let out. A black screen would be no wall to somebody who has turned their HUD off,
 * and no screen at all without Pandorical; nobody sees out of a box.
 */
final class Blackout {
	private Blackout() {}

	/** Blocks from the middle to the wall, and from the floor to the roof. */
	private static final int WALL = 4;
	private static final int ROOF = 4;

	private static final BlockState WALLS = Terrain.block("minecraft:black_concrete", Blocks.OBSIDIAN.defaultBlockState());

	/** Each standing box's blocks, and what was there before it. */
	private static final Map<String, Map<BlockPos, BlockState>> standing = new HashMap<>();

	static void build(ServerLevel level, Arena arena) {
		if (standing.containsKey(arena.id)) return;
		Map<BlockPos, BlockState> before = new HashMap<>();
		BlockPos middle = Lobby.floorCenter(arena);
		for (int dx = -WALL; dx <= WALL; dx++) {
			for (int dz = -WALL; dz <= WALL; dz++) {
				for (int dy = 0; dy <= ROOF; dy++) {
					BlockPos pos = middle.offset(dx, dy, dz);
					boolean shell = Math.abs(dx) == WALL || Math.abs(dz) == WALL || dy == 0 || dy == ROOF;
					// One light in the roof, so those counting can see each other, and nothing else.
					BlockState state = !shell ? Blocks.AIR.defaultBlockState()
						: dy == ROOF && dx == 0 && dz == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : WALLS;
					// A box a restart left standing is not what was there before it.
					BlockState was = level.getBlockState(pos);
					before.put(pos, was.is(state.getBlock()) ? Blocks.AIR.defaultBlockState() : was);
					level.setBlock(pos, state, Block.UPDATE_CLIENTS);
				}
			}
		}
		standing.put(arena.id, before);
	}

	static void remove(ServerLevel level, Arena arena) {
		Map<BlockPos, BlockState> before = standing.remove(arena.id);
		if (before != null) before.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));
	}

	static boolean holds(Arena arena, Vec3 at) {
		BlockPos middle = Lobby.floorCenter(arena);
		return Math.abs(at.x - (middle.getX() + 0.5)) < WALL && Math.abs(at.z - (middle.getZ() + 0.5)) < WALL
			&& at.y >= middle.getY() && at.y < middle.getY() + ROOF;
	}

	/** Whether this height is the box's own, its roof to stand on included: no start is up there. */
	static boolean at(Arena arena, int y) {
		return standing.containsKey(arena.id) && y >= arena.lobbyY && y <= arena.lobbyY + ROOF + 1;
	}

	static void putIn(ServerLevel level, Arena arena, ServerPlayer player) {
		Vec3 spot = Travel.spread(player, level, Lobby.arrival(arena));
		if (!holds(arena, spot)) spot = Lobby.arrival(arena);
		player.teleportTo(level, spot.x, spot.y, spot.z, java.util.Set.of(), player.getYRot(), 0, true);
		player.fallDistance = 0;
	}

	static void forget(Arena arena) {
		standing.remove(arena.id);
	}

	static void clear() {
		standing.clear();
	}
}
