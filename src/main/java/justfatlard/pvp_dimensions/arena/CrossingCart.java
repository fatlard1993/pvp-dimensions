package justfatlard.pvp_dimensions.arena;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;

/**
 * A cart on a crossing: a minecart to everyone looking, that goes where its lane's timetable says
 * instead of where physics would take it. Nothing pushes it, rides it, breaks it or is picked up by
 * it, whichever cart movement the world runs. Never saved: a crossing puts its own carts out, so one
 * left in a chunk would be one too many.
 */
final class CrossingCart extends Minecart {
	/** How long a cart rocks on its wheels before it sets off. */
	private static final int ROCKS = 10;

	private final CrossingLanes.Lane lane;
	private final int number;
	private final Vec3 middle;

	CrossingCart(ServerLevel level, CrossingLanes.Lane lane, int number, Vec3 middle) {
		super(EntityTypes.MINECART, level);
		this.lane = lane;
		this.number = number;
		this.middle = middle;
		noPhysics = true;
		Vec3 at = spot(level.getGameTime());
		setInitialPos(at.x, at.y, at.z);
	}

	Vec3 spot(long tick) {
		return middle.add(lane.at(number, tick), 0, 0);
	}

	@Override
	public void tick() {
		long now = level().getGameTime();
		setOldPosAndRot();
		setPos(spot(now));
		// Not what moves it: what a client makes the sound of a rolling cart from.
		setDeltaMovement(lane.way(now) * lane.speed(), 0, 0);
		if (lane.waits(now) == ROCKS) {
			setHurtDir(-getHurtDir());
			setDamage(12);
			setHurtTime(ROCKS);
		} else if (getHurtTime() > 0) {
			setHurtTime(getHurtTime() - 1);
		}
	}

	@Override
	public boolean shouldBeSaved() {
		return false;
	}

	@Override
	public void push(Entity entity) {}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean canCollideWith(Entity entity) {
		return false;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		return InteractionResult.FAIL;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean ignoreExplosion(Explosion explosion) {
		return true;
	}
}
