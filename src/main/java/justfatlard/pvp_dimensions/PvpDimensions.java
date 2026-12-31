package justfatlard.pvp_dimensions;

import justfatlard.pandorical.api.ActionMenuApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Asks;
import justfatlard.pvp_dimensions.arena.Combat;
import justfatlard.pvp_dimensions.arena.DeathCompasses;
import justfatlard.pvp_dimensions.arena.Goals;
import justfatlard.pvp_dimensions.arena.Horde;
import justfatlard.pvp_dimensions.arena.Mobs;
import justfatlard.pvp_dimensions.arena.Places;
import justfatlard.pvp_dimensions.arena.Portals;
import justfatlard.pvp_dimensions.arena.TeamChests;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.arena.Visit;
import justfatlard.pvp_dimensions.command.PvpCommands;
import justfatlard.pvp_dimensions.integration.ChestUtils;
import justfatlard.pvp_dimensions.integration.DeadHeads;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.ui.ItemSessions;
import justfatlard.pvp_dimensions.ui.Screens;
import justfatlard.pvp_dimensions.world.ArenaBiomes;
import justfatlard.pvp_dimensions.world.ArenaGenerator;
import justfatlard.pvp_dimensions.world.Footprints;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Arenas on demand. An admin, or a user from an admin's preset, starts one from a menu; it is
 * made on the spot as a plot of its own in one of three arena dimensions, entered by invitation
 * or through an empty obsidian frame lit beside whoever started it, and gone when its time is up.
 */
public class PvpDimensions implements ModInitializer {
	public static final String MOD_ID = "pvp-dimensions-justfatlard";
	public static final Logger LOGGER = LoggerFactory.getLogger("pvp-dimensions");
	/** After Dead Heads has read its save on start, so what it forgets is there to forget. */
	private static final Identifier STRAY_HEADS = id("stray_heads");

	private static volatile @Nullable MinecraftServer server;

