package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import java.util.Set;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.PlayerInventoryApi;
import justfatlard.pandorical.api.RealmApi;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * What other mods would register at their init, stood in for: the test datapack's workshop, told to
 * Pandorical as a realm that holds a player's things (not doors-only, so a test can teleport in and
 * out of it), and one added inventory slot, as Map Plus Plus adds its map's.
 */
public final class TestRealms implements ModInitializer {
	public static final ResourceKey<Level> WORKSHOP = ResourceKey.create(Registries.DIMENSION,
		Identifier.fromNamespaceAndPath("minicraft-justfatlard", "workshop_standin"));
	public static final Identifier POCKET = Identifier.fromNamespaceAndPath("pvp-dimensions-gametest", "pocket");

	@Override
	public void onInitialize() {
		PandoricalApi.realms().register(RealmApi.Realm.covering(Identifier.fromNamespaceAndPath("pvp-dimensions-gametest", "workshop_standin"),
			Component.literal("the stand-in workshop"), Set.of(WORKSHOP), RealmApi.Trait.HOLDS_PACK));
		PandoricalApi.playerInventory().registerSlots(POCKET, List.of(new PlayerInventoryApi.SlotEntry(0, 77, 44, stack -> true, null)));
	}
}
