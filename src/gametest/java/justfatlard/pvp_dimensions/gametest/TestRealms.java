package justfatlard.pvp_dimensions.gametest;

import java.util.List;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.PlayerInventoryApi;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

/** What another mod would register at its init, stood in for: one added inventory slot, as Map Plus Plus adds its map's. */
public final class TestRealms implements ModInitializer {
	public static final Identifier POCKET = Identifier.fromNamespaceAndPath("pvp-dimensions-gametest", "pocket");

	@Override
	public void onInitialize() {
		PandoricalApi.playerInventory().registerSlots(POCKET, List.of(new PlayerInventoryApi.SlotEntry(0, 77, 44, stack -> true, null)));
	}
}
