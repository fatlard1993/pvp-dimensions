package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.arena;
import static justfatlard.pvp_dimensions.gametest.Tables.check;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pvp_dimensions.Access;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.preset.Field;
import justfatlard.pvp_dimensions.preset.Fields;
import justfatlard.pvp_dimensions.preset.ItemList;
import justfatlard.pvp_dimensions.preset.Kit;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * What the docs site says, asked of the running mod: every setting a preset has, written to
 * {@code site/settings.json} for its settings page, and the presets and commands its first-preset
 * page tells a reader to paste, taken from the page and run as they are written there.
 *
 * <p>Only with {@code -Ppictures}, which is how {@code site/shots/take} runs it.
 */
public final class SiteFacts implements FabricClientGameTest {
	private static final Pattern FILE = Pattern.compile("`([a-z0-9_]+)\\.json`:\\n\\n```json\\n(.*?)```", Pattern.DOTALL);
	private static final Pattern TYPED = Pattern.compile("```text\\n(.*?)```", Pattern.DOTALL);
	/** Options past this many are a kind of thing (a biome, a mob) rather than a list worth reading. */
	private static final int LISTED = 40;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Pictures.wanted()) return;
		Path site = Path.of("").toAbsolutePath().getParent().getParent().getParent().resolve("site");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.runOnServer(s -> {
				Access.grant(connection.getServerPlayer(), Access.Tier.ADMIN);
				write(site.resolve("settings.json"), new Settings().json());
			});
			asWritten(server, connection, read(site.resolve("pages/first-preset.md")));
			System.out.println("[pvp-dimensions test] PASSED SiteFacts");
		}
	}

	/** Each file put where the page says and the folder read as a server's start reads it; then each command typed. */
	private static void asWritten(TestServerContext server, TestServerConnection connection, String page) {
		Map<String, String> files = new LinkedHashMap<>();
		for (Matcher file = FILE.matcher(page); file.find();) files.put(file.group(1), file.group(2));
		check(files.size() == 2, "the page has " + files.size() + " preset files, not two");
		server.runOnServer(s -> {
			Presets.settle();
			files.forEach((id, json) -> write(Presets.folder().resolve(id + ".json"), json));
			Presets.load(s);
			for (String id : files.keySet()) check(Presets.get(id) != null && Presets.missing(id).isEmpty(), id + " did not load");

			Preset first = Presets.get("first_to_five");
			check(first.goal == Preset.Goal.KILLS && first.killTarget == 5 && first.pvp && first.waitingRoom, "first_to_five is not the game the page says");
			check(first.lifeMinutes == 30 && first.size == 6 && first.mode == Preset.Mode.FFA && first.biome.equals("minecraft:plains"), "the defaults are not the ones the page says");
			Preset duel = Presets.get("nether_duel");
			check(duel.teamsOn() && duel.livesCount == 3 && duel.lives == Preset.Lives.PLAYER && duel.endWhenOneSideLeft, "nether_duel is not the game the page says");
			check(duel.world == Preset.World.NETHER && duel.biome.equals("minecraft:crimson_forest") && duel.size == 5 && duel.lifeMinutes == 15, "nether_duel is not on the ground the page says");
			check(duel.entryKit.stacks().size() == 4, "nether_duel's kit is " + duel.entryKit.describe(9));
		});

		List<String> typed = new ArrayList<>();
		for (Matcher block = TYPED.matcher(page); block.find();) typed.addAll(block.group(1).lines().toList());
		check(typed.stream().filter(line -> line.startsWith("/pvp start ")).count() == 2, "the page starts something this does not expect: " + typed);
		typed.add("/pvp start nether_duel");
		for (String line : typed) {
			server.runOnServer(s -> {
				boolean[] did = new boolean[1];
				s.getCommands().performPrefixedCommand(connection.getServerPlayer().createCommandSourceStack()
					.withCallback((worked, result) -> did[0] |= worked && result > 0), line);
				check(did[0], line + " was refused");
			});
			if (line.endsWith("kill_target 5")) check(server.computeOnServer(s -> Presets.get("deathmatch").killTarget) == 5, "the kill target did not change");
			if (!line.startsWith("/pvp start ")) continue;
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LOBBY && Arenas.of(connection.getServerPlayer()) != null, 2400);
			server.runOnServer(s -> {
				Arenas.goLive(s, arena(s));
				check(arena(s).phase == Arena.Phase.LIVE, line + " never began");
				Arenas.end(s, arena(s), "it plays");
			});
			server.waitFor(s -> arena(s) == null && connection.getServerPlayer().level() == s.overworld(), 400);
		}
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void write(Path file, String text) {
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * Every setting there is. A preset shows only the settings its game has, so this starts from a
	 * new one and turns each thing over in turn, keeping every setting that comes to light and what
	 * brought it, then does the same from there.
	 */
	private static final class Settings {
		private static final int DEEP = 4;

		/** A preset, and the changes to a new one that made it. */
		private record State(Preset preset, List<Change> changes) {}

		private record Change(String label, String value) {}

		private static final class Found {
			final Field field;
			final Preset preset;
			/** The changes that show it, all but the last, and then what the last may be. */
			final List<Change> before;
			final Map<String, Set<String>> last = new LinkedHashMap<>();
			final Set<String> options = new LinkedHashSet<>();

			Found(Field field, Preset preset, List<Change> before) {
				this.field = field;
				this.preset = preset;
				this.before = before;
			}
		}

		private final Map<String, Found> found = new LinkedHashMap<>();
		private final List<String> order = new ArrayList<>();
		private final List<State> ways = new ArrayList<>();
		private final JsonObject fresh = Presets.write(new Preset());
		private final JsonObject unsaid = Presets.write(Presets.read(new JsonObject()));
		private final Set<String> filed = new LinkedHashSet<>();

		String json() {
			ArrayDeque<State> open = new ArrayDeque<>();
			State start = new State(Presets.copy(new Preset()), List.of());
			note(start);
			open.add(start);
			follow(start, "mode", "teams", "loadout.add", "do", "loadout.0.cap", "3");
			while (!open.isEmpty()) {
				State at = open.removeFirst();
				for (Field field : Fields.of(at.preset)) {
					for (String value : values(field, at.preset)) {
						Preset turned = Presets.copy(at.preset);
						Field same = Fields.find(turned, field.key);
						if (same == null || !turn(same, turned, value)) continue;
						String said = field instanceof Field.Items ? "anything in it" : same.display(turned);
						List<Change> changes = new ArrayList<>(at.changes);
						changes.add(new Change(field.label.isEmpty() ? field.display(at.preset) : field.label, said));
						State next = new State(turned, changes);
						if (note(next) && changes.size() < DEEP) open.add(next);
					}
				}
			}
			ways.forEach(this::note);
			JsonObject all = new JsonObject();
			JsonArray settings = new JsonArray();
			for (String key : order) settings.add(entry(found.get(key)));
			all.add("settings", settings);
			JsonArray unfound = new JsonArray();
			for (String key : fresh.keySet()) if (!filed.contains(key)) unfound.add(key);
			all.add("file_only", unfound);
			return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(all).replace("  ", "\t") + "\n";
		}

		/** One way in by hand, for a setting that needs several others which bring nothing new to light together. */
		private void follow(State from, String... keysAndValues) {
			State at = from;
			for (int i = 0; i < keysAndValues.length; i += 2) {
				Preset turned = Presets.copy(at.preset);
				Field field = Fields.find(turned, keysAndValues[i]);
				check(field != null, "no setting " + keysAndValues[i] + " on the way");
				String label = field.label.isEmpty() ? field.display(at.preset) : field.label;
				if (field instanceof Field.Action action) action.run(turned);
				else check(turn(field, turned, keysAndValues[i + 1]), keysAndValues[i] + " refused " + keysAndValues[i + 1]);
				List<Change> changes = new ArrayList<>(at.changes);
				changes.add(new Change(label, field.display(turned)));
				at = new State(turned, changes);
			}
			ways.add(at);
		}

		/** A list's rows are all alike, so the first speaks for the rest. */
		private static boolean repeat(String key) {
			return key.matches(".*\\.[1-9]\\d*(\\..*)?");
		}

		private static boolean told(Field field) {
			return !(field instanceof Field.Heading || field instanceof Field.Note || field instanceof Field.Picture) && !repeat(field.key);
		}

		/** Whether this preset shows a setting, or a choice of one, not seen before. */
		private boolean note(State state) {
			boolean news = false;
			String above = null;
			for (Field field : Fields.of(state.preset)) {
				if (!told(field)) continue;
				List<Change> before = state.changes.isEmpty() ? List.of() : state.changes.subList(0, state.changes.size() - 1);
				Found known = found.get(field.key);
				if (known == null) {
					known = new Found(field, state.preset, before);
					found.put(field.key, known);
					order.add(above == null ? 0 : order.indexOf(above) + 1, field.key);
					news = true;
				}
				if (!state.changes.isEmpty() && known.before.equals(before) && Fields.find(BASE, field.key) == null) {
					Change last = state.changes.getLast();
					known.last.computeIfAbsent(last.label, label -> new LinkedHashSet<>()).add(last.value);
				}
				if (field instanceof Field.Choice choice) {
					for (Field.Choice.Option option : choice.options(state.preset)) news |= known.options.add(option.value() + "\t" + option.label());
				}
				above = field.key;
			}
			return news;
		}

		private static final Preset BASE = new Preset();

		/** What to try a setting at: each choice of a short list, on and off, the ends of a number. */
		private static List<String> values(Field field, Preset preset) {
			return switch (field) {
				case Field.Toggle toggle -> List.of(toggle.get(preset) ? "off" : "on");
				case Field.Choice choice -> {
					List<String> all = choice.suggestions(preset);
					yield all.size() > LISTED ? List.of() : all.stream().filter(value -> !value.equals(choice.value(preset))).toList();
				}
				case Field.Number number -> {
					List<String> stops = number.suggestions(preset);
					yield stops.stream().filter(stop -> stop.equals(stops.getFirst()) || stop.equals(stops.get(Math.min(3, stops.size() - 1))))
						.filter(stop -> !stop.equals(String.valueOf(number.get(preset)))).toList();
				}
				case Field.Items items -> items.stacks(preset).isEmpty() ? List.of("fill") : List.of();
				case Field.Action action when action.key.endsWith(".add") -> List.of("do");
				default -> List.of();
			};
		}

		private static boolean turn(Field field, Preset preset, String value) {
			if (field instanceof Field.Items items) {
				items.store(preset, Kit.laid(ItemList.of("minecraft:dirt", 1).stacks()));
				return true;
			}
			return field.set(preset, value) == null;
		}

		private JsonObject entry(Found one) {
			Field field = one.field;
			JsonObject json = new JsonObject();
			json.addProperty("key", field.key);
			json.addProperty("tab", field.section.label);
			json.addProperty("label", field.label);
			json.addProperty("help", field.help());
			json.addProperty("kind", field.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT));
			List<String> file = filed(one);
			filed.addAll(file);
			JsonArray keys = new JsonArray();
			file.forEach(keys::add);
			json.add("file", keys);
			json.addProperty("starts", field.display(one.preset));
			if (file.size() == 1 && file.getFirst().equals(field.key)) {
				JsonElement now = fresh.get(field.key);
				if (now != null && now.isJsonPrimitive()) {
					json.add("default", now);
					// Left out of a hand-written file, a few settings read as they did before they existed.
					if (!now.equals(unsaid.get(field.key))) json.add("left_out", unsaid.get(field.key));
				}
			}
			if (field instanceof Field.Number number) {
				JsonArray stops = new JsonArray();
				JsonArray refused = new JsonArray();
				Preset each = Presets.copy(one.preset);
				// Stepped to as the editor's arrows do, since a command may refuse a number the editor has
				while (number.canStep(each, -1)) number.step(each, -1);
				List<String> values = number.suggestions(one.preset);
				for (int i = 0; i < values.size(); i++) {
					if (i > 0) number.step(each, 1);
					int stop = Integer.parseInt(values.get(i));
					check(number.get(each) == stop, field.key + " stepped to " + number.get(each) + ", not " + stop);
					JsonArray pair = new JsonArray();
					pair.add(stop);
					pair.add(number.display(each));
					stops.add(pair);
					if (number.set(Presets.copy(one.preset), values.get(i)) != null) refused.add(stop);
				}
				json.add("stops", stops);
				if (!refused.isEmpty()) json.add("refused", refused);
			}
			if (field instanceof Field.Choice) {
				json.addProperty("choices", one.options.size());
				if (one.options.size() <= LISTED) {
					JsonArray options = new JsonArray();
					for (String option : one.options) {
						JsonArray pair = new JsonArray();
						for (String part : option.split("\t", 2)) pair.add(part);
						options.add(pair);
					}
					json.add("options", options);
				}
			}
			if (field instanceof Field.Text text) json.addProperty("longest", text.maxLength);
			if (field instanceof Field.Grid grid) {
				JsonArray cells = new JsonArray();
				json.addProperty("choices", grid.cells(one.preset).size());
				if (grid.cells(one.preset).size() <= LISTED) grid.cells(one.preset).forEach(cell -> cells.add(cell.key()));
				json.add("cells", cells);
			}
			if (Fields.find(BASE, field.key) == null) {
				JsonArray shows = new JsonArray();
				for (Change change : one.before) shows.add(when(change.label, List.of(change.value)));
				JsonArray last = new JsonArray();
				one.last.forEach((label, values) -> last.add(when(label, values)));
				shows.add(last);
				json.add("shows", shows);
			}
			return json;
		}

		private static JsonArray when(String label, java.util.Collection<String> values) {
			JsonArray change = new JsonArray();
			change.add(label);
			JsonArray all = new JsonArray();
			values.forEach(all::add);
			change.add(all);
			return change;
		}

		/** Where a preset's file keeps this setting: whatever in it differs once the setting is changed. */
		private static List<String> filed(Found one) {
			JsonObject before = Presets.write(one.preset);
			Set<String> changed = new LinkedHashSet<>();
			for (String value : tries(one.field, one.preset)) {
				Preset turned = Presets.copy(one.preset);
				Field same = Fields.find(turned, one.field.key);
				if (same == null) continue;
				if (same instanceof Field.Action action) action.run(turned);
				else if (!turn(same, turned, value)) continue;
				JsonObject after = Presets.write(turned);
				Set<String> keys = new LinkedHashSet<>(before.keySet());
				keys.addAll(after.keySet());
				for (String key : keys) if (!java.util.Objects.equals(before.get(key), after.get(key))) changed.add(key);
				// A second click can be kept somewhere else: a sound silenced is in one list and played in another
				if (same instanceof Field.Grid && turn(same, turned, value)) {
					JsonObject again = Presets.write(turned);
					for (String key : again.keySet()) if (!java.util.Objects.equals(before.get(key), again.get(key))) changed.add(key);
				}
			}
			return changed.contains(one.field.key) ? List.of(one.field.key) : List.copyOf(changed);
		}

		private static List<String> tries(Field field, Preset preset) {
			return switch (field) {
				case Field.Text text -> List.of("Another");
				case Field.BlockRef block -> List.of(block.get(preset).equals("minecraft:gold_block") ? "minecraft:stone" : "minecraft:gold_block");
				case Field.Items items -> List.of("fill");
				case Field.Action action -> List.of("do");
				case Field.Grid grid -> grid.cells(preset).stream().map(Field.Grid.Cell::key).limit(1).toList();
				case Field.Choice choice -> choice.suggestions(preset).stream().filter(value -> !value.equals(choice.value(preset))).limit(12).toList();
				default -> values(field, preset);
			};
		}
	}
}
