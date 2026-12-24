package dev.laststand.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Holds the loaded model definitions and maps namespaced ids to BetterModel names.
 *
 * <p>Instance-based (no static state) so it needs no global reset between tests. Duplicate ids and
 * duplicate flattened BetterModel names are rejected at registration. Views are immutable
 * snapshots.</p>
 */
public final class ModelRegistry {

    private final Map<ModelId, ModelDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, ModelId> byBetterModelName = new LinkedHashMap<>();

    /**
     * Registers a definition; throws if the id or its flattened BetterModel name is already present.
     */
    public synchronized void register(ModelDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        if (definitions.containsKey(definition.id())) {
            throw new IllegalArgumentException("Duplicate model id: " + definition.id());
        }
        String flat = definition.betterModelName();
        if (byBetterModelName.putIfAbsent(flat, definition.id()) != null) {
            throw new IllegalArgumentException("Duplicate BetterModel name: " + flat);
        }
        definitions.put(definition.id(), definition);
    }

    public synchronized Optional<ModelDefinition> definition(ModelId id) {
        return Optional.ofNullable(definitions.get(id));
    }

    public synchronized Optional<String> betterModelName(ModelId id) {
        return definition(id).map(ModelDefinition::betterModelName);
    }

    public synchronized Set<ModelId> ids() {
        return Set.copyOf(definitions.keySet());
    }

    public synchronized Collection<ModelDefinition> definitions() {
        return List.copyOf(definitions.values());
    }

    public synchronized int size() {
        return definitions.size();
    }
}
