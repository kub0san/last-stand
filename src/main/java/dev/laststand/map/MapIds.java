package dev.laststand.map;

import java.util.Locale;
import java.util.regex.Pattern;

public final class MapIds {
    public static final String DEFAULT = "testmap";
    private static final Pattern VALID = Pattern.compile("[a-z0-9_-]{1,32}");

    public static String normalize(String raw) {
        return raw == null ? null : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValid(String id) {
        return id != null && VALID.matcher(id).matches();
    }

    public static String requireValid(String raw) {
        String id = normalize(raw);
        if (!isValid(id)) {
            throw new IllegalArgumentException("Invalid map id '" + raw + "' (use [a-z0-9_-], max 32 chars)");
        }
        return id;
    }

    public static boolean isSafeFolderName(String name) {
        return name != null && !name.isEmpty()
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && !name.contains("..") && isValid(normalize(name));
    }

    private MapIds() {}
}
