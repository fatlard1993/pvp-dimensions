package justfatlard.pvp_dimensions.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.world.ArenaGenerator;
import justfatlard.pvp_dimensions.world.Footprint;
import justfatlard.pvp_dimensions.world.Structures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Hide and seek's village has houses to hide in, in the arenas where the first way it is laid out has hardly any. */
public final class VillageToHideIn implements FabricClientGameTest {
	/** Arenas looked at, at most, for so many a single layout would leave with fewer houses than this. */
	private static final int MOST = 80;
	private static final int POOR = 2;
	private static final int FEWEST = 5;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				Preset preset = Kinds.HIDE_AND_SEEK.make();
				if (Arenas.start(s, connection.getServerPlayer(), "village-test", preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
					throw new AssertionError("the arena would not start: " + complaint);
				}) == null) throw new AssertionError("no arena");
			});
			server.waitFor(s -> !Arenas.running(s).isEmpty() && Arenas.running(s).getFirst().phase == Arena.Phase.LOBBY, 2400);
			server.runOnServer(s -> {
				Arena arena = Arenas.running(s).getFirst();
				ServerLevel level = s.getLevel(arena.dimension);
				Footprint ground = arena.footprint();
				ArenaGenerator generator = (ArenaGenerator) level.getChunkSource().getGenerator();
				var village = ground.terrain().structures().placed(s.registryAccess()).getFirst();
				int poor = 0;
				List<Integer> once = new ArrayList<>();
				List<Integer> now = new ArrayList<>();
				for (int at = 0; at < MOST && poor < POOR; at++) {
					long seed = at * 7919L;
					ChunkPos spot = new Structures(Structures.Mode.PLACE, preset(village), seed).spots(ground, 1).getFirst();
					int first = houses(generator.fullest(village, level.dimension(), s.registryAccess(), level.getChunkSource().randomState(),
						level.getStructureTemplateManager(), seed, spot, level, ground, 1), ground);
					once.add(first);
					if (first >= FEWEST) continue;
					poor++;
					now.add(houses(generator.fullest(village, level.dimension(), s.registryAccess(), level.getChunkSource().randomState(),
						level.getStructureTemplateManager(), seed, spot, level, ground, ArenaGenerator.LAYOUTS), ground));
				}
				System.out.println("[pvp-dimensions test] villages laid out once have " + once + " houses; the bare ones, as an arena has them, " + now);
				// A watchtower is small because it is a watchtower.
				Holder<Structure> outpost = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.PILLAGER_OUTPOST);
				ChunkPos middle = new ChunkPos(ground.minChunkX() + ground.chunks() / 2, ground.minChunkZ() + ground.chunks() / 2);
				for (long seed = 0; seed < 4; seed++) {
					List<String> first = boxes(generator.fullest(outpost, level.dimension(), s.registryAccess(), level.getChunkSource().randomState(),
						level.getStructureTemplateManager(), seed, middle, level, ground, 1));
					List<String> kept = boxes(generator.fullest(outpost, level.dimension(), s.registryAccess(), level.getChunkSource().randomState(),
						level.getStructureTemplateManager(), seed, middle, level, ground, ArenaGenerator.LAYOUTS));
					if (first.isEmpty() || !first.equals(kept)) throw new AssertionError("an outpost was laid out again like a bare village: " + first + ", then " + kept);
				}
				if (poor == 0) throw new AssertionError("no village came out bare in " + MOST + ", so nothing was looked at: " + once);
				if (now.stream().anyMatch(houses -> houses < FEWEST)) throw new AssertionError("a village with hardly a house to hide in: " + now);
			});
		}
	}

	private static List<String> boxes(StructureStart start) {
		return start == null ? List.of() : start.getPieces().stream().map(piece -> piece.getBoundingBox().toString()).toList();
	}

	private static List<String> preset(Holder<Structure> structure) {
		return List.of(structure.unwrapKey().orElseThrow().identifier().toString());
	}

	private static int houses(StructureStart start, Footprint ground) {
		if (start == null) return 0;
		return (int) start.getPieces().stream().filter(piece -> piece instanceof PoolElementStructurePiece part && part.getElement().toString().contains("/houses/")
			&& ground.containsBlock(piece.getBoundingBox().minX(), piece.getBoundingBox().minZ()) && ground.containsBlock(piece.getBoundingBox().maxX(), piece.getBoundingBox().maxZ())).count();
	}
}
