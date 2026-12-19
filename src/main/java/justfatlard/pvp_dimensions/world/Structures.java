package justfatlard.pvp_dimensions.world;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * Which of worldgen's structures an arena gets, and how: villages, ruins, outposts and whatever
 * other mods add, named by id or by {@code #tag}.
 *
 * @param mode   none; scattered as worldgen spaces them, which in a few chunks of ground is often
 *               none at all; or placed, each chosen one stood on the ground once, for certain
 * @param chosen ids and {@code #tags}; scattering with none chosen scatters whatever fits the biome
 * @param seed   the arena's own, so a restart places what it placed before
 */
public record Structures(Mode mode, List<String> chosen, long seed) {
	public enum Mode { OFF, SCATTER, PLACE }

	public static final Structures NONE = new Structures(Mode.OFF, List.of(), 0L);

	public Structures {
		chosen = List.copyOf(chosen);
	}

	public boolean on() {
		return mode != Mode.OFF && (mode == Mode.SCATTER || !chosen.isEmpty());
	}

	/** Whether this structure is one of the chosen, by its id or a tag it is in; anything, scattering with none chosen. */
	public boolean picks(Holder<Structure> structure) {
		if (chosen.isEmpty()) return mode == Mode.SCATTER;
		for (String name : chosen) {
			if (name.startsWith("#")) {
				Identifier tag = Identifier.tryParse(name.substring(1));
				if (tag != null && structure.is(TagKey.create(Registries.STRUCTURE, tag))) return true;
			} else if (structure.unwrapKey().map(key -> key.identifier().toString().equals(name)).orElse(false)) {
				return true;
			}
		}
		return false;
	}

	/** Every structure that answers to the chosen names, each once, in the order they were chosen. */
	public List<Holder<Structure>> placed(HolderGetter.Provider registries) {
		List<Holder<Structure>> found = new ArrayList<>();
		HolderGetter<Structure> all = registries.lookupOrThrow(Registries.STRUCTURE);
		for (String name : chosen) {
			if (name.startsWith("#")) {
				Identifier tag = Identifier.tryParse(name.substring(1));
				if (tag == null) continue;
				all.get(TagKey.create(Registries.STRUCTURE, tag)).ifPresent(set -> {
					// One of a tag, not all of it: a tag of villages means a village.
					List<Holder<Structure>> members = set.stream().toList();
					if (!members.isEmpty()) add(found, members.get((int) Math.floorMod(seed + found.size(), (long) members.size())));
				});
			} else {
				Identifier id = Identifier.tryParse(name);
				if (id != null) all.get(ResourceKey.create(Registries.STRUCTURE, id)).ifPresent(holder -> add(found, holder));
			}
		}
		return found;
	}

	private static void add(List<Holder<Structure>> found, Holder<Structure> structure) {
		if (!found.contains(structure)) found.add(structure);
	}

	/**
	 * The chunk each placed structure starts in, spread round a ring at three tenths of the way
	 * out, where the middle stays clear for the games that build there; on ground too small for a
	 * ring, the middle.
	 */
	public List<ChunkPos> spots(Footprint footprint, int count) {
		List<ChunkPos> spots = new ArrayList<>();
		int chunks = footprint.chunks();
		double middle = chunks / 2.0;
		double radius = chunks < 4 ? 0 : chunks * 0.3;
		double start = Math.floorMod(seed, 360L) * Math.PI / 180.0;
		for (int i = 0; i < count; i++) {
			double angle = start + i * 2 * Math.PI / Math.max(1, count);
			int x = (int) Math.floor(middle + Math.cos(angle) * radius);
			int z = (int) Math.floor(middle + Math.sin(angle) * radius);
			x = Math.clamp(x, 0, chunks - 1);
			z = Math.clamp(z, 0, chunks - 1);
			spots.add(new ChunkPos(footprint.minChunkX() + x, footprint.minChunkZ() + z));
		}
		return spots;
	}
}
