package dev.laststand.command.argument;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Parsed command arguments, addressed by name. Also hosts the pure suggestion helpers
 * the completions use (prefix matching, enum names, integer ranges).
 */
public final class CommandArgs {
    private final Map<String, Object> values = new HashMap<>();
    private final List<String> order;

    public CommandArgs(List<String> order) {
        this.order = new ArrayList<>(order);
    }

    public void put(String name, Object value) { values.put(name, value); }

    public boolean has(String name) { return values.containsKey(name); }

    @SuppressWarnings("unchecked")
    public <T> T get(String name) {
        Object value = values.get(name);
        if (value == null) throw new IllegalStateException("Missing argument: " + name);
        return (T) value;
    }

    public int getInt(String name) { return (Integer) get(name); }
    public String getString(String name) { return (String) get(name); }
    public <E extends Enum<E>> E getEnum(String name) { return (E) get(name); }

    public List<String> order() { return java.util.Collections.unmodifiableList(order); }

    // ---- suggestion helpers (pure) ----

    /** Options whose lowercase form starts with the (case-insensitive) prefix, sorted and unique. */
    public static List<String> matching(List<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream()
                .map(o -> o.toLowerCase(Locale.ROOT))
                .filter(o -> o.startsWith(p))
                .sorted()
                .distinct()
                .toList();
    }

    /** Enum constant names lowercased, in declaration order. */
    public static <E extends Enum<E>> List<String> names(E[] values) {
        return Arrays.stream(values).map(e -> e.name().toLowerCase(Locale.ROOT)).toList();
    }

    /** Every integer in {@code from..to} as a string, inclusive. */
    public static List<String> ints(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(Integer::toString).toList();
    }
}
