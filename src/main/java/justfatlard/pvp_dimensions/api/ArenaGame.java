package justfatlard.pvp_dimensions.api;

import net.minecraft.core.BlockPos;

import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * A whole game another mod brings: what an arena is played for, chosen under "Played for" in the
 * editor the way capture the flag is, with the hooks of an {@link ArenaRule} and the say over who
 * wins.
 *
 * <pre>{@code
 * "entrypoints": { "pvp-dimensions-game": ["com.example.mymod.MyGame"] },
 * "suggests": { "pvp-dimensions-justfatlard": "*" }
 * }</pre>
 *
 * <p>The preset a new arena of it starts from ships in the mod's resources as
 * {@code pvp-dimensions/games/<path of the id>.json}, a preset file like any other (its {@code goal}
 * is {@code "game"} and its {@code game} this id). Without one, a game starts from the defaults.
 *
 * <p>A game with {@link #levels()} is also played alone, by anyone, a level at a time, on the
 * space the demos use: {@code /pvp play <id>}, or the Play button on the mod's page.
 */
public interface ArenaGame extends ArenaRule {
	String ENTRYPOINT = "pvp-dimensions-game";

	/**
	 * Whether names over heads are hidden in its arenas whatever the preset says, for a game where
	 * who's who is the point.
	 */
	default boolean hidesNames() {
		return false;
	}

	/** The item it is shown with in the menus. */
	String icon();

	/** Said to everyone inside as it begins, in place of how a built-in game is said. */
	@Override
	String about();

	/**
	 * How many levels it has, for playing alone a level at a time; 0 for a game that is only ever
	 * started from a preset. A player may start any level up to one past the last they solved.
	 */
	default int levels() {
		return 0;
	}

	/** A level's name, for the list a player picks from. */
	default String levelName(int level) {
		return "Level " + level;
	}

	/** The line for this player in the corner scoreboard and above the hotbar, or null for none. */
	default @Nullable String status(GameRun run, ServerPlayer player) {
		return null;
	}

	/**
	 * What this player is to do now, in one short line of about sixty characters, kept in the corner
	 * scoreboard the whole time; null for none. This is how a game says what it wants: a guide's
	 * dialog is for a player who clicks the guide, and is never opened on one who did not.
	 */
	default @Nullable String hint(GameRun run, ServerPlayer player) {
		return null;
	}

	/**
	 * The arena's time ran out with nobody having won: crown somebody through {@link GameRun} and
	 * say true, or say false for it to end with no clear winner.
	 */
	default boolean timeUp(GameRun run) {
		return false;
	}

	/**
	 * Where this player starts and comes back to, beside their side's own piece of the game: a pen,
	 * a board, a lane. Asked as they are set down when the fight starts, as they join it late and
	 * as they respawn, after {@link ArenaRule#begin}; somewhere to stand is found near it. Null
	 * leaves it to the preset's spawn.
	 */
	default @Nullable BlockPos home(GameRun run, ServerPlayer player) {
		return null;
	}
}
