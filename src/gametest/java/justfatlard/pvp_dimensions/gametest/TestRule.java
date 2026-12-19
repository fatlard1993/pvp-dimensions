package justfatlard.pvp_dimensions.gametest;

import justfatlard.pvp_dimensions.api.ArenaRule;
import justfatlard.pvp_dimensions.api.GameRun;

/** The test mod's rule: it counts the seconds it is on for. */
public final class TestRule implements ArenaRule {
	static final String ID = "pvp-dimensions-gametest:test_rule";
	static int ticks;

	@Override
	public String id() {
		return ID;
	}

	@Override
	public String name() {
		return "Test rule";
	}

	@Override
	public String about() {
		return "Counts its seconds";
	}

	@Override
	public void tick(GameRun run) {
		ticks++;
	}
}
