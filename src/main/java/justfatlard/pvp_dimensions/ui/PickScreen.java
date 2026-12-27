package justfatlard.pvp_dimensions.ui;

import java.util.List;
import java.util.Map;
import justfatlard.pandorical.api.ComponentType;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.ScreenApi;
import justfatlard.pandorical.api.ScreenBuilder;
import justfatlard.pvp_dimensions.Say;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Loadouts;
import justfatlard.pvp_dimensions.arena.Teams;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.preset.Kit;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.TeamColors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import static justfatlard.pvp_dimensions.ui.Ui.*;

/**
 * What a player picks on the way in: a team, when they arrive with the fight already on and so
 * never stood on a colour in a waiting room, and a loadout where there are several. Teams that
 * would be made uneven can't be joined; a loadout at its cap can't be taken, and says who has it,
 * as far as its cap lets them know. A loadout picked closes the screen; so does Done.
 */
public final class PickScreen {
	private PickScreen() {}

	public static final String TYPE = "pvp-dimensions:pick";
	private static final int WIDTH = 236;
	/** The last choice each player was shown, by its screen's id. */
	private static final Map<java.util.UUID, String> sent = new java.util.concurrent.ConcurrentHashMap<>();
	private static final int ROW = 30;
	private static final int SHOWN = 5;
	/** What stands under the loadouts: Done, and the edge. */
	private static final int BELOW = BUTTON + 2 + PAD;

	/** The loadouts, scrolling where the window hasn't the room for them all. */
	private record Rows(int y, int shown, int count, List<justfatlard.pandorical.protocol.ComponentDef> rows) {}

	private static int rowsShown(int count, int room) {
		return Math.clamp(room / ROW, 1, count);
	}

	static void register(ScreenApi screens) {
		screens.onActionFallback(TYPE, PickScreen::pressed);
		screens.onClose(TYPE, PickScreen::closed);
	}

	/** Whether this arena has a team to pick now: a fight already on, with teams. */
	public static boolean teamsToPick(Arena arena) {
		return arena.phase == Arena.Phase.LIVE && arena.preset.teamsOn();
	}

	public static void show(ServerPlayer player, Arena arena) {
		Preset preset = arena.preset;
		Arena.Member member = arena.member(player.getUUID());
		if (member == null) return;
		int inner = WIDTH - PAD * 2;
		boolean teams = teamsToPick(arena);
		boolean loadouts = preset.picksLoadout();
		int y = 20;
		ScreenBuilder screen = new ScreenBuilder(TYPE).title(teams ? "Join the fight" : "Pick a loadout").pauseGame(false);
		List<justfatlard.pandorical.api.ComponentBuilder> parts = new java.util.ArrayList<>();
		parts.add(text("title", PAD, 7, teams ? "Join the fight" : "Pick a loadout"));

		if (teams) {
			parts.add(faint("team_note", PAD, y, "Your team, while you've only just arrived"));
			y += 12;
			int each = (inner - 2 * (preset.teams - 1)) / preset.teams;
			for (int team = 0; team < preset.teams; team++) {
				TeamColors.Colour colour = TeamColors.of(team);
				boolean open = team == member.team || Teams.open(arena, team, member);
				var button = button("team:" + team, PAD + team * (each + 2), y, each, BUTTON, clip(colour.name(), 7) + " " + arena.teamSize(team),
					open ? "Join " + colour.name() : "Too many on " + colour.name() + " already")
					.prop(ComponentType.PROP_ACCENT, String.format("#%08X", 0xFF000000 | colour.team().rgb()))
					.prop(ComponentType.PROP_ENABLED, String.valueOf(open));
				if (team == member.team) button.prop(ComponentType.PROP_STYLE, "pressed");
				parts.add(button);
			}
			y += BUTTON + 6;
		}

		Rows listed = null;
		if (loadouts) {
			parts.add(faint("loadout_note", PAD, y, member.picked ? "A new pick counts just after spawning" : "The first is yours unless you pick"));
			y += 12;
			int count = preset.loadoutCount();
			int shown = rowsShown(count, PandoricalApi.screens().viewport(player).height() - y - BELOW);
			int wide = inner - (shown < count ? 6 : 0);
			List<justfatlard.pandorical.protocol.ComponentDef> rows = new java.util.ArrayList<>();
			for (int i = 0; i < count; i++) {
				int rowY = i * ROW;
				boolean mine = member.loadout == i;
				boolean full = !mine && Loadouts.full(arena, i, member);
				Kit kit = preset.loadoutKit(i);
				List<Arena.Member> holders = Loadouts.holders(arena, i, member);
				String who = holders.isEmpty() ? "" : "Taken by " + String.join(", ", holders.stream().map(holder -> holder.name).toList()) + ". ";
				String cap = Loadouts.capWords(arena, i);
				var row = button("pick:" + i, 0, rowY, wide, ROW - 2, "", who + (cap.isEmpty() ? "" : cap.substring(0, 1).toUpperCase() + cap.substring(1) + ". ") + kit.describe(5))
					.prop(ComponentType.PROP_ENABLED, String.valueOf(!full));
				if (mine && member.picked) row.prop(ComponentType.PROP_STYLE, "pressed");
				rows.add(row.build());
				rows.add(icon("icon:" + i, 5, rowY + 6, Loadouts.icon(preset, i), 1F).build());
				int having = Loadouts.taken(arena, i, member) + (mine ? 1 : 0);
				String of = preset.loadoutCap(i) > 0 ? "  " + having + "/" + preset.loadoutCap(i) : "";
				rows.add(lit("name:" + i, 26, rowY + 5, clip(preset.loadoutName(i), 14) + of + (mine && member.picked ? "  ✔" : "")).build());
				String under = full ? "Full" : Loadouts.respawnWords(preset, i);
				if (!under.isEmpty()) rows.add(litFaint("respawn:" + i, 26, rowY + 16, clip(under, 22)).build());
				List<ItemStack> stacks = kit.stacks();
				for (int k = 1; k < stacks.size() && k <= SHOWN; k++) {
					ItemStack stack = stacks.get(k);
					int x = wide - 4 - (SHOWN - k + 1) * 17;
					rows.add(icon("kit:" + i + ":" + k, x, rowY + 6, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount()).build());
				}
			}
			listed = new Rows(y, shown, count, rows);
			y += shown * ROW;
		}
		parts.add(button("done", PAD + inner - 50, y + 2, 50, BUTTON, "Done", "Keep what you have"));
		y += BUTTON + 2 + PAD;

		screen.size(WIDTH, y);
		screen.panel("dialog", 0, 0, WIDTH, y, panel());
		for (var part : parts) screen.component(part);
		if (listed != null) {
			screen.scrollPanel("loadouts", PAD, listed.y(), inner, listed.shown() * ROW, Map.of(
				ComponentType.PROP_ITEM_HEIGHT, String.valueOf(ROW),
				ComponentType.PROP_VISIBLE_ITEMS, String.valueOf(listed.shown()),
				ComponentType.PROP_TOTAL_ITEMS, String.valueOf(listed.count()),
				ComponentType.PROP_SHOW_SCROLLBAR, String.valueOf(listed.shown() < listed.count()),
				ComponentType.PROP_BACKGROUND, "#00000000"), listed.rows());
		}
		var built = screen.build();
		sent.put(player.getUUID(), built.screenId());
		PandoricalApi.screens().open(player, built);
	}

