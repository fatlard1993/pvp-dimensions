package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No young in a full arena, a pet's least of all: born to a tame parent it would be somebody's own
 * already, and never turned away after.
 */
@Mixin(Animal.class)
public class AnimalMixin {
	@Inject(method = "spawnChildFromBreeding", at = @At("HEAD"), cancellable = true)
	private void pvpDimensions$noRoom(ServerLevel level, Animal partner, CallbackInfo ci) {
		Animal self = (Animal) (Object) this;
		ServerPlayer cause = self.getLoveCause() != null ? self.getLoveCause() : partner.getLoveCause();
		if (!EntityCap.refuses(level, self.blockPosition(), cause)) return;
		self.resetLove();
		partner.resetLove();
		ci.cancel();
	}
}
