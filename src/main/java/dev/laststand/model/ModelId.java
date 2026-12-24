package dev.laststand.model;

import java.util.Locale;
import java.util.Objects;

/**
 * A namespaced model identifier, e.g. {@code jjk:whisperleaf_spellbook}.
 *
 * <p>The rest of the plugin uses this form. Both parts are validated against the pack-compliant
 * character set ({@code [a-z0-9_.]} — no colon), so {@link #betterModelName()} can safely join them
 * with an underscore. That translation stays inside the model layer; no other package needs to know
 * BetterModel's naming rules.</p>
 */
public record ModelId(String namespace, String value) {

    private static final String PACK_COMPLIANT = "[a-z0-9_.]+";

    public ModelId {
        Objects.requireNonNull(namespace, "namespace");
        Objects.requireNonNull(value, "value");
        if (namespace.isBlank() || value.isBlank()) {
            throw new IllegalArgumentException("Model identifiers cannot be blank");
        }
        namespace = namespace.toLowerCase(Locale.ROOT);
        value = value.toLowerCase(Locale.ROOT);
        if (!namespace.matches(PACK_COMPLIANT)) {
            throw new IllegalArgumentException(
                    "Invalid model namespace '" + namespace + "': only [a-z0-9_.] is allowed");
        }
        if (!value.matches(PACK_COMPLIANT)) {
            throw new IllegalArgumentException(
                    "Invalid model value '" + value + "': only [a-z0-9_.] is allowed");
        }
    }

    /** The flat, pack-compliant name BetterModel uses for this model (no colon). */
    public String betterModelName() {
        return namespace + "_" + value;
    }

    @Override
    public String toString() {
        return namespace + ":" + value;
    }
}
