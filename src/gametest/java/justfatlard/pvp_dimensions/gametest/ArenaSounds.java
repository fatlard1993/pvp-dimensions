package justfatlard.pvp_dimensions.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import justfatlard.pandorical.api.AmbienceMood;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.arena.Ambience;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Voices;
import justfatlard.pvp_dimensions.preset.Kinds;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import justfatlard.pvp_dimensions.preset.Sounds;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;

/**
 * A player in an arena whose preset sounds tense hears Pandorical's tense, as it expands it, with
 * the preset's own say over it: its hush in place of the mood's, and the birds the mood silences
 * played. Their client is sent each of those by pvp-dimensions' name, and once the arena ends and
 * they are home, each is sent back to nought. A preset saved when a mood was written out as its
 * strands reads back as that mood, and the editor offers Pandorical's moods by their labels.
 *
 * <p>The arenas' own composed sounds, the mode change's swell and the giant's wind-up and smash,
 * each load on the client with their patterns and name only sounds the game has.
 */
public final class ArenaSounds implements FabricClientGameTest {
	private static final String HUSH = "pvp-dimensions|hush";
	private static final String BIRDS = "pvp-dimensions|mute:pandorical:birds";
	private static final String BIRDS_PLAYED = "pvp-dimensions|play:pandorical:birds";
	private static final String INSECTS = "pvp-dimensions|mute:pandorical:insects";
	private static final String WIND = "pvp-dimensions|play:pandorical:wind_howl_low";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			composedLoad(context);
			check(heard(HUSH) == 0.0F && heard(BIRDS) == 0.0F, "the arena's sounds were sent before there was an arena");

