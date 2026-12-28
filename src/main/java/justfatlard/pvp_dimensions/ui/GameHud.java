package justfatlard.pvp_dimensions.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.ComponentBuilder;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.HudBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.protocol.ComponentUpdate;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Rounds;
import justfatlard.pvp_dimensions.arena.Scoreboard;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * The scoreboard in the top-left corner of a Pandorical player's screen while a fight is on: each
 * side with its colour or face, its score, and a bar that fills toward the win and eases as it
 * moves. Whoever holds the hill or carries a flag is lit. Players without Pandorical have the same
 * on the action bar, and players with it are spared the action bar's copy.
 *
 * <p>Sent whole when what it shows changes shape, a line more or less, and otherwise only the
 * changes each second, which is what lets the bars glide.
 */
public final class GameHud {
	private GameHud() {}

	/** One drawn board on the screen: where it sits and how wide it is. */
	private record Overlay(String id, String anchor, int x, int y, int width) {}

	/** The game's own board, in the corner for as long as the fight is on. */
	private static final Overlay CORNER = new Overlay("pvp-dimensions:scoreboard", "top_left", 4, 4, 126);
	/** The series, in the middle under the boss bar, for the break between rounds. */
	private static final Overlay SERIES = new Overlay("pvp-dimensions:series", "top_center", 0, 40, 170);
	private static final int ROW = 14;
	private static final int TOP = 16;
	/** How wide a board is that carries a hint, a sentence rather than a number. */
	private static final int HINT_WIDTH = 170;
	/** Letters to a line of a hint at that width, on the safe side: the server cannot measure the client's font. */
	private static final int HINT_LETTERS = 27;
	private static final int TEXT_ROW = 10;
	private static final String LIT = "#FFFFE066";
	private static final String PLAIN = "#FFFFFFFF";

	private record Key(UUID player, String overlay) {}

	/** What each player was last shown on each board, to tell a change of shape from a change of numbers. */
	private static final Map<Key, String> shapes = new ConcurrentHashMap<>();
	/** What each player's boards were last sent, part by part, so only what has changed goes again. */
	private static final Map<Key, Map<String, Map<String, String>>> sent = new ConcurrentHashMap<>();

	public static boolean showing(ServerPlayer player) {
		return shapes.containsKey(new Key(player.getUUID(), CORNER.id()));
	}

	/** Everyone inside a live arena, their boards brought up to date. */
	public static void tick(MinecraftServer server, Arena arena) {
		if (arena.phase != Arena.Phase.LIVE) return;
		boolean between = Rounds.between(arena);
		long now = System.currentTimeMillis();
		for (Arena.Member member : arena.inside()) {
			ServerPlayer player = server.getPlayerList().getPlayer(member.id);
			if (player == null || !PandoricalApi.isAvailable(player) || !PandoricalApi.hasCapability(player, Capabilities.HUD)) continue;
			Scoreboard.Board board = Scoreboard.of(server, arena, member);
			if (board == null) hide(player, CORNER);
			else show(player, CORNER, board);
			if (between) show(player, SERIES, Scoreboard.series(arena, member, now));
			else hide(player, SERIES);
		}
	}

	private static void show(ServerPlayer player, Overlay overlay, Scoreboard.Board board) {
		Key key = new Key(player.getUUID(), overlay.id());
		String shape = shape(board);
		List<ComponentUpdate> now = updates(board, width(overlay, board));
		Map<String, Map<String, String>> before = sent.computeIfAbsent(key, id -> new ConcurrentHashMap<>());
		if (shape.equals(shapes.get(key))) {
			List<ComponentUpdate> changed = new ArrayList<>();
			for (ComponentUpdate update : now) {
				if (!update.changedProps().equals(before.put(update.componentId(), update.changedProps()))) changed.add(update);
			}
			if (!changed.isEmpty()) PandoricalApi.hud().update(player, overlay.id(), changed);
			return;
		}
		shapes.put(key, shape);
		before.clear();
		for (ComponentUpdate update : now) before.put(update.componentId(), update.changedProps());
		PandoricalApi.hud().show(player, build(overlay, board).build());
	}

