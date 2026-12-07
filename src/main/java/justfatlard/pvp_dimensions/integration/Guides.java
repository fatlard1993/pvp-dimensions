package justfatlard.pvp_dimensions.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import justfatlard.pandorical.api.DialogApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pvp_dimensions.PvpDimensions;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.onboarding.Demo;
import justfatlard.pvp_dimensions.onboarding.Guide;
import justfatlard.pvp_dimensions.preset.Kit;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * npcd, where it is installed: a demo's player is met by its guide, an NPC in the mod's own look standing
 * a few steps ahead, who explains the demo on Pandorical's dialog and hands over the kit when asked, in
 * place of the kit arriving in their pockets and the explanation in chat. Clicked again, the guide says it
 * again. Gone when the player leaves.
 *
 * <p>Only for a player whose client shows Pandorical's screens: one without them could not read the
 * guide, so gets the kit and the chat as ever. By name and reflection, so neither mod needs the other; an
 * npcd too old for any of it leaves every demo as it was.
 */
public final class Guides {
	private Guides() {}

	public static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("npcd-justfatlard");

	private static final String NPCD = "justfatlard.npcd.Npcd";
	private static final String NPC = "justfatlard.npcd.Npc";
	private static final String SKIN = "justfatlard.npcd.Skin";
	private static final String SKINS = "justfatlard.npcd.Skins";
	/** How far ahead of the player the guide stands. */
	private static final double AHEAD = 2.5;
	private static final String ACCENT_KIT = "#5CC85C";

	/** A player's guide, its demo, and whether the kit has been handed over yet. */
	private static final class Meeting {
		final Entity npc;
		final Demo demo;
		final Arena arena;
		boolean handed;

		Meeting(Entity npc, Demo demo, Arena arena) {
			this.npc = npc;
			this.demo = demo;
			this.arena = arena;
		}
	}

	private static final Map<UUID, Meeting> MEETINGS = new ConcurrentHashMap<>();