			server.runOnServer(s -> {
				Preset preset = Kinds.DEATHMATCH.make();
				preset.waitingRoom = false;
				Sounds.setMood(preset, "tense");
				check("tense".equals(Sounds.moodKey(preset)), "the tense mood does not read back as tense");
				moodIsPandoricals(preset);
				// The preset's own say over the mood: half hushed, and the birds tense silences played.
				preset.hush = 50;
				Sounds.press(preset, "birds");
				Map<String, Float> expected = new HashMap<>(PandoricalApi.moodValues("pvp-dimensions", "tense"));
				expected.put(HUSH, 0.5F);
				expected.remove(BIRDS);
				expected.put(BIRDS_PLAYED, 1.0F);
				check(Ambience.wanted(preset).equals(expected),
					"a tense preset with its own hush and birds asks for " + Ambience.wanted(preset) + ", not " + expected);
				oldMoodsReadBack();
				editorOffersPandoricalsMoods(preset);
				Arenas.Pending pending = Arenas.start(s, connection.getServerPlayer(), "sounds-test", preset,
					new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), complaint -> {
						throw new AssertionError("the arena would not start: " + complaint);
					});
				check(pending != null, "no arena");
			});
			server.waitFor(s -> arena(s) != null && arena(s).phase == Arena.Phase.LIVE
				&& connection.getServerPlayer().level().dimension().equals(arena(s).dimension), 2400);

			context.waitFor(client -> Math.abs(heard(HUSH) - 0.5F) < 0.001F && heard(BIRDS) == 0.0F && heard(BIRDS_PLAYED) == 1.0F
				&& heard(INSECTS) == 1.0F && heard(WIND) == 1.0F, 200);

			server.runOnServer(s -> Arenas.end(s, arena(s), "the test is done"));
			server.waitFor(s -> !justfatlard.pvp_dimensions.arena.Places.isArena(connection.getServerPlayer().level().dimension()), 1200);
			context.waitFor(client -> heard(HUSH) == 0.0F && heard(BIRDS_PLAYED) == 0.0F && heard(INSECTS) == 0.0F && heard(WIND) == 0.0F, 200);
		}
	}

	private static void composedLoad(ClientGameTestContext context) {
		Map<SoundEvent, Integer> voices = Map.of(Voices.MODE_CHANGE, 2, Voices.GIANT_WINDUP, 4, Voices.GIANT_SMASH, 2);
		for (var voice : voices.entrySet()) {
			Identifier id = voice.getKey().location();
			Object composed = context.computeOnClient(client -> call(strands(), null, "composed", id));
			check(composed != null, id + " was not loaded as a composed sound");
			List<?> steps = (List<?>) call(composed.getClass(), composed, "pattern");
			check(steps.size() == voice.getValue(), id + " lost its pattern: " + steps);
			List<?> named = (List<?>) call(composed.getClass(), composed, "sounds");
			check(!named.isEmpty(), id + " names no sounds");
			for (Object each : named) {
				check(context.computeOnClient(client -> client.getSoundManager().getSoundEvent((Identifier) each)) != null,
					id + " names " + each + ", which the game has no sound for");
			}
		}
	}

	private static Class<?> strands() {
		try {
			return Class.forName("justfatlard.pandorical.client.ambience.Strands");
		} catch (ClassNotFoundException e) {
			throw new AssertionError("Pandorical has no Strands to ask for composed sounds", e);
		}
	}

	private static Object call(Class<?> type, Object on, String method, Object... args) {
		try {
			for (var each : type.getMethods()) {
				if (each.getName().equals(method) && each.getParameterCount() == args.length) return each.invoke(on, args);
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("could not ask Pandorical's " + type.getSimpleName() + "." + method, e);
		}
		throw new AssertionError("Pandorical's " + type.getSimpleName() + " has no " + method);
	}

	/** A preset's mood alone asks for exactly what Pandorical's mood of that name sends. */
	private static void moodIsPandoricals(Preset preset) {
		Map<String, Float> pandoricals = PandoricalApi.moodValues("pvp-dimensions", "tense");
		check(!pandoricals.isEmpty() && pandoricals.containsKey(WIND), "Pandorical has no tense mood with a low wind: " + pandoricals);
		check(Ambience.wanted(preset).equals(pandoricals), "a tense preset asks for " + Ambience.wanted(preset) + ", not Pandorical's tense " + pandoricals);
	}

	/** Presets saved when each mood was written out as its hush and strands, stormy's thunder and all, read back as the mood. */
	private static void oldMoodsReadBack() {
		JsonObject tense = new JsonObject();
		tense.addProperty("hush", 70);
		tense.add("ambience_play", array("wind_howl_low"));
		tense.add("ambience_mute", array("birds", "insects", "songbird_trill", "songbird_rising", "songbird_tsee", "crickets", "owl"));
		Preset read = Presets.read(tense);
		check(read.mood.equals("pandorical:tense") && read.hush == 0 && read.ambiencePlay.isEmpty() && read.ambienceMute.isEmpty(),
			"an old tense preset reads back as mood '" + read.mood + "', hush " + read.hush + ", " + read.ambiencePlay + " / " + read.ambienceMute);
		JsonObject stormy = new JsonObject();
		stormy.addProperty("hush", 40);
		stormy.add("ambience_play", array("wind_howl_high", "gust_sweeping", "distant_rumble"));
		stormy.add("ambience_mute", array("birds", "songbird_trill", "songbird_rising", "songbird_tsee", "owl"));
		read = Presets.read(stormy);
		check(read.mood.equals("pandorical:stormy") && read.ambiencePlay.isEmpty(), "an old stormy preset reads back as mood '" + read.mood + "' playing " + read.ambiencePlay);
		check(!Ambience.wanted(read).containsKey("pvp-dimensions|play:pandorical:distant_rumble"), "an old stormy preset still rolls thunder that isn't there");
		// A mood saved by name survives the round trip, and one of the preset's own strands with it.
		Preset kept = Presets.copy(Presets.read(tense));
		kept.ambienceMute.add("pandorical:frogs");
		kept = Presets.copy(kept);
		check(kept.mood.equals("pandorical:tense") && kept.ambienceMute.equals(List.of("pandorical:frogs")), "a mood and a strand don't survive saving: " + kept.mood + " " + kept.ambienceMute);
	}

	private static void editorOffersPandoricalsMoods(Preset preset) {
		List<String> offered = Sounds.moodOptions(preset).stream().map(option -> option.value() + "=" + option.label()).toList();
		for (AmbienceMood mood : PandoricalApi.moods().values()) {
			String key = mood.id().getNamespace().equals("pandorical") ? mood.id().getPath() : mood.id().toString();
			check(offered.contains(key + "=" + mood.label()), "the editor doesn't offer " + mood.id() + " as " + mood.label() + ": " + offered);
		}
		check(offered.size() == PandoricalApi.moods().size(), "the editor offers more than Pandorical's moods: " + offered);
	}

	private static JsonArray array(String... names) {
		JsonArray array = new JsonArray();
		for (String name : names) array.add(name);
		return array;
	}

	/**
	 * What the client was last sent by this name, as Pandorical's ambience holds it. Its client
	 * classes are on the game's classpath but not the tests' compile one, so it is asked by name.
	 */
	private static float heard(String name) {
		try {
			return (float) Class.forName("justfatlard.pandorical.client.ambience.Ambience")
				.getMethod("sent", String.class).invoke(null, name);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Pandorical's client ambience can't be asked what it was sent", e);
		}
	}

	private static Arena arena(MinecraftServer server) {
		List<Arena> running = Arenas.running(server);
		return running.isEmpty() ? null : running.get(0);
	}

	private static void check(boolean ok, String complaint) {
		if (!ok) throw new AssertionError(complaint);
	}
}
