package justfatlard.pvp_dimensions.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import justfatlard.pvp_dimensions.arena.EntityCap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** An operator's /summon comes in however full the arena is. */
@Mixin(SummonCommand.class)
public class SummonCommandMixin {
	@WrapMethod(method = "createEntity")
	private static Entity pvpDimensions$always(CommandSourceStack source, Holder.Reference<EntityType<?>> type, Vec3 pos, CompoundTag nbt,
			boolean finalize, Operation<Entity> create) {
		EntityCap.exempt(true);
		try {
			return create.call(source, type, pos, nbt, finalize);
		} finally {
			EntityCap.exempt(false);
		}
	}
}
