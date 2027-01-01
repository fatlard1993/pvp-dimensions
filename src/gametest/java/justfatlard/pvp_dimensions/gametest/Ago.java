package justfatlard.pvp_dimensions.gametest;

import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.Map;
import java.util.UUID;

/** Something that happened to a player made to have happened longer ago, where the game goes by the real clock. */
final class Ago {
	private Ago() {}

	/**
	 * @param kept the map by player of moments, or of records each with the moment it was made as its {@code at}
	 * @return whether there was one to put back
	 */
	static boolean by(long millis, Class<?> keeper, String kept, UUID player) {
		try {
			Field field = keeper.getDeclaredField(kept);
			field.setAccessible(true);
			@SuppressWarnings("unchecked")
			Map<UUID, Object> all = (Map<UUID, Object>) field.get(null);
			Object record = all.get(player);
			if (record == null) return false;
			if (record instanceof Long at) {
				all.put(player, at - millis);
				return true;
			}
			RecordComponent[] parts = record.getClass().getRecordComponents();
			Class<?>[] types = new Class<?>[parts.length];
			Object[] values = new Object[parts.length];
			for (int i = 0; i < parts.length; i++) {
				types[i] = parts[i].getType();
				parts[i].getAccessor().setAccessible(true);
				values[i] = parts[i].getAccessor().invoke(record);
				if (parts[i].getName().equals("at")) values[i] = (long) values[i] - millis;
			}
			var made = record.getClass().getDeclaredConstructor(types);
			made.setAccessible(true);
			all.put(player, made.newInstance(values));
			return true;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(keeper.getSimpleName() + " no longer keeps " + kept + " as it did", e);
		}
	}
}
