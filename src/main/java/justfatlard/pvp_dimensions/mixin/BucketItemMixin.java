package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fish stays in its bucket where the arena has no room for it. */
@Mixin(BucketItem.class)
public class BucketItemMixin {
	@Inject(method = "use", cancellable = true, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/item/BucketItem;emptyContents(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;)Z"))
	private void pvpDimensions$noRoom(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if ((Object) this instanceof MobBucketItem && level instanceof ServerLevel server && EntityCap.refuses(server, player.blockPosition(), player)) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
