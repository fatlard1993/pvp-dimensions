package justfatlard.pvp_dimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import justfatlard.pvp_dimensions.arena.EntityCap;
import justfatlard.pvp_dimensions.arena.Mobs;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The arena's mobs are all on one side: an iron golem sent in angry doesn't turn on the zombies
 * beside it, and a skeleton's stray arrow doesn't start a fight between them.
 */
@Mixin(Mob.class)
public class MobMixin {
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void pvpDimensions$oneSide(LivingEntity target, CallbackInfo ci) {
		if (target != null && Mobs.sameSide((Mob) (Object) this, target)) ci.cancel();
	}

	/** One creature turning into another takes the room it had: turned away, it would be gone altogether. */
	@WrapMethod(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;")
	private <T extends Mob> T pvpDimensions$keepItsPlace(EntityType<T> type, ConversionParams params, EntitySpawnReason reason,
			ConversionParams.AfterConversion<T> after, Operation<T> convert) {
		EntityCap.exempt(true);
		try {
			return convert.call(type, params, reason, after);
		} finally {
			EntityCap.exempt(false);
		}
	}
}
