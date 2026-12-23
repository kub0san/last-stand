package dev.laststand.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** Pure helpers for matching and parsing /laststand arguments. No Bukkit. */
public final class CommandArgs {
    private CommandArgs() {}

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

    /** The enum constant at {@code index}, case-insensitive. Throws IllegalArgumentException if unknown. */
    public static <E extends Enum<E>> E enumAt(Class<E> type, String[] args, int index) {
        return Enum.valueOf(type, args[index].toUpperCase(Locale.ROOT));
    }

    /** The signed integer at {@code index}. Throws for missing (AIOOBE) or non-numeric args. */
    public static int intAt(String[] args, int index) {
        return Integer.parseInt(args[index]);
    }

    /** Every integer in {@code from..to} as a string, inclusive. */
    public static List<String> ints(int from, int to) {
        return IntStream.rangeClosed(from, to).mapToObj(Integer::toString).toList();
    }
}
