package justfatlard.pvp_dimensions.mixin;

import java.util.Optional;
import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An egg used in a full arena stays in the hand, on the ground or on a parent. */
@Mixin(SpawnEggItem.class)
public class SpawnEggItemMixin {
	@Inject(method = "spawnMob", at = @At("HEAD"), cancellable = true)
	private static void pvpDimensions$noRoom(EntityType<?> type, LivingEntity user, ItemStack stack, ServerLevel level, BlockPos pos,
			boolean tryMoveDown, boolean movedUp, CallbackInfoReturnable<InteractionResult> cir) {
		if (EntityCap.refuses(level, pos, user)) cir.setReturnValue(InteractionResult.FAIL);
	}

	@Inject(method = "spawnOffspringFromSpawnEgg", at = @At("HEAD"), cancellable = true)
	private static void pvpDimensions$noRoomForYoung(Player player, Mob parent, EntityType<? extends Mob> type, ServerLevel level, Vec3 pos,
			ItemStack egg, CallbackInfoReturnable<Optional<Mob>> cir) {
		if (SpawnEggItem.spawnsEntity(egg, type) && EntityCap.refuses(level, BlockPos.containing(pos), player)) cir.setReturnValue(Optional.empty());
	}
}
