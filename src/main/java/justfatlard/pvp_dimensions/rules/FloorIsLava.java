package justfatlard.pvp_dimensions.rules;

import java.util.List;

import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.api.ArenaRule;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.api.Setting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lava comes up through the ground a layer at a time, and the way to stay standing is to climb.
 * One of the arena's own rules, offered through the same entrypoint other mods' rules come by.
 */
public final class FloorIsLava implements ArenaRule {
	public static final String ID = PvpDimensions.MOD_ID + ":floor_is_lava";
	/** The id it had while Lava Walker brought it, which older presets still name. */
	public static final String WAS = "lava-walker:floor_is_lava";

	public static final Setting.Number EVERY = new Setting.Number(PvpDimensions.MOD_ID + ":rise_every", "Lava rises every",
		"How long the lava keeps still before it comes up another block", 30, 10, 120, 5, "seconds");
	public static final Setting.Number HIGHEST = new Setting.Number(PvpDimensions.MOD_ID + ":rise_to", "Lava stops",
		"How many blocks above the middle of the ground the lava stops at", 24, 4, 64, 4, "blocks up");

	/** The y the lava has filled up to, kept with the arena so a restart picks up where it was. */
	public static final String LAYER = PvpDimensions.MOD_ID + ":lava_layer";
	private static final String WAITED = PvpDimensions.MOD_ID + ":lava_waited";
	/** How far under the middle of the ground the lava starts, so the first rise fills the low ground first. */
	private static final int START_BELOW = 6;

	/**
	 * A preset saved while Lava Walker brought this rule: it names this rule now, its two settings
	 * under their new keys. True where its boots were on, for them to go in its kits instead.
	 */
	public static boolean carryOver(justfatlard.pvp_dimensions.preset.Preset preset) {
		int at = preset.rules.indexOf(WAS);
		if (at < 0) return false;
		preset.rules.remove(at);
		if (!preset.rules.contains(ID)) preset.rules.add(at, ID);
		boolean boots = !"false".equals(preset.settings.remove("lava-walker:boots"));
		String every = preset.settings.remove("lava-walker:rise_every");
		if (every != null) preset.settings.putIfAbsent(EVERY.key(), every);
		String highest = preset.settings.remove("lava-walker:rise_to");
		if (highest != null) preset.settings.putIfAbsent(HIGHEST.key(), highest);
		return boots;
	}

	/** Lava Walker's enchantment, where that mod is installed. */
	public static final net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> LAVA_WALKER =
		net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENCHANTMENT,
			net.minecraft.resources.Identifier.fromNamespaceAndPath("lava-walker", "lava_walker"));

	/** Iron boots with Lava Walker on the feet of every kit the preset sets players down in; nothing without that mod. */
	public static void shoe(justfatlard.pvp_dimensions.preset.Preset preset, net.minecraft.core.HolderLookup.Provider registries) {
		var enchantment = registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).get(LAVA_WALKER);
		if (enchantment.isEmpty()) return;
		List<justfatlard.pvp_dimensions.preset.Kit> kits = new java.util.ArrayList<>();
		kits.add(preset.entryKit);
		for (var loadout : preset.loadouts) kits.add(loadout.kit);
		for (var kit : kits) {
			net.minecraft.world.item.ItemStack boots = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS);
			boots.enchant(enchantment.get(), 1);
			kit.put(justfatlard.pvp_dimensions.preset.Kit.FEET, boots);
		}
	}

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "The floor is lava";
	}

	@Override
	public String about() {
		return "Lava comes up through the ground a block at a time: climb";
	}

	@Override
	public List<Setting> settings() {
		return List.of(EVERY, HIGHEST);
	}

	@Override
	public void begin(GameRun run) {
		run.data().putInt(LAYER, run.center().getY() - START_BELOW);
		run.data().putInt(WAITED, 0);
		run.tell("The floor is lava: it rises a block every " + run.number(EVERY) + " seconds");
	}

	@Override
	public void tick(GameRun run) {
		// An arena mid-round when the rule was Lava Walker's kept how high it had come under its key.
		int layer = run.data().getIntOr(LAYER, run.data().getIntOr("lava-walker:layer", run.center().getY() - START_BELOW));
		int top = run.center().getY() + run.number(HIGHEST);
		if (layer >= top) return;
		int waited = run.data().getIntOr(WAITED, 0) + 1;
		int every = run.number(EVERY);
		if (waited == every - 5) {
			for (ServerPlayer player : run.players()) player.sendOverlayMessage(Component.literal("The lava rises in 5 seconds"));
		}
		if (waited < every) {
			run.data().putInt(WAITED, waited);
			return;
		}
		run.data().putInt(WAITED, 0);
		run.data().putInt(LAYER, layer + 1);
		fill(run, layer + 1);
		if (layer + 1 == top) run.tell("The lava has come as high as it comes");
	}

	/** Every open space at this height on the ground becomes lava; whatever stands there stays. */
	private static void fill(GameRun run, int y) {
		ServerLevel level = run.level();
		BlockState lava = Blocks.LAVA.defaultBlockState();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int east = 0; east < run.width(); east++) {
			for (int south = 0; south < run.width(); south++) {
				at.set(run.at(east, y, south));
				BlockState there = level.getBlockState(at);
				if (there.canBeReplaced() && !there.is(Blocks.LAVA)) level.setBlock(at, lava, Block.UPDATE_CLIENTS);
			}
		}
	}
}
