package justfatlard.pvp_dimensions.arena;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.preset.Kit;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.ui.PickScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Kits to pick from, where a preset has more than one: the entry kit, which is the first and what
 * anyone who doesn't pick gets, and the preset's others, each with its own respawn.
 *
 * <p>The pick comes up on the way in, in the waiting room or on arrival, and after each death
 * where the preset says. Picked within a few seconds of spawning, the kit is swapped there and
 * then, and a first pick whenever it is made; a change of mind later is for the next spawn.
 */
public final class Loadouts {
	private Loadouts() {}

	/** How long after spawning a new pick swaps the kit in hand. */
	private static final long SWAP_MILLIS = 15_000L;

	/** What each player was last handed, and when: what a swap takes back, and whether it still may. */
	private record Handed(Kit kit, long at) {}

	private static final Map<UUID, Handed> handed = new ConcurrentHashMap<>();

	/**
	 * The member's kit on the way in, or on a respawn what their loadout respawns with: nothing,
	 * the kit again, or a pack of its own.
	 */
	public static void equip(ServerPlayer player, Arena arena, Arena.Member member, boolean entering) {
		Preset preset = arena.preset;
		int pick = member.loadout;
		Kit kit;
		if (entering) {
			kit = preset.loadoutKit(pick);
		} else {
			kit = switch (preset.loadoutRespawn(pick)) {
				case NONE -> null;
				case ENTRY -> preset.loadoutKit(pick);
				case CUSTOM -> preset.loadoutRespawnCustom(pick);
			};
			if (kit != null) player.getInventory().clearContent();
		}
		if (kit != null) {
			kit.give(player);
			handed.put(player.getUUID(), new Handed(kit.copy(), System.currentTimeMillis()));
		}
	}

	/** The pick put in front of a player: the menu on a Pandorical client, a row of chat buttons on any other. */
	public static void offer(ServerPlayer player, Arena arena) {
		boolean teams = PickScreen.teamsToPick(arena);
		if (!arena.preset.picksLoadout() && !teams) return;
		PvpDimensions.LOGGER.info("{} is asked to pick in {}", player.getGameProfile().name(), arena.title());
		if (PandoricalApi.isAvailable(player)) {
			PickScreen.show(player, arena);
			return;
		}
		if (teams) {
			MutableComponent line = Say.line("Pick a team: ");
			for (int team = 0; team < arena.preset.teams; team++) {
				String name = justfatlard.pvp_dimensions.preset.TeamColors.of(team).name();
				line.append(Say.button(name, "/pvp team " + name.toLowerCase(java.util.Locale.ROOT))).append(Component.literal(" "));
			}
			Say.to(player, line);
		}
		if (arena.preset.picksLoadout()) {
			MutableComponent line = Say.line("Pick a loadout: ");
			for (int i = 0; i < arena.preset.loadoutCount(); i++) {
				line.append(Say.button(arena.preset.loadoutName(i), "/pvp loadout " + (i + 1))).append(Component.literal(" "));
			}
			Say.to(player, line);
		}
	}

	/** A player's pick, swapped in now if they only just spawned, or kept for their next spawn. */
	public static void pick(ServerPlayer player, Arena arena, Arena.Member member, int index) {
		Preset preset = arena.preset;
		if (index < 0 || index >= preset.loadoutCount()) return;
		PvpDimensions.LOGGER.info("{} picks {} in {}", player.getGameProfile().name(), preset.loadoutName(index), arena.title());
		if (full(arena, index, member)) {
			Say.to(player, preset.loadoutName(index) + " is taken: " + capWords(arena, index));
			return;
		}
		int had = member.loadout;
		boolean first = !member.picked;
		String name = preset.loadoutName(index);
		if (arena.phase != Arena.Phase.LIVE) {
			member.loadout = index;
			member.picked = true;
			Say.to(player, "You'll start with " + name);
			return;
		}
		Handed last = handed.get(player.getUUID());
		boolean playing = !member.zombie && !member.watching && !member.out && player.isAlive();
		if (had == index) {
			member.picked = true;
			Say.to(player, "You have " + name);
		} else if (playing && (first || fresh(player))) {
			member.loadout = index;
			member.picked = true;
			// Forgotten when they last went offline; what they were handed is still what their loadout says.
			takeBack(player, last != null ? last.kit() : preset.loadoutKit(had));
			Kit kit = preset.loadoutKit(index);
			kit.give(player);
			handed.put(player.getUUID(), new Handed(kit.copy(), last != null ? last.at() : 0));
			Teams.dress(player, arena, member);
			player.containerMenu.broadcastChanges();
			Say.to(player, "Swapped for " + name);
		} else if (preset.loadoutRespawn(index) == Preset.RespawnKit.NONE && !Rounds.playing(arena)) {
			Say.to(player, "Too late to change to " + name + ": nobody here is given a kit again after they start");
		} else {
			member.loadout = index;
			member.picked = true;
			Say.to(player, "You'll have " + name + (preset.loadoutRespawn(index) == Preset.RespawnKit.NONE ? " next round" : " next time you come back"));
		}
	}

