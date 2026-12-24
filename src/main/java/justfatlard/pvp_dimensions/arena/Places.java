package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * The three arena dimensions and the plots in them.
 *
 * <p>Dimensions are made when a world loads and not after, so there is one per kind of sky, and
 * every arena of that kind gets a plot of its own in it, a couple of thousand blocks from the
 * next: far past anyone's view distance, and aligned to the game's region files, so a finished
 * arena's plot can be deleted file by file while the server is down.
 */
public final class Places {
	private Places() {}

	public static final ResourceKey<Level> OVERWORLD = key("overworld");
	public static final ResourceKey<Level> NETHER = key("nether");
	public static final ResourceKey<Level> END = key("end");

	/** Four region files across. An arena is at most thirty-two chunks, one region file. */
	public static final int SPACING = 2048;
	private static final int PER_ROW = 256;
	/**
	 * Where the plots start. Clear of the middle, which matters in the end, where the ground
	 * within a thousand blocks of the middle is the main island and the empty ring around it.
	 */
	private static final int OFFSET = 4 * SPACING;

	private static ResourceKey<Level> key(String path) {
		return ResourceKey.create(Registries.DIMENSION, PvpDimensions.id(path));
	}

	public static boolean isArena(ResourceKey<Level> dimension) {
		return dimension.equals(OVERWORLD) || dimension.equals(NETHER) || dimension.equals(END);
	}

	/** The realm the three arena dimensions are, registered with Pandorical at init. */
	public static final java.util.Set<ResourceKey<Level>> ALL = java.util.Set.of(OVERWORLD, NETHER, END);

	/**
	 * Whether this level is another mod's world that holds the player's own things (a classroom, a
	 * workshop, a dream), by Pandorical's map of realms. Going in from there would put that mod's
	 * pack aside as theirs, and the trip out of its dimension would make it hand the real one back
	 * inside the arena, for the way out to clear.
	 */
	public static boolean heldElsewhere(Level level) {
		if (isArena(level.dimension())) return false;
		return justfatlard.pandorical.api.PandoricalApi.realms().has(level, justfatlard.pandorical.api.RealmApi.Trait.HOLDS_PACK);
	}

	public static ResourceKey<Level> forWorld(Preset.World world) {
		return switch (world) {
			case OVERWORLD -> OVERWORLD;
			case NETHER -> NETHER;
			case END -> END;
		};
	}

	/** The west edge of a plot's cell, in blocks. */
	public static int cellX(int plot) {
		return OFFSET + (plot % PER_ROW) * SPACING;
	}

	public static int cellZ(int plot) {
		return OFFSET + (plot / PER_ROW) * SPACING;
	}

	public static int centerX(int plot) {
		return cellX(plot) + SPACING / 2;
	}

	public static int centerZ(int plot) {
		return cellZ(plot) + SPACING / 2;
	}

	/** A rectangle of blocks, every edge inclusive. */
	public record Ground(int minX, int minZ, int maxX, int maxZ) {
		public boolean contains(int x, int z) {
			return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
		}
	}

	private static final int WORLD_EDGE = 30_000_000;

	/** All of a dimension but these plots' whole cells: the world in strips west to east, each broken where a cell is. */
	public static List<Ground> outsideCells(Collection<Integer> plots) {
		SortedMap<Integer, SortedSet<Integer>> columns = new TreeMap<>();
		for (int plot : plots) columns.computeIfAbsent(cellX(plot), x -> new TreeSet<>()).add(cellZ(plot));
		List<Ground> outside = new ArrayList<>();
		int west = -WORLD_EDGE;
		for (Map.Entry<Integer, SortedSet<Integer>> column : columns.entrySet()) {
			int x = column.getKey(), east = x + SPACING - 1;
			if (west < x) outside.add(new Ground(west, -WORLD_EDGE, x - 1, WORLD_EDGE));
			int north = -WORLD_EDGE;
			for (int z : column.getValue()) {
				if (north < z) outside.add(new Ground(x, north, east, z - 1));
				north = z + SPACING;
			}
			outside.add(new Ground(x, north, east, WORLD_EDGE));
			west = x + SPACING;
		}
		outside.add(new Ground(west, -WORLD_EDGE, WORLD_EDGE, WORLD_EDGE));
		return outside;
	}
}
