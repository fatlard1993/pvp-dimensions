package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A minecart stays in the hand where the arena has no room for it. */
@Mixin(MinecartItem.class)
public class MinecartItemMixin {
	@Inject(method = "useOn", cancellable = true, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private void pvpDimensions$noRoom(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		if (context.getLevel() instanceof ServerLevel level && EntityCap.refuses(level, context.getClickedPos(), context.getPlayer())) {
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
