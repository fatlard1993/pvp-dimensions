package justfatlard.pvp_dimensions.gametest;

import java.util.List;

import justfatlard.pvp_dimensions.arena.Places;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * The ground whose heads are forgotten at startup is every block but the running arenas' cells. A
 * block too many and somebody in a long arena loses an inventory; one too few and a finished
 * arena's heads stay for good.
 */
public final class StrayHeadsGround implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// Alone; side by side; one above the other in the grid's next row; the first and last of a row
		for (List<Integer> running : List.of(List.of(13), List.of(4, 5), List.of(13, 13 + 256), List.of(0, 255, 700))) {
			List<Places.Ground> outside = Places.outsideCells(running);
			for (int plot = 0; plot < 1024; plot++) {
				int west = Places.cellX(plot), north = Places.cellZ(plot), last = Places.SPACING - 1;
				int want = running.contains(plot) ? 0 : 1;
				check(outside, running, west, north, want);
				check(outside, running, west + last, north + last, want);
				check(outside, running, west, north + last, want);
				check(outside, running, west + last, north, want);
				check(outside, running, Places.centerX(plot), Places.centerZ(plot), want);
			}
			check(outside, running, 0, 0, 1);
			check(outside, running, -29_000_000, 29_000_000, 1);
		}
		System.out.println("[pvp-dimensions test] PASSED StrayHeadsGround");
	}

	private static void check(List<Places.Ground> outside, List<Integer> running, int x, int z, int want) {
		long found = outside.stream().filter(ground -> ground.contains(x, z)).count();
		if (found != want) throw new AssertionError("with " + running + " running, " + x + ", " + z + " is in " + found + " of the strips, not " + want);
	}
}
