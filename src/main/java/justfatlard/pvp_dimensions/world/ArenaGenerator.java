package justfatlard.pvp_dimensions.world;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jspecify.annotations.Nullable;

/**
 * Vanilla's noise generator, asked for ground only inside an arena.
 *
 * <p>Wraps the game's generator rather than extending it, since that class is final. The game
 * only builds a level's noise state for its own generator class and hands everything else a blank
 * one, so this keeps its own, made from the same settings and the level's seed, and passes that
 * to the generator it wraps in place of whatever it was given.
 *
 * <p>Outside every arena a chunk is left empty: no noise, no surface, no trees. Inside, the ground
 * is vanilla's and then {@link Shaper}'s, or laid flat, or left for a saved terrain to be pasted
 * into, as the arena's {@link Terrain} says.
 *
 * <p>Flat ground is vanilla's too: a second generator with the same settings but for one number,
 * the ground's shape, which is a level surface at {@link #FLAT_TOP}. Everything the game lays on
 * ground by biome, sand on a desert, sulfur and cinnabar in sulfur caves, lays itself on the flat
 * the same way, with no list here to keep up with the game's biomes.
 *
 * <p>Another world's ground is vanilla's as well: this dimension's shape with that world's stone,
 * fluid and surface rule, so grass lays itself over end islands and netherrack over hills, by the
 * same rules that lay them at home.
 */
public final class ArenaGenerator extends ChunkGenerator {
	/** How many ways a placed village is laid out at most; each takes half a second. */
	public static final int LAYOUTS = 5;

