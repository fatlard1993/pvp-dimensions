package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import justfatlard.pvp_dimensions.world.Footprint;
import justfatlard.pvp_dimensions.world.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jspecify.annotations.Nullable;

/**
 * Where everything put on an arena's ground stands: every base, board, pad, cup and table, the
 * other mods' pieces too, and worldgen's structures, each with a square of the ground to itself.
 * A piece asks for the spot it would like and is given the nearest square nothing else holds,
 * levelled, with the ground as it was kept so the next round can put it back.
 */
public final class Layout {
	private Layout() {}

	/** Room left between two pieces, so a wall of one is never the wall of the next. */
	private static final int GAP = 2;
	/** How far under a yard its ground is kept, as deep as a yard fills. */
	private static final int UNDER = 8;
	/** Kept from the border, as {@link Builds#room} keeps buildings. */
	private static final int MARGIN = 3;

	/**
	 * A square of the ground held by one piece. {@code kept} is what stood there before, for the
	 * next round to put back; a piece never cleared (a structure, the middle wall) keeps nothing.
	 */
	public record Area(String owner, int minX, int minZ, int maxX, int maxZ, int minY, int maxY, boolean guarded, @Nullable List<BlockState> kept) {
		boolean overlaps(int x0, int z0, int x1, int z1, int gap) {
			return x0 <= maxX + gap && x1 >= minX - gap && z0 <= maxZ + gap && z1 >= minZ - gap;
		}

		public boolean contains(BlockPos pos) {
			return pos.getX() >= minX && pos.getX() <= maxX && pos.getZ() >= minZ && pos.getZ() <= maxZ && pos.getY() >= minY && pos.getY() <= maxY;
		}

		/** The middle column of a claimed square, at the height it stands on. */
		public BlockPos middle() {
			return new BlockPos((minX + maxX) / 2, minY + UNDER, (minZ + maxZ) / 2);
		}
	}

	/**
	 * Where a piece was given room: its middle column and the height it stands at, and how far
	 * that is from where it asked, across and up, so a corner worked out for the spot it asked for
	 * can be moved to the one it got.
	 */
	public record Site(int x, int y, int z, int movedX, int movedY, int movedZ) {
		public BlockPos at() {
			return new BlockPos(x, y, z);
		}

		public BlockPos moved(BlockPos asked) {
			return asked.offset(movedX, movedY, movedZ);
		}
	}

	private static final Map<String, List<Area>> areas = new HashMap<>();

	public static List<Area> areas(Arena arena) {
		return List.copyOf(areas.getOrDefault(arena.id, List.of()));
	}

	/**
	 * Room for a piece reaching {@code reach} blocks from its middle and {@code headroom} up: the
	 * free square nearest ({@code x}, {@code z}), searched outward ring by ring, and levelled as
	 * {@code levelling} says. Null where the ground has no room left that size.
	 */
	public static @Nullable Site claim(ServerLevel level, Arena arena, String owner, int x, int z, int reach, int headroom, Levelling levelling, boolean guarded) {
		return claim(level, arena, owner, x, z, reach, headroom, levelling, guarded, 0);
	}

