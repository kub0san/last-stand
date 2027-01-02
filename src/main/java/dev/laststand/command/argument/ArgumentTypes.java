package dev.laststand.command.argument;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandMessages;
import dev.laststand.map.MapIds;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Reusable argument parsers and their completions. */
public final class ArgumentTypes {
    private ArgumentTypes() {}

    /** A fixed token such as a flag, matched case-insensitively. */
    public static ArgumentType<String> literal(String value) {
        return new ArgumentType<>() {
            @Override
            public String parse(CommandContext context, String raw) {
                if (!raw.equalsIgnoreCase(value)) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Unknown option '" + raw + "'; expected '" + value + "'"),
                            context.usage());
                }
                return value;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return List.of(value.toLowerCase(Locale.ROOT));
            }
        };
    }

    /** A whole number in [min, max], inclusive; out-of-range input is rejected, never clamped. */
    public static ArgumentType<Integer> integer(int min, int max) {
        return integer(min, max, List.of());
    }

    public static ArgumentType<Integer> integer(int min, int max, List<String> suggestions) {
        return new ArgumentType<>() {
            @Override
            public Integer parse(CommandContext context, String raw) {
                int value;
                try {
                    value = Integer.parseInt(raw.trim());
                } catch (NumberFormatException e) {
                    throw new ArgumentParseException(
                            CommandMessages.error("'" + raw + "' is not a whole number"),
                            context.usage());
                }
                if (value < min || value > max) {
                    throw new ArgumentParseException(
                            CommandMessages.error("'" + raw + "' is out of range; expected between " + min + " and " + max),
                            context.usage());
                }
                return value;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return suggestions;
            }
        };
    }

    /** Enum constant by name, case-insensitive. */
    public static <E extends Enum<E>> ArgumentType<E> enumType(Class<E> type) {
        E[] values = type.getEnumConstants();
        List<String> names = Arrays.stream(values).map(v -> v.name().toLowerCase(Locale.ROOT)).toList();
        return new ArgumentType<>() {
            @Override
            public E parse(CommandContext context, String raw) {
                try {
                    return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException e) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Unknown " + simpleName(type) + ": '" + raw
                                    + "'. Valid: " + String.join(", ", names)),
                            context.usage());
                }
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return names;
            }
        };
    }

    /** A fixed set of tokens (lowercased), matched case-insensitively. */
    public static ArgumentType<String> choices(List<String> options) {
        List<String> allowed = options.stream().map(o -> o.toLowerCase(Locale.ROOT)).toList();
        return new ArgumentType<>() {
            @Override
            public String parse(CommandContext context, String raw) {
                String value = raw.trim().toLowerCase(Locale.ROOT);
                if (!allowed.contains(value)) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Unknown option '" + raw + "'. Valid: " + String.join(", ", allowed)),
                            context.usage());
                }
                return value;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return CommandArgs.matching(allowed, prefix);
            }
        };
    }

    /** A map id: [a-z0-9_-], max 32 chars. Unknown ids are rejected by the handler. */
    public static ArgumentType<String> mapId() {
        return new ArgumentType<>() {
            @Override
            public String parse(CommandContext context, String raw) {
                String id = MapIds.normalize(raw);
                if (!MapIds.isValid(id)) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Invalid map id '" + raw + "' (use [a-z0-9_-], max 32 chars)"),
                            context.usage());
                }
                return id;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return context.mapRegistry().all().stream().map(d -> d.id()).toList();
            }
        };
    }

    /**
     * One comma-separated token of uppercase tags, e.g. {@code PATH,ENTRANCE}; also accepts a
     * leading {@code tags=} prefix. Tags are normalised uppercase and de-duplicated. A single
     * command token is required because the framework parses arguments positionally.
     */
    public static ArgumentType<List<String>> tags() {
        return new ArgumentType<>() {
            @Override
            public List<String> parse(CommandContext context, String raw) {
                String value = raw.trim();
                int equals = value.indexOf('=');
                if (equals >= 0) value = value.substring(equals + 1).trim();
                List<String> tags = Arrays.stream(value.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .map(s -> s.toUpperCase(Locale.ROOT))
                        .distinct()
                        .toList();
                if (tags.isEmpty()) {
                    throw new ArgumentParseException(
                            CommandMessages.error("At least one tag is required (comma-separated, e.g. PATH,ENTRANCE)"),
                            context.usage());
                }
                for (String tag : tags) {
                    if (!tag.matches("[A-Z0-9_-]{1,32}")) {
                        throw new ArgumentParseException(
                                CommandMessages.error("Invalid tag '" + tag + "' (use A-Z 0-9 _ - up to 32 chars)"),
                                context.usage());
                    }
                }
                return tags;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return List.of("PATH", "ENTRANCE", "PATH,ENTRANCE", "PATH,CONFLUENCE",
                        "BASE,DEFENDED", "KILL_ZONE", "SPAWN");
            }
        };
    }

    /** A short lowercase identifier such as a region id: [a-z0-9_-], max 32 chars. */
    public static ArgumentType<String> identifier() {
        return new ArgumentType<>() {
            @Override
            public String parse(CommandContext context, String raw) {
                String id = raw.trim().toLowerCase(java.util.Locale.ROOT);
                if (!dev.laststand.map.MapIds.isValid(id)) {
                    throw new ArgumentParseException(
                            CommandMessages.error("Invalid identifier '" + raw + "' (use [a-z0-9_-], max 32 chars)"),
                            context.usage());
                }
                return id;
            }

            @Override
            public List<String> suggest(CommandContext context, String prefix) {
                return List.of();
            }
        };
    }

    private static String simpleName(Class<?> type) {
        String name = type.getSimpleName();
        return name.isEmpty() ? type.getName() : name;
    }
}