	/** Every board this draws, taken off the player's screen. */
	public static void hide(ServerPlayer player) {
		hide(player, CORNER);
		hide(player, SERIES);
	}

	private static void hide(ServerPlayer player, Overlay overlay) {
		Key key = new Key(player.getUUID(), overlay.id());
		sent.remove(key);
		if (shapes.remove(key) != null && PandoricalApi.isAvailable(player)) PandoricalApi.hud().hide(player, overlay.id());
	}

	public static void forget(UUID player) {
		shapes.keySet().removeIf(key -> key.player().equals(player));
		sent.keySet().removeIf(key -> key.player().equals(player));
	}

	/** The lines' identities, what the board has and not what it says. */
	private static String shape(Scoreboard.Board board) {
		StringBuilder shape = new StringBuilder();
		for (Scoreboard.Line line : board.lines()) shape.append(line.key()).append(line.face() != null ? "@" + line.face() : "").append('|');
		return shape.append(board.footer() != null).append(footerHeight(board)).append('|').append(hintRows(board)).toString();
	}

	private static int width(Overlay overlay, Scoreboard.Board board) {
		return board.hint() == null ? overlay.width() : Math.max(overlay.width(), HINT_WIDTH);
	}

	private static int hintRows(Scoreboard.Board board) {
		return rows(board.hint());
	}

	/** Lines this takes on a board as wide as a hint's, wrapped word by word as the client will. */
	private static int rows(@Nullable String words) {
		if (words == null) return 0;
		int rows = 1;
		int along = 0;
		for (String word : words.split(" ")) {
			if (along > 0 && along + 1 + word.length() > HINT_LETTERS) {
				rows++;
				along = 0;
			}
			along += (along > 0 ? 1 : 0) + word.length();
		}
		return rows;
	}

	/** A status over a hint takes only the lines it needs, so the two sit together; alone it has room for two. */
	private static int footerHeight(Scoreboard.Board board) {
		return board.footer() == null ? 0 : board.hint() == null ? 20 : rows(board.footer()) * TEXT_ROW + 2;
	}

	private static int height(Scoreboard.Board board) {
		return TOP + board.lines().size() * ROW + footerHeight(board) + hintRows(board) * TEXT_ROW + 2;
	}