	/**
	 * As {@link #claim}, with the yard levelled {@code rise} blocks over the ground at its middle: for
	 * a piece built at the height of another column than its middle, a goal's mouth before its net,
	 * so the yard is levelled where the piece stands.
	 */
	static @Nullable Site claim(ServerLevel level, Arena arena, String owner, int x, int z, int reach, int headroom, Levelling levelling, boolean guarded, int rise) {
		Footprint footprint = arena.footprint();
		List<Area> taken = areas.computeIfAbsent(arena.id, id -> new ArrayList<>());
		int far = footprint.width() / 2;
		for (int ring = 0; ring <= far; ring++) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
					int cx = x + dx;
					int cz = z + dz;
					if (!fits(arena, taken, cx, cz, reach)) continue;
					int y = Builds.ground(level, arena, cx, cz);
					int askedY = Builds.ground(level, arena, x, z);
					take(level, taken, owner, cx, y + rise, cz, reach, headroom, levelling, guarded);
					return new Site(cx, y, cz, dx, y - askedY, dz);
				}
			}
		}
		return null;
	}

	/**
	 * The square asked for, at height {@code y}, whatever already holds it: for a piece that has to
	 * stand somewhere where {@link #claim} found no room. It still holds its square, so the pieces
	 * after it keep off it, and its ground is still put back.
	 */
	static void squeeze(ServerLevel level, Arena arena, String owner, int x, int y, int z, int reach, int headroom, Levelling levelling) {
		take(level, areas.computeIfAbsent(arena.id, id -> new ArrayList<>()), owner, x, y, z, reach, headroom, levelling, false);
	}

	private static void take(ServerLevel level, List<Area> taken, String owner, int x, int y, int z, int reach, int headroom, Levelling levelling, boolean guarded) {
		taken.add(keep(level, new Area(owner, x - reach, z - reach, x + reach, z + reach, y - UNDER, y + headroom, guarded, null)));
		if (levelling != Levelling.NONE) Builds.yard(level, x, y, z, reach, headroom, levelling == Levelling.LAND);
	}

	/** How a claimed square's ground is made ready. */
	public enum Levelling {
		/** Left as it stands. */
		NONE,
		/** Land levelled; open water left as water, cleared over. */
		LAND,
		/** Levelled throughout, a pad of ground laid over any water. */
		ALL
	}

	/** The piece held under this name, or null. */
	public static @Nullable Area find(Arena arena, String owner) {
		for (Area area : areas.getOrDefault(arena.id, List.of())) if (area.owner().equals(owner)) return area;
		return null;
	}

	/** A piece taken up before the round is over: its ground put back and its square free again. */
	public static void release(ServerLevel level, Arena arena, String owner) {
		List<Area> taken = areas.get(arena.id);
		if (taken == null) return;
		for (int i = taken.size() - 1; i >= 0; i--) {
			Area area = taken.get(i);
			if (!area.owner().equals(owner)) continue;
			putBack(level, area);
			taken.remove(i);
		}
	}

	/** Holds a strip of the ground nothing may be built on, never cleared: a wall down the middle. */
	public static void hold(Arena arena, String owner, int minX, int minZ, int maxX, int maxZ) {
		List<Area> taken = areas.computeIfAbsent(arena.id, id -> new ArrayList<>());
		if (taken.stream().anyMatch(area -> area.owner().equals(owner) && area.minX() == minX && area.minZ() == minZ)) return;
		taken.add(new Area(owner, minX, minZ, maxX, maxZ, Integer.MIN_VALUE, Integer.MAX_VALUE, false, null));
	}

	/** Whether a square this wide round this column is clear of walls, the border and every piece already down. */
	private static boolean fits(Arena arena, List<Area> taken, int cx, int cz, int reach) {
		Footprint footprint = arena.footprint();
		Terrain terrain = footprint.terrain();
		int x0 = cx - reach;
		int z0 = cz - reach;
		int x1 = cx + reach;
		int z1 = cz + reach;
		if (x0 < footprint.minX() + MARGIN || x1 >= footprint.maxX() - MARGIN || z0 < footprint.minZ() + MARGIN || z1 >= footprint.maxZ() - MARGIN) return false;
		for (Area area : taken) if (area.overlaps(x0, z0, x1, z1, GAP)) return false;
		// Walls are checked along the square's edge and through its middle: a division wall runs right across.
		for (int i = -reach; i <= reach; i++) {
			if (terrain.wallAt(footprint, cx + i, cz) != null || terrain.wallAt(footprint, cx, cz + i) != null) return false;
			if (terrain.wallAt(footprint, cx + i, z0) != null || terrain.wallAt(footprint, cx + i, z1) != null) return false;
			if (terrain.wallAt(footprint, x0, cz + i) != null || terrain.wallAt(footprint, x1, cz + i) != null) return false;
		}
		return true;
	}

	/** The area with what stands in it now, to be put back. */
	private static Area keep(ServerLevel level, Area area) {
		List<BlockState> kept = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = area.minY(); y <= area.maxY(); y++) {
			for (int x = area.minX(); x <= area.maxX(); x++) {
				for (int z = area.minZ(); z <= area.maxZ(); z++) kept.add(level.getBlockState(pos.set(x, y, z)));
			}
		}
		return new Area(area.owner(), area.minX(), area.minZ(), area.maxX(), area.maxZ(), area.minY(), area.maxY(), area.guarded(), kept);
	}

	/**
	 * Worldgen's structures on the ground hold theirs from the start, so no piece is built through
	 * a village. Read from the chunks' structure starts once the ground is made.
	 */
	static void structures(ServerLevel level, Arena arena) {
		Footprint footprint = arena.footprint();
		List<Area> taken = areas.computeIfAbsent(arena.id, id -> new ArrayList<>());
		// Held for good, they are still held from the round before.
		if (taken.stream().anyMatch(area -> area.owner().equals("structure"))) return;
		for (int cx = footprint.minChunkX(); cx < footprint.minChunkX() + footprint.chunks(); cx++) {
			for (int cz = footprint.minChunkZ(); cz < footprint.minChunkZ() + footprint.chunks(); cz++) {
				for (StructureStart start : level.getChunk(cx, cz).getAllStarts().values()) {
					BoundingBox box = start.getBoundingBox();
					taken.add(new Area("structure", box.minX(), box.minZ(), box.maxX(), box.maxZ(), box.minY(), box.maxY(), false, null));
				}
			}
		}
	}

	/** Whether a guarded piece holds this block. */
	/** Whether a guarded piece holds this block: what it was built with, never what a player put down in it. */
	static boolean guards(Arena arena, BlockPos pos) {
		for (Area area : areas.getOrDefault(arena.id, List.of())) {
			if (area.guarded() && area.contains(pos)) return !Traps.byPlayer(arena, pos);
		}
		return false;
	}

	/**
	 * Every piece taken away and the ground under it put back as it was, last first, for a round
	 * to build afresh. What is held for good stays held.
	 */
	static void clear(ServerLevel level, Arena arena) {
		List<Area> taken = areas.get(arena.id);
		if (taken == null) return;
		for (int i = taken.size() - 1; i >= 0; i--) {
			Area area = taken.get(i);
			if (area.kept() == null) continue;
			putBack(level, area);
			taken.remove(i);
		}
	}

	private static void putBack(ServerLevel level, Area area) {
		if (area.kept() == null) return;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int n = 0;
		for (int y = area.minY(); y <= area.maxY(); y++) {
			for (int x = area.minX(); x <= area.maxX(); x++) {
				for (int z = area.minZ(); z <= area.maxZ(); z++) {
					BlockState was = area.kept().get(n++);
					if (level.getBlockState(pos.set(x, y, z)) != was) level.setBlock(pos, was, Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/**
	 * The pieces as the arena saves them, each with the ground it stands on as it was, so a round
	 * after a restart still puts the ground back. A kept square is a palette of the states in it
	 * and an index into that palette for every block.
	 */
	static ListTag save(Arena arena) {
		ListTag list = new ListTag();
		for (Area area : areas.getOrDefault(arena.id, List.of())) {
			CompoundTag tag = new CompoundTag();
			tag.putString("owner", area.owner());
			tag.putIntArray("box", new int[] {area.minX(), area.minZ(), area.maxX(), area.maxZ(), area.minY(), area.maxY()});
			tag.putBoolean("guarded", area.guarded());
			if (area.kept() != null) {
				List<BlockState> palette = new ArrayList<>();
				Map<BlockState, Integer> index = new HashMap<>();
				int[] blocks = new int[area.kept().size()];
				for (int i = 0; i < blocks.length; i++) {
					BlockState state = area.kept().get(i);
					blocks[i] = index.computeIfAbsent(state, added -> {
						palette.add(added);
						return palette.size() - 1;
					});
				}
				ListTag states = new ListTag();
				for (BlockState state : palette) states.add(NbtUtils.writeBlockState(state));
				tag.put("palette", states);
				tag.putIntArray("blocks", blocks);
			}
			list.add(tag);
		}
		return list;
	}

	static void load(Arena arena, ListTag list) {
		if (list.isEmpty()) return;
		List<Area> taken = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = list.getCompoundOrEmpty(i);
			int[] box = tag.getIntArray("box").orElse(new int[0]);
			if (box.length != 6) continue;
			List<BlockState> kept = null;
			if (tag.contains("palette")) {
				ListTag states = tag.getListOrEmpty("palette");
				List<BlockState> palette = new ArrayList<>();
				for (int s = 0; s < states.size(); s++) palette.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, states.getCompoundOrEmpty(s)));
				int[] blocks = tag.getIntArray("blocks").orElse(new int[0]);
				kept = new ArrayList<>(blocks.length);
				for (int block : blocks) kept.add(block >= 0 && block < palette.size() ? palette.get(block) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
				// A square whose blocks no longer fill it would put the ground back crooked: held, never restored.
				if (kept.size() != (box[2] - box[0] + 1) * (box[3] - box[1] + 1) * (box[5] - box[4] + 1)) kept = null;
			}
			taken.add(new Area(tag.getStringOr("owner", "?"), box[0], box[1], box[2], box[3], box[4], box[5], tag.getBooleanOr("guarded", false), kept));
		}
		areas.put(arena.id, taken);
	}

	static void forget(Arena arena) {
		areas.remove(arena.id);
	}

	/** The world is closed, and saved: the next one opened numbers its arenas from the start again. */
	public static void clearAll() {
		areas.clear();
	}
}
