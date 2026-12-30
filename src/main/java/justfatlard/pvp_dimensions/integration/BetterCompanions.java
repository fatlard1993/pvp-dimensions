package justfatlard.pvp_dimensions.integration;

import java.lang.reflect.Method;
import justfatlard.pvp_dimensions.PvpDimensions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Better Companions, where it is installed: it tames animals the game cannot, and only it knows whose
 * they are. By name and reflection, so neither mod needs the other.
 */
public final class BetterCompanions {
	private BetterCompanions() {}

	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("better-companions-justfatlard");
	private static final @Nullable Method HAS_OWNER = INSTALLED ? find() : null;

	private static @Nullable Method find() {
		try {
			return Class.forName("justfatlard.better_companions.Companions").getMethod("hasOwner", Entity.class);
		} catch (ReflectiveOperationException | LinkageError e) {
			PvpDimensions.LOGGER.warn("This Better Companions can't be asked whose an animal is; every animal in an arena is taken for a pet", e);
			return null;
		}
	}

	/** Whether it is somebody's companion. Where Better Companions can't answer, yes: a pet is never cleared on a guess. */
	public static boolean owned(Entity entity) {
		if (!INSTALLED) return false;
		if (HAS_OWNER == null) return true;
		try {
			return (boolean) HAS_OWNER.invoke(null, entity);
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}
}