	public static final MapCodec<ArenaGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.biomeSource),
		NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(generator -> generator.settings)
	).apply(instance, instance.stable(ArenaGenerator::new)));

	/** Where a flat arena's surface is. */
	public static final int FLAT_TOP = 64;

	private final Holder<NoiseGeneratorSettings> settings;
	private final NoiseBasedChunkGenerator noise;
	private volatile @Nullable ResourceKey<Level> dimension;
	private volatile @Nullable RandomState randomState;
	/** This dimension's shape with each world's ground, natural and flat; empty until the seed is known. */
	private volatile Map<Preset.World, Grounded> grounds = Map.of();

	private record Grounded(NoiseBasedChunkGenerator noise, RandomState noiseState, NoiseBasedChunkGenerator flat, RandomState flatState) {}

	public ArenaGenerator(BiomeSource biomeSource, Holder<NoiseGeneratorSettings> settings) {
		super(biomeSource);
		this.settings = settings;
		this.noise = new NoiseBasedChunkGenerator(biomeSource, settings);
	}

	private static ResourceKey<NoiseGeneratorSettings> settingsOf(Preset.World world) {
		return switch (world) {
			case OVERWORLD -> NoiseGeneratorSettings.OVERWORLD;
			case NETHER -> NoiseGeneratorSettings.NETHER;
			case END -> NoiseGeneratorSettings.END;
		};
	}

	/** This shape, with another world's stone, fluid and way of laying a surface. */
	private static NoiseGeneratorSettings grounded(NoiseGeneratorSettings shape, NoiseGeneratorSettings ground) {
		return new NoiseGeneratorSettings(shape.noiseSettings(), ground.defaultFluid(), shape.noiseRouter(),
			ground.materialRule(), shape.spawnTarget(), shape.seaLevel(), shape.disableMobGeneration(), shape.aquifers(),
			shape.useLegacyRandomSource(), shape.debugFunctions());
	}

	/** The same settings, with the ground's shape a level surface and no underground water. */
	private static NoiseGeneratorSettings flattened(NoiseGeneratorSettings settings) {
		NoiseRouter router = settings.noiseRouter();
		NoiseRouter level = new NoiseRouter(router.temperature(), router.vegetation(), router.continents(), router.erosion(),
			router.depth(), router.ridges(), DensityFunctions.constant(FLAT_TOP),
			DensityFunctions.yClampedGradient(FLAT_TOP, FLAT_TOP + 1, 1.0F, -1.0F));
		return new NoiseGeneratorSettings(settings.noiseSettings(), settings.defaultFluid(), level,
			settings.materialRule(), settings.spawnTarget(), settings.seaLevel(), settings.disableMobGeneration(), Optional.empty(),
			settings.useLegacyRandomSource(), settings.debugFunctions());
	}

	/** Which dimension this generator builds, learned as the level loads. */
	public void bind(ResourceKey<Level> dimension) {
		this.dimension = dimension;
		if (biomeSource instanceof ArenaBiomes biomes) biomes.bind(dimension);
	}

	public @Nullable ResourceKey<Level> dimension() {
		return dimension;
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	/**
	 * Where the noise state is made, since this is the first the generator hears of the seed. The
	 * level's registries are not handed over here, so they come from the server, which exists by
	 * the time any level is being built.
	 */
	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSets, RandomState given, long seed) {
		MinecraftServer server = PvpDimensions.server();
		if (server != null) {
			RegistryAccess registries = server.registryAccess();
			var noises = registries.lookupOrThrow(Registries.NOISE);
			VerticalAnchor.Context anchors = given.verticalAnchors();
			this.randomState = stateFor(noises, seed, settings.value(), anchors);
			Map<Preset.World, Grounded> built = new EnumMap<>(Preset.World.class);
			for (Preset.World world : Preset.World.values()) {
				registries.lookupOrThrow(Registries.NOISE_SETTINGS).get(settingsOf(world)).ifPresent(ground -> {
					NoiseGeneratorSettings natural = grounded(settings.value(), ground.value());
					NoiseGeneratorSettings level = flattened(natural);
					built.put(world, new Grounded(
						new NoiseBasedChunkGenerator(biomeSource, Holder.direct(natural)), stateFor(noises, seed, natural, anchors),
						new NoiseBasedChunkGenerator(biomeSource, Holder.direct(level)), stateFor(noises, seed, level, anchors)));
				});
			}
			this.grounds = Map.copyOf(built);
		} else {
			PvpDimensions.LOGGER.error("Arena generator built with no server to read noise from; arenas will be bare noise");
			this.randomState = given;
		}
		return super.createState(structureSets, ours(given), seed);
	}

	/** A noise state for these settings, at the heights the level's own state was made for. */
	private static RandomState stateFor(HolderGetter<NormalNoise> noises, long seed, NoiseGeneratorSettings settings,
			VerticalAnchor.Context anchors) {
		return new RandomState(noises, seed, settings.useLegacyRandomSource(), settings.noiseRouter(), anchors);
	}

	private RandomState ours(RandomState given) {
		RandomState mine = randomState;
		return mine != null ? mine : given;
	}

	private @Nullable Footprint footprint(ChunkAccess chunk) {
		return Footprints.at(dimension, chunk.getPos().x(), chunk.getPos().z());
	}

	@Override
	public CompletableFuture<ChunkAccess> createNoiseBiomes(RandomState given, Blender blender, ProtoChunk chunk,
			PalettedContainerFactory containerFactory) {
		return super.createNoiseBiomes(ours(given), blender, chunk, containerFactory);
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState given,
			StructureManager structureManager, @Nullable WorldGenRegion carverBiomeRegion,
			Set<Holder<Biome>> possibleBiomes) {
		Footprint footprint = footprint(chunk);
		if (footprint == null) return CompletableFuture.completedFuture(chunk);
		Grounded ground = grounds.get(footprint.terrain().ground());
		return switch (footprint.terrain().kind()) {
			case NOISE -> (ground != null ? ground.noise() : noise).buildTerrain(chunk, blender, ground != null ? ground.noiseState() : ours(given),
					structureManager, carverBiomeRegion, possibleBiomes)
				.thenApply(built -> {
					Shaper.terrain(built, footprint);
					return built;
				});
			case FLAT -> (ground != null ? ground.flat() : noise).buildTerrain(chunk, blender, ground != null ? ground.flatState() : ours(given),
					structureManager, carverBiomeRegion, possibleBiomes)
				.thenApply(built -> {
					Shaper.heal(built);
					Shaper.terrain(built, footprint);
					return built;
				});
			case EMPTY -> CompletableFuture.completedFuture(chunk);
		};
	}

	@Override
	public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
		Footprint footprint = footprint(chunk);
		if (footprint == null) return;
		Terrain terrain = footprint.terrain();
		if (terrain.kind() == Terrain.Kind.NOISE || terrain.kind() == Terrain.Kind.FLAT && terrain.features()) {
			super.applyBiomeDecoration(level, chunk, structureManager);
		}
		if (footprint.terrain().kind() != Terrain.Kind.EMPTY) Shaper.settle(chunk, footprint);
	}

	/**
	 * Only the structures the preset chose: scattered as worldgen spaces them, from the sets with
	 * any chosen structure left in them, or placed, each in a chunk of its own and whatever the
	 * biome says, so a preset that asks for a village gets one.
	 */
	@Override
	public CompletableFuture<ChunkAccess> createStructures(HolderGetter.Provider registryAccess, ChunkGeneratorStructureState state,
			StructureManager structureManager, ChunkAccess centerChunk, StructureTemplateManager templates, ResourceKey<Level> level) {
		Footprint footprint = footprint(centerChunk);
		if (footprint == null || footprint.terrain().kind() == Terrain.Kind.EMPTY || !footprint.terrain().structures().on()) {
			return CompletableFuture.completedFuture(centerChunk);
		}
		Structures structures = footprint.terrain().structures();
		return CompletableFuture.supplyAsync(() -> {
			ChunkPos here = centerChunk.getPos();
			if (structures.mode() == Structures.Mode.PLACE) {
				java.util.List<Holder<Structure>> placed = structures.placed(registryAccess);
				java.util.List<ChunkPos> spots = structures.spots(footprint, placed.size());
				for (int i = 0; i < placed.size(); i++) {
					if (!spots.get(i).equals(here)) continue;
					Holder<Structure> structure = placed.get(i);
					if (structureManager.getStartForStructure(structure.value(), centerChunk) != null) continue;
					StructureStart start = fullest(structure, level, registryAccess, state.randomState(),
						templates, state.getLevelSeed() ^ structures.seed(), here, centerChunk, footprint, LAYOUTS);
					if (start != null) structureManager.setStartForStructure(start.getStructure(), start, centerChunk);
				}
				return centerChunk;
			}
			Climate.Sampler climate = state.randomState().createClimateSampler(SamplerContext.builder().enableCaches().build());
			for (Holder<StructureSet> set : state.possibleStructureSets()) {
				java.util.List<StructureSet.StructureSelectionEntry> kept = set.value().structures().stream()
					.filter(entry -> structures.picks(entry.structure()))
					.filter(entry -> structureManager.getStartForStructure(entry.structure().value(), centerChunk) == null)
					.toList();
				if (kept.isEmpty() || !set.value().placement().isStructureChunk(state, here.x(), here.z())) continue;
				StructureStart start = new StructureSet(kept, set.value().placement())
					.tryGenerateStartInChunk(this, registryAccess, state, here, centerChunk, templates, level, climate);
				if (start != null) structureManager.setStartForStructure(start.getStructure(), start, centerChunk);
			}
			return centerChunk;
		}, net.minecraft.util.Util.backgroundExecutor().forName("createStructures"));
	}

	/**
	 * A structure as it would stand here. A village comes out at any size, and grows off any side of the
	 * ground it is given, so one that leaves the arena bare is laid out again another way, up to so many,
	 * and the fullest kept. Only laid out: nothing of any is in the world yet. Everything else is as
	 * big as it is meant to be, and is laid out once.
	 */
	public @Nullable StructureStart fullest(Holder<Structure> structure, ResourceKey<Level> level, HolderGetter.Provider registries, RandomState random,
			StructureTemplateManager templates, long seed, ChunkPos at, LevelHeightAccessor heights, Footprint footprint, int layouts) {
		Climate.Sampler climate = random.createClimateSampler(SamplerContext.builder().enableCaches().build());
		StructureStart best = null;
		int most = -1;
		boolean village = structure.is(StructureTags.VILLAGE);
		for (int layout = 0; layout < (village ? layouts : 1); layout++) {
			StructureStart start = structure.value().generate(structure, level, registries, this, getBiomeSource(), climate, random, templates,
				seed + layout * 0x9E3779B97F4A7C15L, at, heights, biome -> true);
			if (start == null) continue;
			int buildings = buildings(start, footprint);
			if (buildings > most) {
				most = buildings;
				best = start;
			}
			if (!bare(buildings, footprint)) break;
		}
		return best;
	}

	/** Its buildings that stand wholly inside the arena: big enough to go into, and level, as a street that follows the ground is not. */
	private static int buildings(StructureStart start, Footprint footprint) {
		int buildings = 0;
		for (StructurePiece piece : start.getPieces()) {
			if (!(piece instanceof PoolElementStructurePiece part) || part.getElement().getProjection() != StructureTemplatePool.Projection.RIGID) continue;
			BoundingBox box = piece.getBoundingBox();
			if (box.getYSpan() < 4 || Math.min(box.getXSpan(), box.getZSpan()) < 5) continue;
			if (footprint.containsBlock(box.minX(), box.minZ()) && footprint.containsBlock(box.maxX(), box.maxZ())) buildings++;
		}
		return buildings;
	}

	/** Fewer than a building to every six chunks of ground. */
	private static boolean bare(int buildings, Footprint footprint) {
		return buildings * 6 < footprint.chunks() * footprint.chunks();
	}

	@Override
	public void createReferences(WorldGenLevel level, StructureManager structureManager, ChunkAccess centerChunk) {
		Footprint footprint = footprint(centerChunk);
		if (footprint == null || !footprint.terrain().structures().on()) return;
		super.createReferences(level, structureManager, centerChunk);
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
		Footprint footprint = Footprints.at(dimension, region.getCenter().x(), region.getCenter().z());
		if (footprint != null && footprint.terrain().kind() != Terrain.Kind.EMPTY) noise.spawnOriginalMobs(region);
	}

	@Override
	public int getGenDepth() {
		return noise.getGenDepth();
	}

	@Override
	public int getSeaLevel() {
		return noise.getSeaLevel();
	}

	@Override
	public int getMinY() {
		return noise.getMinY();
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState given) {
		return noise.getBaseColumn(x, z, heightAccessor, ours(given));
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> result, RandomState given, BlockPos feetPos, SamplerContext samplerContext) {
		noise.addDebugScreenInfo(result, ours(given), feetPos, samplerContext);
	}

	/** The noise state this generator actually uses, for surveying ground before it is built. */
	public RandomState randomState(RandomState given) {
		return ours(given);
	}
}
