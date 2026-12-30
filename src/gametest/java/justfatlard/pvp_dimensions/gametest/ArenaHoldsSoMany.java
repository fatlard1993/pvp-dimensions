package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.EntityCap;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * An arena holds so many animals, boats and carts and no more, whichever way they come: by egg, by
 * breeding, by the world, from a dispenser, built from blocks, put on a rail. Nobody loses the egg, a
 * pet always gets in, the arena next door has room of its own, and clearing one spares what is owned.
 */
public final class ArenaHoldsSoMany implements FabricClientGameTest {
	private static final int ROOM = 5;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		AtomicInteger told = new AtomicInteger();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (message.getString().startsWith("No room for more")) told.incrementAndGet();
		});
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			oldPresetsAreHelped();
			server.runCommand("gamerule spawn_mobs false");
			Tables.start(server, connection, Kinds.BUILD, preset -> { });
			server.waitFor(s -> connection.getServerPlayer().level().dimension().equals(Tables.arena(s).dimension), 400);
			context.waitTicks(20);

			server.runOnServer(s -> {
				Arena arena = Tables.arena(s);
				check(EntityCap.limit(arena) == Preset.CREATIVE_ENTITIES, "a Build arena nobody has set holds " + EntityCap.limit(arena));
				ServerPlayer player = connection.getServerPlayer();
				ServerLevel level = player.level();
				for (Entity stray : List.copyOf(inside(level, arena, Entity.class))) if (!(stray instanceof ServerPlayer)) stray.discard();
				check(EntityCap.count(arena) == 0, EntityCap.count(arena) + " are counted in an emptied arena");
				arena.preset.entityCap = ROOM;
				// In creative an egg is never used up, so whether one is kept shows only in survival.
				player.setGameMode(GameType.SURVIVAL);

				BlockPos ground = spot(level, arena, 0, 0);
				player.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, Set.of(), 0, 0, true);
				ItemStack eggs = new ItemStack(Items.WOLF_SPAWN_EGG, 10);
				for (int i = 0; i < 10; i++) use(player, level, eggs, spot(level, arena, 3, 0).below());
				check(inside(level, arena, Wolf.class).size() == ROOM, "ten eggs hatched " + inside(level, arena, Wolf.class).size() + " wolves with room for " + ROOM);
				check(eggs.getCount() == 10 - ROOM, eggs.getCount() + " eggs are left of ten, " + ROOM + " of them hatched");
				check(EntityCap.count(arena) == ROOM, "the arena counts " + EntityCap.count(arena) + " with " + ROOM + " in it");

				// Every other way in.
				Cow cow = EntityTypes.COW.create(level, EntitySpawnReason.NATURAL);
				cow.snapTo(ground.getX(), ground.getY(), ground.getZ());
				check(!level.addFreshEntity(cow), "a cow was added to a full arena");
				check(!level.tryAddFreshEntityWithPassengers(cow), "a spawner was told its cow came to a full arena");
				List<Wolf> wolves = inside(level, arena, Wolf.class);
				wolves.get(0).tame(player);
				wolves.get(1).tame(player);
				wolves.get(0).spawnChildFromBreeding(level, wolves.get(1));
				check(inside(level, arena, Wolf.class).size() == ROOM, "a pup was born into a full arena");

				BlockPos rail = spot(level, arena, -4, 0);
				level.setBlockAndUpdate(rail, Blocks.RAIL.defaultBlockState());
				ItemStack cart = new ItemStack(Items.MINECART);
				use(player, level, cart, rail);
				check(cart.getCount() == 1 && EntityCap.count(arena) == ROOM, "a minecart was put down in a full arena, or lost");

				BlockPos base = spot(level, arena, 0, 6);
				level.setBlockAndUpdate(base, Blocks.SNOW_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(base.above(), Blocks.SNOW_BLOCK.defaultBlockState());
				level.setBlockAndUpdate(base.above(2), Blocks.CARVED_PUMPKIN.defaultBlockState());
				check(inside(level, arena, EntityTypes.SNOW_GOLEM).isEmpty(), "a snow golem rose in a full arena");
				check(level.getBlockState(base).is(Blocks.SNOW_BLOCK) && level.getBlockState(base.above(2)).is(Blocks.CARVED_PUMPKIN), "a golem turned away took its blocks with it");

				BlockPos dispenser = spot(level, arena, 0, -6);
				level.setBlockAndUpdate(dispenser, Blocks.DISPENSER.defaultBlockState());
				((DispenserBlockEntity) level.getBlockEntity(dispenser)).setItem(0, new ItemStack(Items.COW_SPAWN_EGG, 3));
				level.setBlockAndUpdate(dispenser.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());

				// Not what the limit is for.
				check(EntityTypes.ARMOR_STAND.spawn(level, spot(level, arena, 6, 6), EntitySpawnReason.TRIGGERED) != null
					&& inside(level, arena, EntityTypes.ARMOR_STAND).size() == 1, "an armour stand was turned away");
				for (int i = 0; i < 40; i++) {
					ItemEntity item = new ItemEntity(level, ground.getX() - 8, ground.getY() + 1, ground.getZ() - 8 + i % 4 * 4, new ItemStack(Items.WOODEN_SWORD));
					level.addFreshEntity(item);
				}
			});
			context.waitTicks(20);
			server.runOnServer(s -> {
				Arena arena = Tables.arena(s);
				ServerLevel level = Arenas.level(s, arena);
				check(((DispenserBlockEntity) level.getBlockEntity(spot(level, arena, 0, -6).below())).getItem(0).getCount() == 3, "a dispenser in a full arena used its egg up");
				check(inside(level, arena, EntityTypes.COW).isEmpty(), "a dispenser hatched a cow in a full arena");
				check(inside(level, arena, ItemEntity.class).size() <= ROOM, inside(level, arena, ItemEntity.class).size() + " items lie about with room for " + ROOM);
				check(EntityCap.count(arena) == ROOM, "clearing the oldest items took animals too, or let some in: " + EntityCap.count(arena));
			});
			check(told.get() == 1, "told the arena is full " + told.get() + " times in a second or two, not once");

			// A command is an operator's, and comes in anyway.
			server.runOnServer(s -> {
				Arena arena = Tables.arena(s);
				BlockPos at = spot(Arenas.level(s, arena), arena, 5, 0);
				s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(Arenas.level(s, arena)),
					"summon cow " + at.getX() + " " + at.getY() + " " + at.getZ());
				check(EntityCap.count(arena) == ROOM + 1, "/summon in a full arena left " + EntityCap.count(arena));
			});

			// A pet follows its owner into a full arena that lets things pass, and is counted there.
			server.runOnServer(s -> {
				Arena arena = Tables.arena(s);
				ServerLevel level = Arenas.level(s, arena);
				arena.preset.gameMode = Preset.GameRule.SURVIVAL;
				arena.preset.traversal = Preset.Traversal.FREE;
				check(EntityCap.full(level, arena.footprint().centerX(), arena.footprint().centerZ()) == arena, "a limit set by number stopped with creative");
				ServerLevel home = s.overworld();
				Wolf pet = EntityTypes.WOLF.create(home, EntitySpawnReason.TRIGGERED);
				pet.tame(connection.getServerPlayer());
				BlockPos spawn = home.getRespawnData().pos();
				pet.snapTo(spawn.getX(), home.getMaxY() - 5, spawn.getZ());
				home.addFreshEntity(pet);
				int before = EntityCap.count(arena);
				Entity came = pet.teleport(new TeleportTransition(level, Vec3.atBottomCenterOf(spot(level, arena, 2, 2)), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
				check(came != null && !came.isRemoved() && level.getEntity(came.getUUID()) == came, "a pet was kept out of a full arena");
				check(EntityCap.count(arena) == before + 1, "a pet that came in is not counted");

				// Cleared: three wolves nobody owns and the cow go; the pets and the one with a name stay.
				inside(level, arena, Wolf.class).stream().filter(wolf -> wolf.getOwnerReference() == null).findFirst().orElseThrow().setCustomName(Component.literal("Rex"));
				check(EntityCap.clearable(arena) == 3, EntityCap.clearable(arena) + " to clear, not the two wild wolves and the cow");
				check(EntityCap.clear(s, arena, "Test") == 3, "clearing did not send off what it said it would");
				check(!came.isRemoved() && inside(level, arena, Wolf.class).size() == 4, "clearing took a pet, or one with a name");
				check(EntityCap.count(arena) == 4, "a cleared arena still counts " + EntityCap.count(arena));
				arena.preset.entityCap = 1;
			});

			// Next door, in the same world, there is room.
			Tables.neighbour(server);
			server.runOnServer(s -> {
				Arena next = Arenas.running(s).get(1);
				ServerLevel level = Arenas.level(s, next);
				check(level == Arenas.level(s, Tables.arena(s)), "the two arenas do not share a world, so this tests nothing");
				check(EntityTypes.COW.spawn(level, spot(level, next, 0, 0), EntitySpawnReason.NATURAL) != null && EntityCap.count(next) >= 1,
					"one full arena turned a cow away from the next");
				for (Arena arena : List.copyOf(Arenas.running(s))) Arenas.end(s, arena, "the test is over");
			});
			System.out.println("[pvp-dimensions test] PASSED ArenaHoldsSoMany");
		}
	}

	/** A preset written before there was a limit, or saved with an arena already running, comes back helped where it is creative. */
	private static void oldPresetsAreHelped() {
		JsonObject old = Presets.write(Kinds.BUILD.make());
		check(old.remove("entity_cap") != null, "the limit is not written with the preset");
		check(Presets.readFile(old).entityLimit(Preset.GameRule.CREATIVE) == Preset.CREATIVE_ENTITIES, "an old Build preset has no limit");
		check(Presets.readFile(old).entityLimit(Preset.GameRule.SURVIVAL) == 0, "a preset that never asked for a limit has one in survival");
		Preset set = Kinds.BUILD.make();
		for (int cap : new int[] {0, 75}) {
			set.entityCap = cap;
			check(Presets.readFile(Presets.write(set)).entityLimit(Preset.GameRule.CREATIVE) == cap, "a limit of " + cap + " did not come back from its file");
		}
	}

	private static void use(ServerPlayer player, ServerLevel level, ItemStack stack, BlockPos on) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(on).add(0, 0.5, 0), Direction.UP, on, false));
	}

	/** The first air over the ground, so far from the arena's middle. */
	private static BlockPos spot(ServerLevel level, Arena arena, int east, int south) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, arena.footprint().center(0).offset(east, 0, south));
	}

	private static AABB area(ServerLevel level, Arena arena) {
		var plot = arena.footprint();
		return new AABB(plot.minX(), level.getMinY(), plot.minZ(), plot.maxX(), level.getMaxY(), plot.maxZ());
	}

	private static <T extends Entity> List<T> inside(ServerLevel level, Arena arena, Class<T> kind) {
		return level.getEntitiesOfClass(kind, area(level, arena));
	}

	private static List<? extends Entity> inside(ServerLevel level, Arena arena, EntityType<?> type) {
		return level.getEntities(type, area(level, arena), entity -> true);
	}
}
