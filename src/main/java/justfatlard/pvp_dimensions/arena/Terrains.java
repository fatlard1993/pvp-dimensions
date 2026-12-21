package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.List;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.preset.Fields;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.ArenaBiomes;
import justfatlard.pvp_dimensions.world.ArenaGenerator;
import justfatlard.pvp_dimensions.world.Divisions;
import justfatlard.pvp_dimensions.world.Islands;
import justfatlard.pvp_dimensions.world.Maze;
import justfatlard.pvp_dimensions.world.SavedTerrains;
import justfatlard.pvp_dimensions.world.Terrain;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** An arena's preset and placement, as the {@link Terrain} worldgen reads. */
public final class Terrains {
	private Terrains() {}

	public static Terrain of(Arena arena) {
		Preset preset = arena.preset;
		boolean saved = preset.source == Preset.Source.SAVED;
		justfatlard.pvp_dimensions.api.ArenaGround shaper = Games.ground(preset.shaper);
		// A ground built from nothing stands where flat ground would, on a plot left empty for it.
		boolean nothing = !saved && shaper != null && shaper.onNothing() && preset.levelGround();
		Terrain.Kind kind = saved || nothing ? Terrain.Kind.EMPTY : preset.levelGround() ? Terrain.Kind.FLAT : Terrain.Kind.NOISE;

		String biomeId = saved ? SavedTerrains.biomeOf(preset.saved) : preset.biome;
		Holder<Biome> biome = biome(arena, biomeId);

		boolean patched = preset.patched();
		boolean pie = !patched && !saved && preset.divisionShape == Preset.DivisionShape.PIE && preset.divisions > 1;
		int[] grid = saved || pie || patched ? new int[] {1, 1} : Divisions.grid(Math.max(1, preset.divisions));
		int slices = pie ? preset.divisions : 0;
		BlockState plain = Terrain.block(preset.divisionBlock, Blocks.GLASS.defaultBlockState());
		List<BlockState> cellWalls = new ArrayList<>();
		for (int cell = 0; cell < (pie ? slices : grid[0] * grid[1]); cell++) {
			if (preset.teamsOn() && preset.teamWalls) {
				cellWalls.add(Terrain.block(preset.teamWallBlock(cell % preset.teams), plain));
			} else {
				cellWalls.add(plain);
			}
		}

		boolean islands = !saved && preset.shape == Preset.Shape.ISLANDS;
		return new Terrain(
			kind,
			biome,
			preset.groundWorld(),
			saved ? 0 : preset.depth,
			preset.shape == Preset.Shape.NATURAL || preset.flatFeatures,
			saved ? Terrain.Natural.INSTANCE : Terrain.Palette.of(preset),
			saved || islands ? Preset.Bedrock.OFF : preset.bedrock,
			preset.roofed() || preset.depth == 0 ? Terrain.WORLD_BOTTOM : arena.surfaceY - preset.depth + 1,
			arena.wallTop,
			arena.wallTop,
			grid[0],
			grid[1],
			slices,
			List.copyOf(cellWalls),
			saved || preset.shape == Preset.Shape.MAZE || islands ? justfatlard.pvp_dimensions.world.Structures.NONE
				: new justfatlard.pvp_dimensions.world.Structures(preset.structures, preset.structureList, arena.createdAt * 31L + arena.plot),
			!preset.roofed(),
			saved || preset.shape != Preset.Shape.MAZE ? null : maze(arena, preset),
			islands ? islands(arena, preset) : null,
			patched ? patch(arena, preset) : null);
	}

	/**
	 * The middle chunks the ground is kept to, as many across as the preset says, lined up with the
	 * arena's own and always holding its middle block, which the lobby and the goals stand over.
	 */
	private static Terrain.Patch patch(Arena arena, Preset preset) {
		int across = Math.min(preset.groundChunks, arena.chunks);
		int offset = (arena.chunks - across + 1) / 2;
		int minX = (arena.minChunkX + offset) * 16;
		int minZ = (arena.minChunkZ + offset) * 16;
		return new Terrain.Patch(minX, minZ, minX + across * 16, minZ + across * 16);
	}

	/** The arena's islands, the same every time they are asked for, as the maze is. */
	public static Islands islands(Arena arena, Preset preset) {
		int count = preset.islandCount();
		double[] angles = new double[count];
		for (int i = 0; i < count; i++) angles[i] = preset.islandAngle(i);
		return Islands.of(arena.minChunkX * 16, arena.minChunkZ * 16, arena.chunks * 16, count, preset.islandSize, angles,
			preset.islandMiddle, ArenaGenerator.FLAT_TOP, arena.createdAt * 31 + arena.plot);
	}

	/**
	 * The arena's maze, the same every time it is asked for: seeded from the arena itself, so the
	 * walls a restart rebuilds from are the walls that were there before it.
	 */
	private static Maze maze(Arena arena, Preset preset) {
		int width = arena.chunks * 16;
		long seed = arena.createdAt * 31 + arena.plot;
		BlockState block = Terrain.block(preset.mazeWallBlock(), Blocks.STONE_BRICKS.defaultBlockState());
		BlockState roof = switch (preset.mazeRoof) {
			case NONE -> null;
			case GLASS -> Blocks.GLASS.defaultBlockState();
			case SOLID -> block;
		};
		return new Maze(arena.minChunkX * 16, arena.minChunkZ * 16, width,
			Maze.carve(preset.mazeLayout, width, preset.mazePath, preset.mazeWall, preset.mazeLoops, seed),
			block, ArenaGenerator.FLAT_TOP, preset.mazeHeight, roof);
	}

	/**
	 * The chosen biome, if the arena's dimension can have it; otherwise that dimension's own
	 * default, since a biome it was not built for has no features planned and would fail to grow.
	 */
	private static Holder<Biome> biome(Arena arena, String id) {
		MinecraftServer server = PvpDimensions.server();
		if (server == null) throw new IllegalStateException("Arena terrain asked for with no server");
		var biomes = server.registryAccess().lookupOrThrow(Registries.BIOME);
		ServerLevel level = server.getLevel(arena.dimension);
		ArenaBiomes source = level != null && level.getChunkSource().getGenerator() instanceof ArenaGenerator generator
			&& generator.getBiomeSource() instanceof ArenaBiomes arenaBiomes ? arenaBiomes : null;

		Identifier parsed = Identifier.tryParse(id);
		if (parsed != null) {
			var found = biomes.get(ResourceKey.create(Registries.BIOME, parsed));
			if (found.isPresent() && (source == null || source.choosable().contains(found.get()))) return found.get();
		}
		if (source != null) return source.fallback();
		return biomes.getOrThrow(Biomes.PLAINS);
	}

	/** The dimension a preset's arenas are made in. */
	public static ResourceKey<net.minecraft.world.level.Level> dimensionOf(Preset preset) {
		if (preset.source == Preset.Source.SAVED) {
			ResourceKey<net.minecraft.world.level.Level> recorded = SavedTerrains.dimensionOf(preset.saved);
			if (recorded != null) return recorded;
		}
		return Places.forWorld(preset.world);
	}

	public static String defaultBiome(Preset preset) {
		return Fields.defaultBiome(preset.world);
	}
}
