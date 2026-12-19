package justfatlard.pvp_dimensions.api;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * One running arena, as an {@link ArenaRule} or {@link ArenaGame} sees it: where it is, who is in
 * it, and the parts of the arena a game is built from, so a game from another mod ends, crowns,
 * remembers and guides the way the built-in ones do.
 */
public interface GameRun {
	/** The arena's own id, the same for its whole life and different from every other arena's. */
	String id();

	ServerLevel level();

	/** Everyone inside and online, watchers left out. */
	List<ServerPlayer> players();

	/** Whether it is one player's, started by {@code /pvp play} rather than from a preset. */
	boolean alone();

	/** The level it was started at, from 1; 0 for a game played from a preset. */
	int firstLevel();

	/** The middle of the ground, at the height people stand on it. */
	BlockPos center();

	/** A spot measured from the ground's north-west corner, as {@link DemoRun#at} measures it. */
	BlockPos at(int east, int y, int south);

	/** How wide the ground is, east to west and north to south alike. */
	int width();

	/** The player's team, from 0, or -1 without teams. */
	int team(ServerPlayer player);

	/**
	 * What the game keeps that has to outlast a restart: saved with the arena, as it is when the
	 * world saves. Rules and games share it, so each keeps to keys of its own.
	 */
	CompoundTag data();

	/** Said to everyone inside. */
	void tell(String words);

	// --- The ground ---

	/**
	 * Room on the ground for something the game builds, reaching {@code reach} blocks every way
	 * from its middle and {@code headroom} up: the free square nearest the spot asked for, clear of
	 * the bases, boards, structures and every other mod's pieces, its land levelled flat. Open
	 * water is left as water, cleared over, and the height returned is just above it. Its ground is put
	 * back between rounds. A {@code guarded} piece cannot be broken. Returns its middle at the
	 * height it stands on, or null where there is no room that size left.
	 */
	@Nullable BlockPos place(String name, int east, int south, int reach, int headroom, boolean guarded);

	// --- Settings ---

	/** This arena's value of a {@link Setting} its rule or game declares: what the preset says, or its default. */
	boolean toggle(Setting.Toggle setting);

	int number(Setting.Number setting);

	String choice(Setting.Choice setting);

	// --- Winning and ending ---

	/** This player has won it: the title, the prize, and a few seconds to take it in before the arena closes. */
	void winPlayer(ServerPlayer player, String how);

	/** This team has won it. */
	void winTeam(int team, String how);

	/** Everyone inside has won it together. */
	void winTogether(String how);

	/** Over now, with no winner, for this reason, said to everyone inside. */
	void end(String why);

	// --- Levels ---

	/** How many levels of this game the player has solved, counted from the first, across every visit. */
	int solved(ServerPlayer player);

	/** The player has solved this level: kept, and the next one theirs to start. */
	void solve(ServerPlayer player, int level);

	// --- Guides ---

	/**
	 * Someone to stand in the arena and talk to players, one of Pandorical's NPCs: gone when the
	 * arena ends or the server stops. Players without Pandorical's screens read what it says in chat
	 * and answer with chat buttons.
	 *
	 * @param name     what it is called
	 * @param disguise a mob it is drawn as on Pandorical clients ({@code minecraft:villager}), or null
	 * @param clicked  what happens when a player right-clicks it
	 */
	Guide guide(String name, @Nullable String disguise, BlockPos at, float yaw, Consumer<ServerPlayer> clicked);

	/** A guide standing in an arena. */
	interface Guide {
		/**
		 * Says {@code text} to {@code player}, on a dialog with a button for each choice, or in chat
		 * with a button for each; {@code answered} hears the index of the one pressed.
		 */
		void say(ServerPlayer player, String text, List<String> choices, Answer answered);

		/** Says {@code text} with only a button to close it. */
		default void say(ServerPlayer player, String text) {
			say(player, text, List.of(), (who, choice) -> {});
		}

		void moveTo(BlockPos at, float yaw);

		/** Whether it is still standing: a guide is gone once its arena ends, or the server stopped. */
		boolean here();

		void remove();
	}

	interface Answer {
		void answered(ServerPlayer player, int choice);
	}
}
