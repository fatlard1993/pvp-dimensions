package justfatlard.pvp_dimensions.arena;

import java.util.List;
import justfatlard.pvp_dimensions.preset.ItemList;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.Islands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What an island starts with, set out as the fight begins: on each island round the ring a tree
 * of the ground's world, oak, crimson fungus or chorus, and a chest beside it; on the middle
 * island a chest worth bridging out to. A team with a base has its base's chest instead.
 */
public final class IslandStarts {
	private IslandStarts() {}

	public static void build(ServerLevel level, Arena arena) {
		Islands islands = arena.terrain().islands();
		if (islands == null) return;
		Preset preset = arena.preset;
		if (preset.islandStart && !(preset.teamsOn() && preset.basesOn())) {
			int centerX = (int) Math.floor(arena.footprint().centerX());
			int centerZ = (int) Math.floor(arena.footprint().centerZ());
			for (Islands.Island island : islands.ring()) {
				Direction out = Direction.getApproximateNearest(island.x() - centerX, 0, island.z() - centerZ);
				int reach = Math.max(1, island.radius() / 2);
				tree(level, arena, island.x() + out.getStepX() * reach, island.z() + out.getStepZ() * reach);
				Direction side = out.getClockWise();
				chest(level, arena, island.x() + side.getStepX() * 2, island.z() + side.getStepZ() * 2, out.getOpposite(), preset.islandChest);
			}
		}
		Islands.Island middle = islands.middle();
		if (middle != null) chest(level, arena, middle.x(), middle.z(), Direction.SOUTH, preset.middleChest);
	}

	private static void tree(ServerLevel level, Arena arena, int x, int z) {
		BlockPos at = new BlockPos(x, Builds.ground(level, arena, x, z), z);
		BlockState under = level.getBlockState(at.below());
		if (under.isAir()) return;
		switch (arena.preset.groundWorld()) {
			case OVERWORLD -> {
				level.setBlock(at.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
				grow(level, at, TreeFeatures.OAK);
			}
			case NETHER -> {
				level.setBlock(at.below(), Blocks.CRIMSON_NYLIUM.defaultBlockState(), Block.UPDATE_ALL);
				grow(level, at, TreeFeatures.CRIMSON_FUNGUS_PLANTED);
			}
			case END -> {
				level.setBlock(at.below(), Blocks.END_STONE.defaultBlockState(), Block.UPDATE_ALL);
				ChorusFlowerBlock.generatePlant(level, at, level.getRandom(), 6);
			}
		}
	}

	private static void grow(ServerLevel level, BlockPos at, net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.feature.Feature> key) {
		level.registryAccess().lookupOrThrow(Registries.FEATURE).get(key)
			.ifPresent(feature -> feature.value().place(level, level.getChunkSource().getGenerator(), level.getRandom(), at));
	}

	private static void chest(ServerLevel level, Arena arena, int x, int z, Direction facing, ItemList items) {
		BlockPos at = new BlockPos(x, Builds.ground(level, arena, x, z), z);
		if (level.getBlockState(at.below()).isAir()) return;
		level.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), Block.UPDATE_ALL);
		if (!(level.getBlockEntity(at) instanceof ChestBlockEntity chest)) return;
		List<ItemStack> stacks = items.stacks();
		for (int slot = 0; slot < stacks.size() && slot < chest.getContainerSize(); slot++) chest.setItem(slot, stacks.get(slot));
	}
}
