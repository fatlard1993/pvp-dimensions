package justfatlard.pvp_dimensions.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Something another mod layers onto an arena, whatever game it plays: a preset turns it on by id
 * in its {@code rules} list, and the editor offers it as a setting on the Game tab.
 *
 * <p>Declared as a Fabric entrypoint, so the class loads only where PvP Dimensions is, and the mod
 * compiles against this jar without depending on it at runtime:
 *
 * <pre>{@code
 * "entrypoints": { "pvp-dimensions-rule": ["com.example.mymod.LowGravity"] },
 * "suggests": { "pvp-dimensions-justfatlard": "*" }
 * }</pre>
 *
 * <p>Every method runs on the server thread, with the {@link GameRun} of the one arena it is
 * called for. A rule keeps any state of its own by {@link GameRun#id()}, or in {@link GameRun#data()}
 * where it has to outlast a restart.
 */
public interface ArenaRule {
	String ENTRYPOINT = "pvp-dimensions-rule";

	/** Namespaced by the mod that declares it, {@code mymod:low_gravity}; what presets name it by. */
	String id();

	/** What the editor and the menus call it. */
	String name();

	/** One line: what it changes, as the editor's help says it. */
	String about();

	/** Settings of its own, for the editor to offer while it is on: see {@link Setting}. */
	default List<Setting> settings() {
		return List.of();
	}

	/** The fight begins: the ground is made and nobody has been set down on it yet. */
	default void begin(GameRun run) {}

	/** Once a second while it is on. */
	default void tick(GameRun run) {}

	/** A player is set down on the ground: as it begins, or arriving once it has. */
	default void joined(GameRun run, ServerPlayer player) {}

	/** A player is out, their own things already back. */
	default void left(GameRun run, ServerPlayer player) {}

	/**
	 * A player right-clicks a block in the arena, before the game's own handling. Anything but PASS
	 * answers the click and stops it there. Placing a block is this click too, so FAIL keeps one from
	 * being placed.
	 */
	default InteractionResult useBlock(GameRun run, ServerPlayer player, BlockPos pos, InteractionHand hand) {
		return InteractionResult.PASS;
	}

	/**
	 * A player inside hits a mob, another player or any other entity, before the hit lands and before
	 * the arena's own handling. Anything but PASS answers the hit and stops it there: FAIL lands no
	 * blow. Placing a block is a right-click, so a game that refuses one does it in {@link #useBlock}.
	 */
	default InteractionResult hit(GameRun run, ServerPlayer attacker, Entity target) {
		return InteractionResult.PASS;
	}

	/** Whether this block is kept from breaking: by {@code breaker}, or by a blast or a mob when null. */
	default boolean protects(GameRun run, BlockPos pos, @Nullable ServerPlayer breaker) {
		return false;
	}

	/**
	 * A player inside died, already counted. {@code killer} is whoever gets the credit, a trap's
	 * owner included, or null for a fall, a mob or their own hand.
	 */
	default void died(GameRun run, ServerPlayer victim, @Nullable ServerPlayer killer) {}

	/** A player inside who died is back on the ground, set down and kitted out again: not one who is out. */
	default void respawned(GameRun run, ServerPlayer player) {}

	/** A mob on the ground died, the arena's own or any other; {@code killer} as for {@link #died}. */
	default void mobDied(GameRun run, LivingEntity mob, @Nullable ServerPlayer killer) {}

	/**
	 * A player inside says something in chat, before anyone hears it. True keeps it from being
	 * heard: a guess the others must not see, say. The first part to take it stops it there.
	 */
	default boolean chat(GameRun run, ServerPlayer player, String message) {
		return false;
	}

	/** The arena is ending, by a win, by time, or by its host. Its players may still be inside. */
	default void end(GameRun run) {}
}
