package justfatlard.pvp_dimensions.mixin;

import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Hits;
import justfatlard.pvp_dimensions.preset.Preset;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A thrown thing landing on a player, counted where the arena is counting them.
 *
 * <p>On {@link Projectile} rather than on snowballs, because the goal does not care what was
 * thrown: every throwable in the game runs its own hit through {@code super.onHitEntity}, so a
 * snowball, an egg and a handful of somebody's poop all arrive here the same way, and so will
 * whatever gets added next.
 *
 * <p>Only where the arena is counting thrown hits. A boxing match is played with hits too, and
 * would otherwise be won by whoever kept an egg in their pocket.
 *
 * <p>Nothing is cancelled here - this only watches. A thrown thing that does harm is the arena's
 * business to allow or refuse through {@code Combat}. One that does none (a snowball, which 26.4
 * lets push a player) is stopped short in a hits game by {@code Hits.onlyLands}, after it is
 * counted here; with the arena's fighting off the game refuses it already.
 */
@Mixin(Projectile.class)
public abstract class ProjectileHitMixin {

	@Inject(method = "onHitEntity", at = @At("HEAD"))
	private void pvpDimensions$countTheHit(EntityHitResult hitResult, CallbackInfo callback) {
		Projectile self = (Projectile) (Object) this;
		if (!(self.level() instanceof ServerLevel level)) return;
		if (!(hitResult.getEntity() instanceof ServerPlayer hit)) return;

		Entity owner = self.getOwner();
		if (!(owner instanceof ServerPlayer thrower)) return;

		Arena arena = Arenas.of(hit);
		if (arena == null || !Hits.counts(arena.preset, Preset.HitKind.THROWN) || arena != Arenas.of(thrower)) return;
		Hits.landed(level.getServer(), arena, thrower, hit);
	}
}
