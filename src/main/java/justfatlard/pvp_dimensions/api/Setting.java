package justfatlard.pvp_dimensions.api;

import java.util.List;

/**
 * A setting of a rule's or a game's own, set in the editor beside the built-in ones: shown on the
 * Game tab while its rule is on or its game is chosen, saved in the preset, and read in play
 * through {@link GameRun#toggle}, {@link GameRun#number} and {@link GameRun#choice}.
 *
 * <p>Its key is namespaced by the mod that declares it, {@code mymod:rise_every}, and is what the
 * preset file keeps its value under. A game keeps its settings as constants and returns them from
 * {@link ArenaRule#settings()}:
 *
 * <pre>{@code
 * static final Setting.Number RISE = new Setting.Number("mymod:rise_every", "Lava rises every",
 *     "How long the floor stays put before the lava takes another block", 60, 10, 300, 10, "seconds");
 * }</pre>
 */
public sealed interface Setting {
	String key();

	/** What the editor calls it. */
	String label();

	/** One line on what it changes. */
	String help();

	/** On or off. */
	record Toggle(String key, String label, String help, boolean byDefault) implements Setting {}

	/**
	 * A whole number from {@code min} to {@code max} in steps of {@code step}, shown with its
	 * {@code unit} after it ({@code "seconds"}), or alone when the unit is empty.
	 */
	record Number(String key, String label, String help, int byDefault, int min, int max, int step, String unit) implements Setting {
		public Number {
			if (step <= 0 || min > max || byDefault < min || byDefault > max) throw new IllegalArgumentException(key + ": " + min + " to " + max + " by " + step + ", " + byDefault + " by default");
		}
	}

	/** One of a list, each with the value the preset keeps and the words the editor shows. */
	record Choice(String key, String label, String help, String byDefault, List<Option> options) implements Setting {
		public Choice {
			options = List.copyOf(options);
			if (options.stream().noneMatch(option -> option.value().equals(byDefault))) throw new IllegalArgumentException(key + ": " + byDefault + " is not one of its options");
		}

		public record Option(String value, String label) {}
	}
}
