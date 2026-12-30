package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.Places;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No hostile mob spawns by darkness in an arena: the arena sends its own. Were the game to try,
 * one landing beside the arena's own mobs would pass for something they brought with them. A live
 * arena whose preset leaves its mobs to the world is the exception. In a full arena nothing spawns.
 */
@Mixin(NaturalSpawner.class)
public class NaturalSpawnerMixin {
	@Inject(method = "spawnCategoryForChunk", at = @At("HEAD"), cancellable = true)
	private static void pvpDimensions$noDarkSpawns(MobCategory category, ServerLevel level, LevelChunk chunk, NaturalSpawner.SpawnPredicate predicate, NaturalSpawner.AfterSpawnCallback callback, CallbackInfo ci) {
		if (!Places.isArena(level.dimension())) return;
		if (justfatlard.pvp_dimensions.arena.EntityCap.full(level, chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ()) != null) {
			ci.cancel();
			return;
		}
		if (category != MobCategory.MONSTER) return;
		justfatlard.pvp_dimensions.arena.Arena arena = justfatlard.pvp_dimensions.arena.Arenas.at(level,
			chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ());
		if (arena != null && arena.phase == justfatlard.pvp_dimensions.arena.Arena.Phase.LIVE
			&& arena.preset.mobStyle == justfatlard.pvp_dimensions.preset.Preset.MobStyle.VANILLA) return;
		ci.cancel();
	}
}
