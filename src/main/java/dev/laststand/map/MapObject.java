package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A data-driven interactive map object declared in map.yml ({@code objects:} list).
 * The map describes what exists and where; behavior is owned by gameplay systems
 * that query objects by {@link #type()} — never by MapDefinition itself.
 *
 * @param id          unique object id
 * @param type        gameplay-system key (e.g. "generator", "door"); never blank
 * @param at          block position, inside map bounds
 * @param noBuildPad  radius of the automatic no-build pad around the object; 0 = none
 * @param settings    arbitrary key/value settings for the owning gameplay system; keys non-blank
 */
public record MapObject(String id, String type, BlockPos at, int noBuildPad,
                        Map<String, Object> settings) {
    public MapObject {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("object id must not be blank");
        Objects.requireNonNull(type, "type");
        if (type.isBlank()) throw new IllegalArgumentException("object type must not be blank");
        Objects.requireNonNull(at, "at");
        if (noBuildPad < 0) throw new IllegalArgumentException("object no-build-pad must be >= 0");
        settings = defensiveCopy(Objects.requireNonNull(settings, "settings"));
        settings.keySet().forEach(k -> {
            if (k == null || k.isBlank()) throw new IllegalArgumentException("object settings keys must be non-blank");
        });
    }

    private static Map<String, Object> defensiveCopy(Map<String, Object> src) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : src.entrySet()) {
            out.put(e.getKey(), e.getValue() instanceof List<?> list ? List.copyOf(list) : e.getValue());
        }
        return Map.copyOf(out);
    }

    /** @return the setting for {@code key}, or null when the object does not define it. */
    public Object setting(String key) { return settings.get(key); }

    /** @return the setting for {@code key} parsed as int, or {@code def} when absent/unparseable. */
    public int intSetting(String key, int def) {
        Object v = settings.get(key);
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    /** @return the setting for {@code key} as a string list, or empty when absent. */
    @SuppressWarnings("unchecked")
    public List<String> listSetting(String key) {
        Object v = settings.get(key);
        if (v instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object o : list) out.add(String.valueOf(o));
            return List.copyOf(out);
        }
        return List.of();
    }
}
