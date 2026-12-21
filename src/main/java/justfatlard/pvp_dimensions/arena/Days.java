package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import justfatlard.pvp_dimensions.preset.MobKinds;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The days an arena's players have lived through, counted at each dawn after it went live, and
 * the difficulty that grows with them where the preset asks for it: more mobs, tougher kinds let
 * in a few days on, mobs by day as well as night, then armour and more health on every one.
 * Each dawn that changes something says so to everyone inside.
 */
public final class Days {
	private Days() {}

	/** The kinds held back until the difficulty has grown this far; a kind not named here comes from the start. */
	private static final Map<String, Integer> TIER = tiers();

	/** From this step mobs come by day as well as night. */
	static final int BY_DAY = 4;
	/** The step each piece of armour arrives at: leather, chain, iron, diamond. */
	private static final int[] ARMOUR = {2, 4, 6, 8};
	/** The step a tier of kinds is let in at. */
	private static final int[] TIER_STEP = {0, 1, 3, 5};

	private static Map<String, Integer> tiers() {
		String ours = "pvp-dimensions-justfatlard:";
		Map<String, Integer> tiers = new java.util.HashMap<>();
		for (String id : List.of("minecraft:creeper", "minecraft:cave_spider", ours + "baby_zombie", ours + "baby_husk", ours + "baby_drowned",
				ours + "baby_frostbite", ours + "baby_zombified_piglin", ours + "chicken_jockey", ours + "spider_jockey", "minecraft:witch",
				"minecraft:phantom", "minecraft:pillager", "minecraft:piglin", "minecraft:hoglin", "minecraft:enderman")) tiers.put(id, 1);
		for (String id : List.of("minecraft:vindicator", ours + "skeleton_horseman", ours + "zombie_horseman", ours + "camel_husk_rider",
				"minecraft:breeze", "minecraft:blaze", "minecraft:ghast", "minecraft:wither_skeleton", "minecraft:zoglin", "minecraft:shulker",
				ours + "angry_wolf", ours + "angry_bee", ours + "angry_polar_bear")) tiers.put(id, 2);
		for (String id : List.of("minecraft:evoker", "minecraft:illusioner", "minecraft:ravager", "minecraft:giant", "minecraft:warden",
				"minecraft:piglin_brute", ours + "angry_iron_golem")) tiers.put(id, 3);
		return tiers;
	}

	/** How far the difficulty has grown: a step a day, or one every other day when it grows slowly, none when it doesn't. */
	public static int step(Arena arena) {
		return step(arena.preset, arena.daysSurvived);
	}

	static int step(Preset preset, int days) {
		return switch (preset.difficultyGrows) {
			case OFF -> 0;
			case SLOWLY -> days / 2;
			case QUICKLY -> days;
		};
	}

	/** Whether this kind is still held back. A kind is let in once its tier's step comes; a kind not ranked never waits. */
	public static boolean withheld(Arena arena, String kind) {
		Integer tier = TIER.get(kind);
		return tier != null && step(arena) < TIER_STEP[tier];
	}

	/** The rarity mobs come at today: the preset's, a step up for every two the difficulty has grown, as far as a swarm. */
	static Preset.Rarity rarity(Arena arena) {
		Preset.Rarity[] all = Preset.Rarity.values();
		return all[Math.min(all.length - 1, arena.preset.mobRarity.ordinal() + step(arena) / 2)];
	}

	/** How many more each player draws than the rarity gives, once a swarm is as many as it goes. */
	static int extraPerPlayer(Arena arena) {
		int past = arena.preset.mobRarity.ordinal() + step(arena) / 2 - (Preset.Rarity.values().length - 1);
		return Math.max(0, past) * 2;
	}

	/** Whether mobs set to come at night come by day now too. */
	static boolean byDay(Arena arena) {
		return step(arena) >= BY_DAY;
	}

