package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import justfatlard.pvp_dimensions.arena.Places;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * An arena world has no weather of its own: every arena in it has its own instead, which it tells
 * its players about itself. Left running, the world's would follow the overworld's and tell every
 * player in every arena.
 *
 * <p>And a full arena takes in nothing newly made, by whichever way it came.
 */
@Mixin(ServerLevel.class)
public class ServerLevelMixin {
	@Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true)
	private void pvpDimensions$noWorldWeather(CallbackInfo ci) {
		ServerLevel level = (ServerLevel) (Object) this;
		if (!Places.isArena(level.dimension())) return;
		level.setRainLevel(0F);
		level.setThunderLevel(0F);
		ci.cancel();
	}

	@Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
	private void pvpDimensions$noRoom(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (EntityCap.refuses((ServerLevel) (Object) this, entity)) cir.setReturnValue(false);
	}

	/** Told no, a spawner waits for its next turn, and a trial does not count a monster that never came as beaten. */
	@Inject(method = "tryAddFreshEntityWithPassengers", at = @At("HEAD"), cancellable = true)
	private void pvpDimensions$noRoomForAll(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (EntityCap.refuses((ServerLevel) (Object) this, entity)) cir.setReturnValue(false);
	}
}
