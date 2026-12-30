package justfatlard.pvp_dimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.DispenserBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A dispenser in a full arena clicks, and keeps the egg, fish, boat or cart it would have sent out. */
@Mixin(DispenserBlock.class)
public class DispenserBlockMixin {
	@WrapOperation(method = "dispenseFrom", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/core/dispenser/DispenseBehavior;dispense(Ljava/lang/Iterable;Lnet/minecraft/core/dispenser/BlockSource;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack pvpDimensions$noRoom(Iterable<DispenseBehavior> behaviors, BlockSource source, ItemStack stack, Operation<ItemStack> dispense) {
		boolean brings = stack.getItem() instanceof SpawnEggItem || stack.getItem() instanceof MobBucketItem
			|| stack.getItem() instanceof BoatItem || stack.getItem() instanceof MinecartItem;
		if (!brings || !EntityCap.refuses(source.level(), source.pos(), null)) return dispense.call(behaviors, source, stack);
		source.level().levelEvent(1001, source.pos(), 0);
		return stack;
	}
}
