package justfatlard.pvp_dimensions.world;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Islands floating in the void: a ring of them, one for each player or team, and one in the
 * middle if the preset has it. Worked out once when the arena is made, from the arena itself, so
 * a restart rebuilds the same islands; read from the worldgen threads after.
 *
 * <p>Each is the flat ground's own surface, cut round and hanging down in a rough cone of rock,
 * its edge wobbling so no two look turned on a lathe.
 *
 * @param ring   the islands round the ring, in order: the first is team 0's or the first player's
 * @param middle the island in the middle, or null for none
 * @param topY   the height of the flat ground the islands are cut from
 */
public record Islands(List<Island> ring, @Nullable Island middle, int topY) {
	/** One island: its middle, how far it reaches, and what its edge wobbles by. */
	public record Island(int x, int z, int radius, long seed) {
		/** How far down the rock hangs under this column, or -1 where the column is open air. */
		int depthAt(int columnX, int columnZ) {
			int dx = columnX - x;
			int dz = columnZ - z;
			double distance = Math.sqrt(dx * dx + dz * dz);
			if (distance > radius + 2) return -1;
			double angle = Math.atan2(dz, dx);
			double edge = radius * (1 + 0.12 * Math.sin(3 * angle + (seed & 63)) + 0.08 * Math.sin(5 * angle + ((seed >> 6) & 63)));
			if (distance > edge) return -1;
			double inward = 1 - distance / edge;
			int jitter = (int) (mix(seed, columnX, columnZ) & 1);
			return 1 + (int) Math.round(inward * inward * radius * 1.6) + jitter;
		}
	}

	/** How far out from the middle the ring stands, as a share of the arena's width: where team bases stand. */
	public static final double RING = 0.3;
	/** Kept between an island's edge and the arena's, and between two islands. */
	private static final int GAP = 4;

	/**
	 * Where the islands go on ground this wide.
	 *
	 * @param count  islands round the ring
	 * @param radius how far each reaches from its middle, before it is shrunk to fit
	 * @param angles where round the ring each one sits, in radians
	 */
	public static Islands of(int minX, int minZ, int width, int count, int radius, double[] angles, boolean middle, int topY, long seed) {
		double ringRadius = width * RING;
		// Shrunk to fit: no island reaches its neighbour, the border, or the middle one.
		double chord = count > 1 ? 2 * ringRadius * Math.sin(Math.PI / count) : width;
		int fits = (int) Math.min(chord / 2 - GAP / 2.0, width / 2.0 - ringRadius - GAP);
		int r = Math.max(2, Math.min(radius, fits));
		int middleRadius = Math.max(2, Math.min(radius * 3 / 2, (int) (ringRadius - r - GAP)));
		double centerX = minX + width / 2.0;
		double centerZ = minZ + width / 2.0;
		List<Island> ring = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			int x = (int) Math.floor(centerX + Math.cos(angles[i]) * ringRadius);
			int z = (int) Math.floor(centerZ + Math.sin(angles[i]) * ringRadius);
			ring.add(new Island(x, z, r, mix(seed, i, 7)));
		}
		Island mid = middle ? new Island((int) Math.floor(centerX), (int) Math.floor(centerZ), middleRadius, mix(seed, -1, 11)) : null;
		return new Islands(List.copyOf(ring), mid, topY);
	}

	/** How far down the ground under this column goes, or -1 for none: the deepest island here. */
	public int depthAt(int x, int z) {
		int depth = middle != null ? middle.depthAt(x, z) : -1;
		for (Island island : ring) depth = Math.max(depth, island.depthAt(x, z));
		return depth;
	}

	public boolean land(int x, int z) {
		return depthAt(x, z) >= 0;
	}

	private static long mix(long seed, int a, int b) {
		long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
		h ^= h >>> 33;
		h *= 0xFF51AFD7ED558CCDL;
		h ^= h >>> 33;
		return h;
	}
}
