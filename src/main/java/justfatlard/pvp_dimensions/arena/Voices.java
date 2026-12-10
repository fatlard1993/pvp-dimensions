package justfatlard.pvp_dimensions.arena;

import justfatlard.pvp_dimensions.PvpDimensions;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * The arenas' own sounds, composed by Pandorical's clients in {@code assets/pvp-dimensions-justfatlard/composed/}
 * from the game's material and note block sounds, for moments no vanilla sound means: a horn would
 * say a raid, a roar a ravager, a blast an explosion, and none of those is there. A client without
 * Pandorical hears nothing for them.
 */
public final class Voices {
	private Voices() {}

	/** A low brass-like swell and a drum: the game mode has changed. */
	public static final SoundEvent MODE_CHANGE = composed("mode_change");
	/** A giant's grinding wind-up, rising, and the stone thud of its fist meeting the ground. */
	public static final SoundEvent GIANT_WINDUP = composed("giant_windup");
	public static final SoundEvent GIANT_SMASH = composed("giant_smash");

	private static SoundEvent composed(String name) {
		return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(PvpDimensions.MOD_ID, name));
	}
}