	/** Back in the game with the choice still to make: asked once their client can show it. */
	private static final java.util.Set<UUID> due = ConcurrentHashMap.newKeySet();
	/** Walking about, a look ago, with the choice supposedly in front of them. */
	private static final java.util.Set<UUID> walking = ConcurrentHashMap.newKeySet();

	public static void askWhenBack(ServerPlayer player, Arena arena, Arena.Member member) {
		if (arena.preset.picksLoadout() && !member.picked) due.add(player.getUUID());
	}

	/**
	 * Each second: nobody can walk with the choice open, so whoever does so for two looks running
	 * has lost it to something else, and is shown it again.
	 */
	public static void tick(net.minecraft.server.MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			Arena arena = Arenas.of(player);
			Arena.Member member = arena == null ? null : arena.member(id);
			if (member == null || member.picked || !arena.preset.picksLoadout() || member.watching || member.zombie || member.out || !player.isAlive()) {
				due.remove(id);
				walking.remove(id);
				continue;
			}
			if (due.contains(id)) {
				if (player.connection.hasClientLoaded()) {
					due.remove(id);
					offer(player, arena);
				}
				continue;
			}
			var input = player.getLastClientInput();
			boolean moves = input.forward() || input.backward() || input.left() || input.right();
			if (!moves || !PickScreen.supposedlyOpen(player)) walking.remove(id);
			else if (!walking.add(id)) {
				walking.remove(id);
				offer(player, arena);
			}
		}
	}

	/** Whether this player was handed their kit only moments ago, so a new pick swaps it. */
	public static boolean fresh(ServerPlayer player) {
		Handed last = handed.get(player.getUUID());
		return last != null && System.currentTimeMillis() - last.at() <= SWAP_MILLIS;
	}

	/**
	 * Who besides this member has the loadout now, as far as they can know it: their own team's
	 * where caps count each team apart, everyone's where they count the match.
	 */
	public static java.util.List<Arena.Member> holders(Arena arena, int index, Arena.Member member) {
		java.util.List<Arena.Member> holders = new java.util.ArrayList<>();
		for (Arena.Member other : arena.members.values()) {
			if (other == member || !other.inside || other.watching || other.zombie || other.loadout != index) continue;
			if (perTeam(arena) && other.team != member.team) continue;
			holders.add(other);
		}
		return holders;
	}

	public static int taken(Arena arena, int index, Arena.Member member) {
		return holders(arena, index, member).size();
	}

	private static boolean perTeam(Arena arena) {
		return arena.preset.teamsOn() && arena.preset.capsPerTeam;
	}

	/** Whether the loadout's cap is reached without this member. */
	public static boolean full(Arena arena, int index, Arena.Member member) {
		int cap = arena.preset.loadoutCap(index);
		return cap > 0 && taken(arena, index, member) >= cap;
	}

	public static String capWords(Arena arena, int index) {
		int cap = arena.preset.loadoutCap(index);
		return cap <= 0 ? "" : cap + " at most" + (perTeam(arena) ? " per team" : "");
	}

	/**
	 * Out of the pack, what the last kit put there and is still there as it was handed over. The
	 * team's dye went on after the handing, so it is no reason to leave a piece behind.
	 */
	private static void takeBack(ServerPlayer player, Kit kit) {
		Inventory inventory = player.getInventory();
		for (ItemStack given : kit.stacks()) {
			int left = given.getCount();
			for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
				ItemStack stack = inventory.getItem(slot);
				if (!ItemStack.isSameItemSameComponents(undyed(stack, given), given)) continue;
				int taken = Math.min(left, stack.getCount());
				stack.shrink(taken);
				left -= taken;
			}
		}
	}

	private static ItemStack undyed(ItemStack stack, ItemStack given) {
		if (!stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR)) return stack;
		ItemStack plain = stack.copy();
		plain.set(net.minecraft.core.component.DataComponents.DYED_COLOR, given.get(net.minecraft.core.component.DataComponents.DYED_COLOR));
		return plain;
	}

	/** A loadout's picture: the first thing in its kit. */
	public static String icon(Preset preset, int index) {
		Kit kit = preset.loadoutKit(index);
		return kit.isEmpty() ? "minecraft:barrier" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(kit.stacks().get(0).getItem()).toString();
	}

	/** What a loadout respawns with, in words. */
	public static String respawnWords(Preset preset, int index) {
		if (!preset.respawnsInside()) return "";
		return switch (preset.loadoutRespawn(index)) {
			case NONE -> "Comes back with nothing";
			case ENTRY -> "Comes back with the same";
			case CUSTOM -> "Comes back with " + preset.loadoutRespawnCustom(index).describe(4);
		};
	}

	public static void forget(@Nullable UUID player) {
		if (player == null) return;
		handed.remove(player);
		due.remove(player);
		walking.remove(player);
		PickScreen.forget(player);
	}
}
