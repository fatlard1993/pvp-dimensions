package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WitherSkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A wither built where the arena has no room stays the blocks it was built of. */
@Mixin(WitherSkullBlock.class)
public class WitherSkullBlockMixin {
	@Inject(method = "checkSpawn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/SkullBlockEntity;)V", cancellable = true, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/EntityType;create(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/EntitySpawnReason;)Lnet/minecraft/world/entity/Entity;"))
	private static void pvpDimensions$noRoom(Level level, BlockPos pos, SkullBlockEntity skull, CallbackInfo ci) {
		if (level instanceof ServerLevel server && EntityCap.refusesBuilt(server, pos)) ci.cancel();
	}
}
