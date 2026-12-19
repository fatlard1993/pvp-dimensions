package justfatlard.pvp_dimensions.api;

/**
 * Ground another mod shapes: islands in the sky, a castle's site, a sunken wreck. Chosen in the
 * editor under "Shaped by" on the Arena tab, it works on the ground once it is made and before
 * anyone is let in, a slice a tick, through the same {@link GameRun} a rule gets.
 *
 * <pre>{@code
 * "entrypoints": { "pvp-dimensions-ground": ["com.example.mymod.SkyIslands"] },
 * "suggests": { "pvp-dimensions-justfatlard": "*" }
 * }</pre>
 *
 * <p>Ground that is only ever the same blocks needs no code: a saved terrain shipped in the mod's
 * jar as {@code pvp-dimensions/ground/<name>/} (the folder {@code /pvp terrain save} writes) is
 * offered among the saved terrains as {@code <modid>-<name>}.
 */
public interface ArenaGround {
	String ENTRYPOINT = "pvp-dimensions-ground";

	/** Namespaced by the mod that declares it, {@code mymod:sky_islands}; what presets name it by. */
	String id();

	/** What the editor calls it. */
	String name();

	/** One line: what the ground becomes. */
	String about();

	/**
	 * True to start from nothing at all: on flat ground the plot is left empty for this to build
	 * on, at the height flat ground would stand. False to work on whatever the preset generated.
	 */
	default boolean onNothing() {
		return false;
	}

	/**
	 * One slice of the work, from step 0 up, called a tick at a time until it says it is done.
	 * Keep a slice small (a few thousand blocks): the server waits on it.
	 */
	boolean shape(GameRun run, int step);
}