	/**
	 * Armour and health for the day: each piece from {@link #ARMOUR}'s step on, the best reached,
	 * and a tenth more health for each step past the first armour, up to double. Nothing it drops.
	 */
	public static void toughen(Mob mob, Arena arena) {
		int step = step(arena);
		if (step < ARMOUR[0]) return;
		int grade = 0;
		while (grade + 1 < ARMOUR.length && step >= ARMOUR[grade + 1]) grade++;
		Item[][] sets = {
			{Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
			{Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
			{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
			{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS}};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		// Only what can wear it: a slime or a spider is given the health alone.
		if (mob.canUseSlot(EquipmentSlot.CHEST) && wearsArmour(mob)) {
			for (int i = 0; i < slots.length; i++) {
				ItemStack worn = mob.getItemBySlot(slots[i]);
				if (!worn.isEmpty() && worn.getItem() != Items.LEATHER_HELMET) continue;
				mob.setItemSlot(slots[i], new ItemStack(sets[grade][i]));
				mob.setDropChance(slots[i], 0);
			}
		}
		var health = mob.getAttribute(Attributes.MAX_HEALTH);
		if (health != null) {
			double more = Math.min(1.0, (step - ARMOUR[0] + 1) * 0.1);
			health.addOrUpdateTransientModifier(new AttributeModifier(HEALTH, more, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			mob.setHealth(mob.getMaxHealth());
		}
	}

	private static final Identifier HEALTH = Identifier.fromNamespaceAndPath("pvp-dimensions-justfatlard", "days_health");

	private static boolean wearsArmour(Mob mob) {
		String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
		return id.contains("zombie") || id.contains("skeleton") || id.equals("husk") || id.equals("drowned") || id.equals("stray")
			|| id.equals("bogged") || id.equals("parched") || id.equals("frostbite") || id.contains("piglin") || id.equals("pillager")
			|| id.equals("vindicator") || id.equals("evoker") || id.equals("illusioner") || id.equals("giant");
	}

	/** Each live arena's dawns: a day lived through each time the dark lifts. */
	static void tick(MinecraftServer server, ServerLevel level, Arena arena) {
		if (arena.phase != Arena.Phase.LIVE) return;
		boolean dark = level.isDarkOutside();
		boolean dawn = arena.dark && !dark;
		arena.dark = dark;
		if (!dawn) return;
		int before = step(arena);
		arena.daysSurvived++;
		int now = step(arena);
		List<String> changes = now > before ? changes(arena, before, now) : List.of();
		String head = "Day " + (arena.daysSurvived + 1);
		if (arena.preset.activeGoal() == Preset.Goal.DAYS) {
			if (arena.daysSurvived >= arena.preset.dayGoal && !arena.fighting().isEmpty()) {
				Goals.winTogether(server, arena, arena.preset.dayGoal + (arena.preset.dayGoal == 1 ? " day" : " days") + " survived");
				return;
			}
			head += " of " + arena.preset.dayGoal;
		}
		Arenas.tellInside(server, arena, changes.isEmpty() ? head + ": you made it through the night."
			: head + ": " + String.join("; ", changes) + ".");
	}

	/** What grew between these two steps, in words. */
	static List<String> changes(Arena arena, int before, int now) {
		List<String> changes = new ArrayList<>();
		Preset preset = arena.preset;
		if (preset.mobStyle == Preset.MobStyle.STEADY && now / 2 > before / 2) changes.add("more mobs come");
		for (int tier = 1; tier < TIER_STEP.length; tier++) {
			if (before >= TIER_STEP[tier] || now < TIER_STEP[tier]) continue;
			List<String> names = new ArrayList<>();
			for (Map.Entry<String, Integer> kind : TIER.entrySet()) {
				if (kind.getValue() == tier && preset.mobLevel(kind.getKey()) != Preset.MobLevel.OFF) names.add(MobKinds.name(kind.getKey()).toLowerCase(java.util.Locale.ROOT));
			}
			names.sort(null);
			if (!names.isEmpty() && preset.mobStyle != Preset.MobStyle.WAVES) changes.add("now come " + String.join(", ", names));
		}
		if (preset.mobStyle == Preset.MobStyle.STEADY && preset.mobs == Preset.MobTime.NIGHT && before < BY_DAY && now >= BY_DAY) {
			changes.add("mobs come by day too");
		}
		String[] grades = {"leather", "chain", "iron", "diamond"};
		for (int i = 0; i < ARMOUR.length; i++) {
			if (before < ARMOUR[i] && now >= ARMOUR[i]) changes.add("mobs come in " + grades[i] + " armour" + (i == 0 ? " and with more health" : ""));
		}
		return changes;
	}

	/** The day it is and, for the goal, how many are to be lived through. */
	static String status(Arena arena) {
		String day = "Day " + (arena.daysSurvived + 1);
		if (arena.preset.activeGoal() != Preset.Goal.DAYS) return day;
		return day + " of " + arena.preset.dayGoal;
	}
}
