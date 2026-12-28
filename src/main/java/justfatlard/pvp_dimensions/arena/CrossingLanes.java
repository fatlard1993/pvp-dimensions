package justfatlard.pvp_dimensions.arena;

import java.util.ArrayList;
import java.util.List;
import justfatlard.pvp_dimensions.preset.Preset;

/**
 * The shape and the timetable of a crossing: which rows are rail, how many carts share each, and
 * where every one of them is at any tick. Plain arithmetic on the clock with no world in it, so a
 * cart can't be knocked off its time, and where a player saw it a moment ago can be asked too.
 */
public final class CrossingLanes {
	private CrossingLanes() {}

	/** How far a cart's middle goes either side of the course's. */
	public static final int HALF_TRACK = 10;
	public static final int START_DEEP = 5;
	public static final int STRIP_DEEP = 3;
	public static final int FINISH_DEEP = 3;
	public static final int FEWEST = 3;
	public static final int MOST = 14;

	/**
	 * One lane's carts, spaced evenly and moving together: across by {@code reach}, a pause, and
	 * back. Each has a stretch of the rail of its own, and together they cover all of it.
	 *
	 * @param row    how many blocks past the first row of the course the rail lies
	 * @param strip  the first row of the safe strip before it
	 * @param speed  blocks a tick
	 * @param pause  ticks stood still at each end
	 */
	public record Lane(int row, int strip, int carts, double speed, int pause, int phase) {
		double reach() {
			return 2.0 * HALF_TRACK / carts;
		}

		int dash() {
			return (int) Math.ceil(reach() / speed);
		}

		int period() {
			return 2 * (dash() + pause);
		}

		private int clock(long tick) {
			return (int) Math.floorMod(tick + phase, (long) period());
		}

		/** How far across from the course's middle this cart is at this tick. */
		public double at(int cart, long tick) {
			int clock = clock(tick);
			double gone;
			if (clock < pause) gone = 0;
			else if (clock < pause + dash()) gone = (clock - pause) / (double) dash();
			else if (clock < 2 * pause + dash()) gone = 1;
			else gone = 1 - (clock - 2 * pause - dash()) / (double) dash();
			return -HALF_TRACK + (cart + gone) * reach();
		}

		/** Which way its carts are going at this tick: 1, -1, or 0 stood still. */
		public int way(long tick) {
			int clock = clock(tick);
			if (clock < pause) return 0;
			if (clock < pause + dash()) return 1;
			return clock < 2 * pause + dash() ? 0 : -1;
		}

		/** Which way they last went, or are going: where a cart that hits somebody throws them. */
		public int heading(long tick) {
			int way = way(tick);
			return way != 0 ? way : clock(tick) < pause ? -1 : 1;
		}

		/** Ticks until a cart standing still sets off again; 0 while it is moving. */
		public int waits(long tick) {
			int clock = clock(tick);
			if (clock < pause) return pause - clock;
			int far = clock - pause - dash();
			return far >= 0 && far < pause ? pause - far : 0;
		}
	}

	/** How the rails are grouped between safe strips: more side by side the nearer the finish. */
	static List<Integer> groups(int lanes) {
		List<Integer> groups = new ArrayList<>();
		int left = lanes;
		for (int size = 1; left > 0; size++) {
			int taken = Math.min(size, left);
			groups.add(taken);
			left -= taken;
		}
		groups.sort(null);
		return groups;
	}

	/** Every lane of a course, start to finish, each harder than the last. */
	public static List<Lane> of(int lanes, Preset.CrossingPace pace, long seed) {
		List<Lane> made = new ArrayList<>();
		java.util.Random draw = new java.util.Random(seed);
		int row = START_DEEP;
		for (int group : groups(lanes)) {
			int strip = made.isEmpty() ? row - START_DEEP : row - STRIP_DEEP;
			for (int i = 0; i < group; i++) {
				double hard = lanes == 1 ? 0 : made.size() / (double) (lanes - 1);
				double speed = pace.slowest + (pace.fastest - pace.slowest) * hard;
				made.add(new Lane(row, strip, hard < 0.5 ? 2 : 3, speed, (int) Math.round(24 - 14 * hard), draw.nextInt(10_000)));
				row += 2;
			}
			// The last rail of a group needs no gap after it: the strip is there.
			row += STRIP_DEEP - 1;
		}
		return List.copyOf(made);
	}

	/** Rows from the back of the start to the back of the finish. */
	public static int length(List<Lane> lanes) {
		return finishRow(lanes) + FINISH_DEEP;
	}

	public static int finishRow(List<Lane> lanes) {
		return lanes.get(lanes.size() - 1).row() + 1 + STRIP_DEEP;
	}
}
