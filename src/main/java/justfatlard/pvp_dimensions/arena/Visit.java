package justfatlard.pvp_dimensions.arena;

import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pandorical.api.Home;
import justfatlard.pandorical.api.Pack;
import justfatlard.pvp_dimensions.PvpDimensions;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * A player's time in an arena, kept on the player: which arena, where they came from, and what
 * they were carrying when they went in (pointer, crafting grid and added slots included), as a
 * Pandorical {@link Pack}.
 *
 * <p>On the player rather than in the arena's records because the two must never disagree about
 * a pack: the player's own save file holds the stash and the inventory side by side, written
 * together, so a crash can lose neither and double neither. It rides through deaths too, since a
 * death in an arena is how a lot of visits end.
 *
 * <p>Saved with the field names this mod always used ({@code stash}, {@code experience},
 * {@code game_mode}, {@code added}), which the pack reads, so a visit begun before the pack moved
 * to Pandorical comes home the same.
 */
public record Visit(String arena, Home home, Pack pack, Optional<String> team) {

	public static final Codec<Visit> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("arena").forGetter(Visit::arena),
		Home.CODEC.fieldOf("home").forGetter(Visit::home),
		Pack.mapCodec("stash").forGetter(Visit::pack),
		Codec.STRING.optionalFieldOf("team").forGetter(Visit::team)
	).apply(instance, Visit::new));

	public static final AttachmentType<Visit> ATTACHMENT = AttachmentRegistry.<Visit>builder()
		.persistent(CODEC)
		.copyOnDeath()
		.buildAndRegister(PvpDimensions.id("visit"));

	/**
	 * Where a visit began, kept after it ended by something else teleporting the player out: Spawn
	 * Lock's jail, say, which notes the arena spot it took them from and sends them back there when it
	 * lets them go. Being turned away from that ground puts them here rather than nowhere they ever were.
	 */
	public static final AttachmentType<Home> LEFT_FROM = AttachmentRegistry.<Home>builder()
		.persistent(Home.CODEC)
		.copyOnDeath()
		.buildAndRegister(PvpDimensions.id("left_from"));

	/** Loads the class, which is what registers the attachment; it must happen at init. */
	public static void init() {}

	public static @Nullable Visit of(ServerPlayer player) {
		return player.getAttached(ATTACHMENT);
	}

	public static void set(ServerPlayer player, @Nullable Visit visit) {
		if (visit == null) player.removeAttached(ATTACHMENT);
		else player.setAttached(ATTACHMENT, visit);
	}

	/** Whether the arena put their own things aside at the door, to hand back at the way out. */
	public boolean isolated() {
		return pack.has(Pack.Part.INVENTORY);
	}

	public Visit withTeam(@Nullable String previous) {
		return new Visit(arena, home, pack, Optional.ofNullable(previous));
	}
}
