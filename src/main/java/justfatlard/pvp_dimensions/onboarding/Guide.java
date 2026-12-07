package justfatlard.pvp_dimensions.onboarding;

import org.jspecify.annotations.Nullable;

/**
 * Who meets a player in a demo, where npcd is installed: an NPC in the mod's own look, who explains the
 * demo on a dialog and hands over its kit. From the {@code "guide"} block of the demo's file, everything
 * in it optional:
 *
 * <pre>
 * "guide": {"name": "Captain Rook", "disguise": "minecraft:pillager"}
 * "guide": {"name": "Tinker Tess", "slim": true, "model": "minicraft:tinker", "texture": "minicraft:textures/entity/tinker.png", "scale": 0.9}
 * </pre>
 *
 * with the skin, if the mod has one, beside the file as {@code pvp-dimensions/demo-guide.png}.
 *
 * @param name    what the guide is called; "the mod's guide" without one
 * @param skin    a skin image, PNG, or null for the NPC's own
 * @param model   an entity model (Pandorical's), drawn on Pandorical clients in place of the player shape
 * @param texture the model's texture, or null for its own
 * @param disguise a mob the guide is drawn as on Pandorical clients ({@code minecraft:villager}), over any model
 */
public record Guide(String name, byte @Nullable [] skin, boolean slim, @Nullable String model, @Nullable String texture, float scale,
		@Nullable String disguise) {

	/** The guide a demo has when it names none: called after the mod, dressed as npcd dresses anybody. */
	public static Guide plain(String modName) {
		return new Guide(modName + " guide", null, false, null, null, 1F, null);
	}
}
