package justfatlard.pvp_dimensions.gametest;

import static justfatlard.pvp_dimensions.gametest.Tables.check;

import java.nio.file.Files;
import java.nio.file.Path;
import justfatlard.pvp_dimensions.preset.Preset;
import justfatlard.pvp_dimensions.preset.Presets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Presets are written off the server thread, in the order they were saved and deleted: saved
 * twice then deleted, the file is gone; saved, it holds the last save, whole, with nothing left
 * beside it.
 */
public final class PresetsLandOnDisk implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runOnServer(s -> {
				Preset preset = new Preset();
				preset.name = "Disk Check";
				String id = Presets.save(null, preset);
				Path file = Presets.folder().resolve(id + ".json");

				preset.rounds = 4;
				Presets.save(id, preset);
				Presets.settle();
				check(Files.exists(file), "a saved preset was not written");
				check(!Files.exists(file.resolveSibling(id + ".json.tmp")), "a saved preset left its temporary file");
				try {
					var json = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
					check(Presets.readFile(json).rounds == 4, "the file holds an earlier save, not the last");
				} catch (java.io.IOException e) {
					throw new AssertionError("the saved preset could not be read back", e);
				}

				Presets.save(id, preset);
				Presets.delete(id);
				Presets.settle();
				check(!Files.exists(file), "a preset saved and then deleted is still on disk");
			});
		}
	}
}
