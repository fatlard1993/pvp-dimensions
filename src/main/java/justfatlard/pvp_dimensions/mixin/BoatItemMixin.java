package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A boat stays in the hand where the arena has no room for it. */
@Mixin(BoatItem.class)
public class BoatItemMixin {
	@Inject(method = "use", cancellable = true, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private void pvpDimensions$noRoom(Level level, Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (level instanceof ServerLevel server && EntityCap.refuses(server, player.blockPosition(), player)) cir.setReturnValue(InteractionResult.FAIL);
	}
}