	private static HudBuilder build(Overlay overlay, Scoreboard.Board board) {
		int width = width(overlay, board);
		HudBuilder hud = new HudBuilder(overlay.id()).anchor(overlay.anchor()).offset(overlay.x(), overlay.y());
		hud.component(panel("back", 0, 0, width, height(board), "#A0101010").prop(ComponentType.PROP_BORDER, "flat")
			.prop(ComponentType.PROP_BORDER_COLOR, "#50FFFFFF"));
		hud.component(text("title", 4, 4, width - 8, board.title()).prop(ComponentType.PROP_COLOR, "#FFFFD27F"));
		hud.component(text("goal", width - 60, 4, 56, board.goal()).prop(ComponentType.PROP_ALIGN, "right").prop(ComponentType.PROP_COLOR, "#FFA8A8A8"));
		List<Scoreboard.Line> lines = board.lines();
		for (int i = 0; i < lines.size(); i++) {
			Scoreboard.Line line = lines.get(i);
			int y = TOP + i * ROW;
			String id = "r" + i;
			hud.component(panel(id + "_lit", 2, y - 2, width - 4, ROW, line.lit() ? "#30FFFFFF" : "#00000000"));
			if (line.face() != null) {
				hud.component(new ComponentBuilder(id + "_chip", ComponentType.PLAYER_FACE).bounds(4, y, 8, 8)
					.prop(ComponentType.PROP_PLAYER, line.face().toString()));
			} else {
				hud.component(panel(id + "_chip", 4, y, 8, 8, colour(line.colour())));
			}
			hud.component(text(id + "_label", 15, y, width - 64, line.label()).prop(ComponentType.PROP_COLOR, line.lit() ? LIT : PLAIN));
			hud.component(text(id + "_value", width - 50, y, 46, line.value()).prop(ComponentType.PROP_ALIGN, "right")
				.prop(ComponentType.PROP_COLOR, "#FFD8D8D8"));
			hud.component(panel(id + "_track", 15, y + 9, bar(width), 3, "#50000000"));
			hud.component(panel(id + "_fill", 15, y + 9, fill(line, width), 3, colour(line.colour())).prop(ComponentType.PROP_INTERP_TICKS, "10"));
		}
		if (board.footer() != null) {
			hud.component(text("footer", 4, TOP + lines.size() * ROW + 1, width - 8, board.footer())
				.prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(width - 8)).prop(ComponentType.PROP_MAX_LINES, board.hint() == null ? "2" : String.valueOf(rows(board.footer())))
				.prop(ComponentType.PROP_COLOR, "#FFBFBFBF"));
		}
		if (board.hint() != null) {
			hud.component(text("hint", 4, TOP + lines.size() * ROW + 1 + footerHeight(board), width - 8, board.hint())
				.prop(ComponentType.PROP_WRAP_WIDTH, String.valueOf(width - 8)).prop(ComponentType.PROP_MAX_LINES, String.valueOf(hintRows(board)))
				.prop(ComponentType.PROP_COLOR, PLAIN));
		}
		return hud;
	}

	private static List<ComponentUpdate> updates(Scoreboard.Board board, int width) {
		List<ComponentUpdate> updates = new ArrayList<>();
		updates.add(new ComponentUpdate("title", Map.of(ComponentType.PROP_TEXT, board.title())));
		updates.add(new ComponentUpdate("goal", Map.of(ComponentType.PROP_TEXT, board.goal())));
		List<Scoreboard.Line> lines = board.lines();
		for (int i = 0; i < lines.size(); i++) {
			Scoreboard.Line line = lines.get(i);
			String id = "r" + i;
			updates.add(new ComponentUpdate(id + "_lit", Map.of(ComponentType.PROP_BACKGROUND, line.lit() ? "#30FFFFFF" : "#00000000")));
			if (line.face() == null) updates.add(new ComponentUpdate(id + "_chip", Map.of(ComponentType.PROP_BACKGROUND, colour(line.colour()))));
			updates.add(new ComponentUpdate(id + "_label", Map.of(ComponentType.PROP_TEXT, line.label(), ComponentType.PROP_COLOR, line.lit() ? LIT : PLAIN)));
			updates.add(new ComponentUpdate(id + "_value", Map.of(ComponentType.PROP_TEXT, line.value())));
			updates.add(new ComponentUpdate(id + "_fill", Map.of(ComponentType.PROP_WIDTH, String.valueOf(fill(line, width)),
				ComponentType.PROP_BACKGROUND, colour(line.colour()))));
		}
		if (board.footer() != null) updates.add(new ComponentUpdate("footer", Map.of(ComponentType.PROP_TEXT, board.footer())));
		if (board.hint() != null) updates.add(new ComponentUpdate("hint", Map.of(ComponentType.PROP_TEXT, board.hint())));
		return updates;
	}

	private static int bar(int width) {
		return width - 19;
	}

	private static int fill(Scoreboard.Line line, int width) {
		return Math.round(bar(width) * line.fill());
	}

	private static ComponentBuilder panel(String id, int x, int y, int w, int h, String background) {
		return new ComponentBuilder(id, ComponentType.PANEL).bounds(x, y, w, h)
			.prop(ComponentType.PROP_BACKGROUND, background).prop(ComponentType.PROP_BORDER, "none");
	}

	private static ComponentBuilder text(String id, int x, int y, int w, @Nullable String words) {
		return new ComponentBuilder(id, ComponentType.TEXT).bounds(x, y, w, 9)
			.prop(ComponentType.PROP_TEXT, words == null ? "" : words).prop(ComponentType.PROP_SHADOW, "true");
	}

	private static String colour(int argb) {
		return String.format("#%08X", argb);
	}
}