	public static @Nullable MinecraftServer server() {
		return server;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** Where the arena hears a respawn: after Fabric has copied the player's attachments over. */
	private static final Identifier RESPAWN_PHASE = id("respawn");

	@Override
	public void onInitialize() {
		// In an arena with a kit, the player's own things are put aside and the kit is lent to them.
		// Two in the same arena share the loan: what they trade stays in its kit.
		justfatlard.pandorical.api.PandoricalApi.loans().register(new justfatlard.pandorical.api.LoanApi.Lender() {
			@Override
			public net.minecraft.network.chat.@org.jspecify.annotations.Nullable Component lent(net.minecraft.server.level.ServerPlayer player) {
				justfatlard.pvp_dimensions.arena.Visit visit = justfatlard.pvp_dimensions.arena.Visit.of(player);
				return visit == null || !visit.isolated() ? null : net.minecraft.network.chat.Component.literal("in an arena");
			}

			@Override
			public boolean together(net.minecraft.server.level.ServerPlayer one, net.minecraft.server.level.ServerPlayer other) {
				justfatlard.pvp_dimensions.arena.Visit mine = justfatlard.pvp_dimensions.arena.Visit.of(one);
				justfatlard.pvp_dimensions.arena.Visit theirs = justfatlard.pvp_dimensions.arena.Visit.of(other);
				return mine != null && theirs != null && mine.arena().equals(theirs.arena());
			}
		});
		// The arena realm, its keeper (whose letting a demo player step aside is the side-trip permit), and its guard.
		justfatlard.pvp_dimensions.arena.ArenaKeeper.register();
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id("arena"), ArenaGenerator.CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, id("arena"), ArenaBiomes.CODEC);
		Access.init();
		Visit.init();
		justfatlard.pvp_dimensions.onboarding.Demos.register();
		justfatlard.pvp_dimensions.integration.Guides.register();
		justfatlard.pvp_dimensions.arena.Levels.init();
		justfatlard.pvp_dimensions.arena.Games.register();
		ItemSessions.init();
		Arenas.init();
		ServerConfig.load();
		promoteArenaButtons();

		ServerLifecycleEvents.SERVER_STARTING.register(starting -> {
			server = starting;
			Arenas.beforeLevels(starting);
		});
		ServerLevelEvents.LOAD.register((loaded, level) -> {
			if (level.getChunkSource().getGenerator() instanceof ArenaGenerator generator) generator.bind(level.dimension());
		});
		ServerLifecycleEvents.SERVER_STARTED.register(Arenas::afterLevels);
		ServerLifecycleEvents.SERVER_STARTED.addPhaseOrdering(Event.DEFAULT_PHASE, STRAY_HEADS);
		ServerLifecycleEvents.SERVER_STARTED.register(STRAY_HEADS, Arenas::forgetStrayHeads);
		ServerLifecycleEvents.SERVER_STOPPING.register(Arenas::stopping);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> justfatlard.pvp_dimensions.integration.Guides.stopping());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> justfatlard.pvp_dimensions.arena.Games.stopping());
		ServerLifecycleEvents.SERVER_STOPPED.register(stopped -> {
			Footprints.clear();
			justfatlard.pvp_dimensions.arena.EntityCap.clearAll();
			justfatlard.pvp_dimensions.arena.Layout.clearAll();
			justfatlard.pvp_dimensions.arena.Ambience.clear();
			justfatlard.pvp_dimensions.world.SavedTerrains.clear();
			try {
				justfatlard.pvp_dimensions.preset.Presets.settle();
			} catch (RuntimeException e) {
				LOGGER.error("Presets still being written as the server stopped could not be waited for", e);
			}
			server = null;
		});
		ServerTickEvents.END_SERVER_TICK.register(Arenas::tick);

		ServerPlayerEvents.JOIN.register(player -> {
			Travel.loggedIn(player);
			ItemSessions.loggedIn(player);
			justfatlard.pvp_dimensions.onboarding.Demos.loggedIn(player);
		});
		// After the default phase, where Fabric copies a player's attachments onto the new body: in it,
		// whether the visit is there yet depended on which mod happened to load first.
		ServerPlayerEvents.AFTER_RESPAWN.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, RESPAWN_PHASE);
		ServerPlayerEvents.AFTER_RESPAWN.register(RESPAWN_PHASE, (old, fresh, alive) -> {
			if (!alive) Combat.respawned(fresh);
		});
		DeathCompasses.register();
		Asks.register();
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) Combat.died(player, source);
			else Combat.mobDied(entity);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			!justfatlard.pvp_dimensions.arena.Balls.sheltered(entity, source) && !justfatlard.pvp_dimensions.arena.Chase.sheltered(entity, source) && Combat.allowDamage(entity)
				&& !(entity instanceof ServerPlayer hit && justfatlard.pvp_dimensions.arena.Hits.onlyLands(hit, source, amount)));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (taken > 0) justfatlard.pvp_dimensions.arena.Moments.hurt(entity, source);
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player) Goals.carrierDying(player);
			return true;
		});
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register(Travel::changedLevel);
		net.fabricmc.fabric.api.message.v1.ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) ->
			!justfatlard.pvp_dimensions.arena.Games.chat(sender, message.signedContent()));
		// Never as it loads: the game may be walking the list it is in, and goes on to tick one taken out by then.
		java.util.List<net.minecraft.world.entity.Entity> refused = new java.util.ArrayList<>();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			refused.forEach(entity -> {
				if (!entity.isRemoved()) entity.discard();
			});
			refused.clear();
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!Places.isArena(level.dimension())) return;
			if (entity instanceof net.minecraft.world.entity.item.PrimedTnt tnt) justfatlard.pvp_dimensions.arena.Traps.primed(tnt, level);
			if (!Mobs.allowed(entity, level)) {
				refused.add(entity);
				return;
			}
			Mobs.loaded(entity);
			Horde.guard(entity);
			justfatlard.pvp_dimensions.arena.EntityCap.loaded(entity, level);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (Places.isArena(level.dimension())) justfatlard.pvp_dimensions.arena.EntityCap.unloaded(entity);
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			if (!(level instanceof ServerLevel serverLevel) || !Places.isArena(level.dimension())) return true;
			Arena arena = Arenas.at(serverLevel, pos.getX(), pos.getZ());
			if (arena == null || !Goals.protectedBlock(arena, pos, player instanceof ServerPlayer breaker ? breaker : null)) return true;
			if (player instanceof ServerPlayer told) Say.bar(told, Goals.wallHolds(arena, pos) ? "The wall holds until it falls" : "That can't be broken");
			return false;
		});
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel serverLevel) justfatlard.pvp_dimensions.arena.Traps.broken(serverLevel, pos);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, disconnecting) -> {
			Screens.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.ui.GameHud.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.arena.Weather.untold(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.arena.Ambience.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.arena.Loadouts.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.arena.Moments.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.arena.EntityCap.forget(handler.getPlayer().getUUID());
			justfatlard.pvp_dimensions.onboarding.Demos.forget(handler.getPlayer().getUUID());
			// A demo ended by its player logging out never sees them leave it: the guide goes now.
			justfatlard.pvp_dimensions.integration.Guides.leave(handler.getPlayer());
		});

		// An ender chest is the one pack that is the same everywhere: in an arena that keeps
		// inventories apart it would carry the arena's winnings out and anybody's gear in.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer serverPlayer) || !Places.isArena(level.dimension())) return InteractionResult.PASS;
			if (Horde.is(serverPlayer) && level.getBlockEntity(hit.getBlockPos()) != null) {
				Say.bar(serverPlayer, "The horde doesn't open things");
				return InteractionResult.FAIL;
			}
			if (justfatlard.pvp_dimensions.arena.Gateways.sealedDoor((ServerLevel) level, hit.getBlockPos())) {
				Say.bar(serverPlayer, "Sealed: the only ways out are the arena's own");
				return InteractionResult.FAIL;
			}
			InteractionResult played = justfatlard.pvp_dimensions.arena.Games.useBlock(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (played != InteractionResult.PASS) return played;
			InteractionResult shot = justfatlard.pvp_dimensions.arena.Battleship.use(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (shot != InteractionResult.PASS) return shot;
			InteractionResult gallery = justfatlard.pvp_dimensions.arena.GuessWho.useBlock(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (gallery != InteractionResult.PASS) return gallery;
			InteractionResult piece = justfatlard.pvp_dimensions.arena.ConnectFour.use(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (piece != InteractionResult.PASS) return piece;
			InteractionResult code = justfatlard.pvp_dimensions.arena.Mastermind.use(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (code != InteractionResult.PASS) return code;
			InteractionResult card = justfatlard.pvp_dimensions.arena.Memory.use(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (card != InteractionResult.PASS) return card;
			InteractionResult mine = justfatlard.pvp_dimensions.arena.Minesweeper.use(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (mine != InteractionResult.PASS) return mine;
			InteractionResult heist = justfatlard.pvp_dimensions.arena.CopsRobbers.useBlock(serverPlayer, (ServerLevel) level, hit.getBlockPos(), hand);
			if (heist != InteractionResult.PASS) return heist;
			InteractionResult chest = TeamChests.use(serverPlayer, (ServerLevel) level, hit.getBlockPos());
			if (chest != InteractionResult.PASS) return chest;
			if (!level.getBlockState(hit.getBlockPos()).is(Blocks.ENDER_CHEST)) return InteractionResult.PASS;
			Arena arena = Arenas.of(serverPlayer);
			if (arena == null || !arena.preset.isolated() && arena.preset.activeGoal() != Preset.Goal.CTF) return InteractionResult.PASS;
			Say.bar(serverPlayer, "Ender chests are shut in here");
			return InteractionResult.FAIL;
		});

		// A ball is a sulfur cube, which anyone could otherwise bucket, shear, leash, feed another
		// block or light: each one ends the match or changes how the ball plays.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			entity.entityTags().contains(justfatlard.pvp_dimensions.arena.Balls.TAG)
				|| entity.entityTags().contains(justfatlard.pvp_dimensions.arena.ConnectFour.TAG) ? InteractionResult.FAIL : InteractionResult.PASS);
		// Other mods' games and rules hear a hit first, and may stop it.
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer serverPlayer ? justfatlard.pvp_dimensions.arena.Games.hit(serverPlayer, entity) : InteractionResult.PASS);
		// A hot potato is passed by hitting somebody, or by handing it over with a right-click.
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer serverPlayer && justfatlard.pvp_dimensions.arena.HotPotato.pass(serverPlayer, entity)
				? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			hand == net.minecraft.world.InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer
				&& justfatlard.pvp_dimensions.arena.HotPotato.pass(serverPlayer, entity) ? InteractionResult.SUCCESS : InteractionResult.PASS);
		// In cops and robbers a cop's hit jails a robber, and no hit between two players does anything else.
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer serverPlayer && justfatlard.pvp_dimensions.arena.CopsRobbers.tag(serverPlayer, entity)
				? InteractionResult.FAIL : InteractionResult.PASS);
		// In tag and hide and seek a hit catches or frees, and a right-click does the same.
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer serverPlayer && justfatlard.pvp_dimensions.arena.Chase.hit(serverPlayer, entity)
				? InteractionResult.FAIL : InteractionResult.PASS);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			hand == net.minecraft.world.InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer
				&& justfatlard.pvp_dimensions.arena.Chase.hit(serverPlayer, entity) ? InteractionResult.SUCCESS : InteractionResult.PASS);
		// A suspect in a guessing game is never traded with, sheared or led off: only accused.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer serverPlayer ? justfatlard.pvp_dimensions.arena.GuessWho.useEntity(serverPlayer, entity, hand)
				: entity.entityTags().contains(justfatlard.pvp_dimensions.arena.GuessWho.TAG) ? InteractionResult.FAIL : InteractionResult.PASS);

		CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> PvpCommands.register(dispatcher));

		PandoricalApi.portals().keepOutOfPairing(Portals::ours);
		justfatlard.pvp_dimensions.arena.PortalViews.register();
		// An arena's own rules decide who fights whom in it, whatever an op has trusted anyone with.
		PandoricalApi.trust().pvpDecidedElsewhere(level -> Places.isArena(level.dimension()));
		// Taking from another team's chest is half of some games; nobody's lock gets in the way.
		ChestUtils.refuseLocking((level, pos) -> Places.isArena(level.dimension()));
		DeadHeads.lockTimeAt((level, pos) -> {
			if (!Places.isArena(level.dimension())) return null;
			Arena arena = Arenas.at(level, pos.getX(), pos.getZ());
			return arena == null || arena.preset.headLock < 0 ? null : arena.preset.headLock;
		});
		Screens.register();
		ServerConfig.menu();

		LOGGER.info("PvP Dimensions loaded");
	}

	/**
	 * The arena, as a menu of buttons.
	 *
	 * <p>This mod is a command interface with a game attached: joining, leaving, picking a loadout
	 * and calling the start are all words you type, several times an evening, in the middle of
	 * something else. That is exactly what an action menu is for.
	 *
	 * <p>The admin half - presets, terrain, grants - is deliberately absent. It is op-gated, done
	 * once when an arena is built, and a button for it would sit in every player's menu refusing
	 * to work.
	 */
	private static void promoteArenaButtons() {
		java.util.List<ActionMenuApi.Button> buttons = new java.util.ArrayList<>(java.util.List.of(
			ActionMenuApi.Button.runs("minecraft:iron_sword", "All arenas", "pvp"),
			ActionMenuApi.Button.runs("minecraft:oak_door", "Join", "pvp join"),
			ActionMenuApi.Button.runs("minecraft:player_head", "Invite", "pvp invite {players}")));
		buttons.addAll(java.util.List.of(
			ActionMenuApi.Button.runs("minecraft:chest", "Loadout", "pvp loadout"),
			ActionMenuApi.Button.runs("minecraft:lime_banner", "Begin", "pvp begin"),
			ActionMenuApi.Button.runs("minecraft:iron_door", "Leave", "pvp leave")));
		PandoricalApi.actionMenus().suggestMenu(MOD_ID + ":arena", "Arena", buttons);
		// Every mod's demo, not the arena's: on the server's menu, beside Mods.
		PandoricalApi.actionMenus().suggestButton(ActionMenuApi.Button.runs("minecraft:map", "Demos", "pvp demos"));

		PandoricalApi.commandHelp().describe("/pvp", "Open the arena menu.");
		PandoricalApi.commandHelp().describe("/pvp join", "Pick an arena that is running to join; with its name, go straight in.");
		PandoricalApi.commandHelp().describe("/pvp leave", "Leave the arena you are in, giving up the match.");
		PandoricalApi.commandHelp().describe("/pvp loadout", "Pick what you carry into the next round.");
		PandoricalApi.commandHelp().describe("/pvp begin", "Start the match everyone is waiting in.");
		PandoricalApi.commandHelp().describe("/pvp clear", "Clear the animals nobody owns out of your arena; pets and named ones stay.");
		PandoricalApi.commandHelp().describe("/pvp invite", "Bring somebody into the arena you are in.");
		PandoricalApi.commandHelp().describe("/pvp demos", "Every mod's demo, played or not; pick one to play it.");
		PandoricalApi.commandHelp().describe("/pvp demo", "Play a mod's demo by its id, even from inside another.");
	}

}
