package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A golem built where the arena has no room stays the blocks it was built of. */
@Mixin(CarvedPumpkinBlock.class)
public class CarvedPumpkinBlockMixin {
	@Inject(method = "trySpawnGolem", cancellable = true, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/EntityType;create(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/EntitySpawnReason;)Lnet/minecraft/world/entity/Entity;"))
	private void pvpDimensions$noRoom(Level level, BlockPos pos, CallbackInfo ci) {
		if (level instanceof ServerLevel server && EntityCap.refusesBuilt(server, pos)) ci.cancel();
	}
}