	public static void register() {
		if (!INSTALLED) return;
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer server)) return InteractionResult.PASS;
			Meeting meeting = MEETINGS.get(server.getUUID());
			if (meeting == null || meeting.npc != entity) return InteractionResult.PASS;
			talk(server, meeting);
			return InteractionResult.SUCCESS_SERVER;
		});
	}

	/** Whether a guide will meet this player in this demo, and so hand the kit over rather than it arriving with them. */
	public static boolean meets(ServerPlayer player, @Nullable Demo demo) {
		return INSTALLED && demo != null && PandoricalApi.isAvailable(player);
	}

	/**
	 * Puts the demo's guide in front of the player and starts the conversation. False, with nothing left
	 * behind, where npcd would not make one: then the player is given the kit and the chat as ever.
	 */
	public static boolean meet(ServerPlayer player, Arena arena, Demo demo) {
		if (!meets(player, demo)) return false;
		leave(player);
		ServerLevel level = player.level();
		Vec3 look = Vec3.directionFromRotation(0F, player.getYRot());
		Vec3 at = player.position().add(look.scale(AHEAD));
		Entity npc;
		try {
			npc = spawn(level, at, player.getYRot() + 180F, demo);
		} catch (ReflectiveOperationException | RuntimeException e) {
			PvpDimensions.LOGGER.warn("npcd could not make the {} guide; the demo goes on without one", demo.id(), e);
			return false;
		}
		Meeting meeting = new Meeting(npc, demo, arena);
		MEETINGS.put(player.getUUID(), meeting);
		talk(player, meeting);
		return true;
	}

	/** The server is stopping: every guide goes, so none is saved standing in a demo nobody will come back to. */
	public static void stopping() {
		for (Map.Entry<UUID, Meeting> entry : MEETINGS.entrySet()) remove(entry.getValue().npc);
		MEETINGS.clear();
	}

	/** The player is out of the demo: the guide goes too, and its handle with it. */
	public static void leave(ServerPlayer player) {
		Meeting meeting = MEETINGS.remove(player.getUUID());
		if (meeting == null) return;
		PandoricalApi.dialogs().close(player);
		// The kit still on the trade screen is not taken out of the demo.
		if (!meeting.handed) PandoricalApi.trades().close(player);
		remove(meeting.npc);
	}

	private static void remove(Entity npc) {
		try {
			Class.forName(NPCD).getMethod("remove", Class.forName(NPC)).invoke(null, npc);
		} catch (ReflectiveOperationException | RuntimeException e) {
			npc.discard();
		}
	}

	private static Entity spawn(ServerLevel level, Vec3 at, float yaw, Demo demo) throws ReflectiveOperationException {
		Class<?> npcd = Class.forName(NPCD);
		Class<?> npc = Class.forName(NPC);
		Guide guide = demo.guide();
		String handle = handle(level.getServer(), npcd, demo.id());
		Entity made = (Entity) npcd.getMethod("create", ServerLevel.class, Vec3.class, float.class, String.class, UUID.class)
			.invoke(null, level, at, yaw, handle, null);
		npc.getMethod("setShownName", Component.class).invoke(made, Component.literal(guide.name()));
		npc.getMethod("setLookAtPlayers", boolean.class).invoke(made, true);
		if (guide.skin() != null) {
			Object skin = Class.forName(SKINS).getMethod("fromBytes", MinecraftServer.class, byte[].class, boolean.class)
				.invoke(null, level.getServer(), guide.skin(), guide.slim());
			npc.getMethod("setSkin", Class.forName(SKIN)).invoke(made, skin);
		}
		if (guide.model() != null) {
			npc.getMethod("setModel", Identifier.class, Identifier.class, float.class).invoke(made, Identifier.parse(guide.model()),
				guide.texture() == null ? null : Identifier.parse(guide.texture()), guide.scale());
		}
		if (guide.disguise() != null) disguise(npc, made, guide.disguise());
		return made;
	}

	/** The guide drawn as the demo's mob: one npcd will not draw that way still meets the player, in its own look. */
	private static void disguise(Class<?> npc, Entity made, String mob) {
		Identifier id = Identifier.tryParse(mob);
		var type = id == null ? java.util.Optional.<net.minecraft.world.entity.EntityType<?>>empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
		if (type.isEmpty()) {
			PvpDimensions.LOGGER.warn("A demo guide's disguise {} names no mob; it is drawn in its own look", mob);
			return;
		}
		try {
			npc.getMethod("setDisguise", net.minecraft.world.entity.EntityType.class).invoke(made, type.get());
		} catch (java.lang.reflect.InvocationTargetException e) {
			PvpDimensions.LOGGER.warn("A demo guide cannot be drawn as {}: {}", mob, e.getCause().getMessage());
		} catch (ReflectiveOperationException e) {
			PvpDimensions.LOGGER.warn("This npcd cannot disguise a demo guide; it is drawn in its own look");
		}
	}

	/** A handle no NPC has: the demo's, and a number past any left behind by a server that stopped mid-demo. */
	private static String handle(MinecraftServer server, Class<?> npcd, String demo) throws ReflectiveOperationException {
		// npcd's handles are at most 32 long: room left for a number on the end.
		String base = ("guide-" + demo.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_-]", "-")).substring(0, Math.min(28, 6 + demo.length()));
		for (int n = 1; ; n++) {
			String handle = n == 1 ? base : base + "-" + n;
			if (((java.util.Optional<?>) npcd.getMethod("where", MinecraftServer.class, String.class).invoke(null, server, handle)).isEmpty()) return handle;
		}
	}

	/** What the guide says: what the demo is, the kit until it is taken, and the ways on. */
	private static void talk(ServerPlayer player, Meeting meeting) {
		Demo demo = meeting.demo;
		String text = String.join(" ", demo.about())
			+ (demo.finishes() ? " Finish it to tick it off." : "") + " Your own things are kept safe until you leave.";
		DialogApi.Choice kit = null;
		DialogApi.Icon icon = null;
		if (!meeting.handed) {
			Kit given = kitOf(player, meeting.arena);
			kit = new DialogApi.Choice(given.isEmpty() ? "Ready" : "Take the kit", ACCENT_KIT, null);
			ItemStack first = given.stacks().stream().filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
			if (!first.isEmpty()) icon = new DialogApi.Icon(BuiltInRegistries.ITEM.getKey(first.getItem()).toString(), first.getCount());
		}
		List<DialogApi.Choice> ways = new ArrayList<>();
		ways.add(DialogApi.Choice.of("Thanks"));
		ways.add(DialogApi.Choice.of("Other demos"));
		ways.add(new DialogApi.Choice("Leave", "#6B6B6B", null));
		boolean offersKit = kit != null;
		int first = offersKit ? 1 : 0;
		PandoricalApi.dialogs().open(player, new DialogApi.Dialog(demo.guide().name(), text, null, kit, icon, ways), (who, index) -> {
			if (MEETINGS.get(who.getUUID()) != meeting) return;
			if (offersKit && index == 0) {
				handOver(who, meeting);
			} else if (index == first + 1) {
				run(who, "pvp demos");
			} else if (index == first + 2) {
				run(who, "pvp leave");
			}
		});
	}

	/**
	 * The kit, put on: shown first on Player Trade's screen where it is installed, so the player sees
	 * what they are taking, then worn and carried as arriving would have given it. Turned down there,
	 * the guide still offers it when clicked.
	 */
	private static void handOver(ServerPlayer player, Meeting meeting) {
		List<ItemStack> kit = kitOf(player, meeting.arena).stacks().stream().filter(stack -> !stack.isEmpty()).toList();
		java.util.function.Consumer<Boolean> taken = accepted -> {
			if (!accepted || MEETINGS.get(player.getUUID()) != meeting || meeting.handed) return;
			meeting.handed = true;
			Travel.equip(player, meeting.arena, true);
		};
		if (kit.isEmpty() || !PandoricalApi.trades().show(player, Component.literal(meeting.demo.guide().name()), kit, taken)) taken.accept(true);
	}

	/** The kit arriving would have given: the loadout picked, or the entry kit. */
	private static Kit kitOf(ServerPlayer player, Arena arena) {
		Arena.Member member = arena.member(player.getUUID());
		return member != null ? arena.preset.loadoutKit(member.loadout) : arena.preset.entryKit;
	}

	private static void run(ServerPlayer player, String command) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
	}
}