	private static void pressed(ServerPlayer player, Map<String, String> data) {
		String id = data.get(ScreenApi.FALLBACK_COMPONENT_ID_KEY);
		if (id == null) return;
		Arena arena = Arenas.of(player);
		Arena.Member member = arena == null ? null : arena.member(player.getUUID());
		if (member == null) {
			close(player);
			return;
		}
		if (id.equals("done")) {
			member.picked = true;
			close(player);
			return;
		}
		try {
			if (id.startsWith("team:")) {
				String problem = Travel.changeTeam(player, arena, member, Integer.parseInt(id.substring(5)));
				if (problem != null) Say.bar(player, problem);
				show(player, arena);
			} else if (id.startsWith("pick:")) {
				Loadouts.pick(player, arena, member, Integer.parseInt(id.substring(5)));
				close(player);
			}
		} catch (NumberFormatException ignored) {
			close(player);
		}
	}

	/** Put away without a pick: they have the first loadout, and are told so, and that it can still be changed. */
	private static void closed(ServerPlayer player) {
		Arena arena = Arenas.of(player);
		Arena.Member member = arena == null ? null : arena.member(player.getUUID());
		if (member == null || member.picked || !arena.preset.picksLoadout()) return;
		justfatlard.pvp_dimensions.PvpDimensions.LOGGER.info("{} put the choice away without picking in {}", player.getGameProfile().name(), arena.title());
		Say.to(player, Say.line("You have " + arena.preset.loadoutName(member.loadout) + " until you pick. ").append(Say.button("Pick a loadout", "/pvp loadout")));
	}

	/** Whether the choice was sent and nothing has said it was put away. */
	public static boolean supposedlyOpen(ServerPlayer player) {
		String shown = sent.get(player.getUUID());
		return shown != null && shown.equals(PandoricalApi.getOpenScreenId(player.getUUID()));
	}

	public static void forget(java.util.UUID player) {
		sent.remove(player);
	}

	private static void close(ServerPlayer player) {
		String open = PandoricalApi.getOpenScreenId(player.getUUID());
		if (open != null) PandoricalApi.screens().close(player, open);
	}
}
