package dev.laststand.map;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Discovers map definitions under plugins/LastStand/maps/<id>/map.yml. */
public final class MapRegistry {
    private final JavaPlugin plugin;
    private final File mapsDir;
    private final Map<String, MapDefinition> maps = new LinkedHashMap<>();
    private String activeId;

    public MapRegistry(JavaPlugin plugin) {
        this.plugin = plugin;
        this.mapsDir = new File(plugin.getDataFolder(), "maps");
    }

    public void load(FileConfiguration cfg) {
        load(cfg, true);
    }

    private void load(FileConfiguration cfg, boolean installDefaults) {
        maps.clear();
        if (installDefaults) installBundledDefaults();
        if (mapsDir.isDirectory()) {
            File[] dirs = mapsDir.listFiles(File::isDirectory);
            if (dirs != null) {
                List<File> sorted = new ArrayList<>(List.of(dirs));
                sorted.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                Map<String, String> worldOwners = new java.util.HashMap<>();
                for (File dir : sorted) {
                    File file = new File(dir, "map.yml");
                    if (!file.isFile()) continue;
                    try {
                        MapDefinition def = MapDefinition.load(file);
                        // Every asset/edit/validate path re-derives the folder from the YAML id, so an
                        // id that differs from its containing folder silently breaks pristine, world
                        // and edit lookups. Reject the mismatch loudly instead of half-loading it (#130).
                        if (!folderMatchesId(dir.getName(), def.id())) {
                            plugin.getLogger().warning("Invalid map folder '" + dir.getName()
                                    + "': map.yml id '" + def.id() + "' must match the folder name."
                                    + " Rename the folder to '" + def.id() + "' or change id to '" + dir.getName() + "'.");
                            continue;
                        }
                        String owner = worldOwners.get(def.worldName().toLowerCase(java.util.Locale.ROOT));
                        if (owner != null) {
                            plugin.getLogger().warning("Invalid map " + dir.getName() + ": world '" + def.worldName() + "' is already used by map '" + owner + "'");
                            continue;
                        }
                        String main = plugin.getServer().getWorlds().isEmpty() ? "world" : plugin.getServer().getWorlds().get(0).getName();
                        if (def.worldName().equalsIgnoreCase(main)) {
                            plugin.getLogger().warning("Invalid map " + dir.getName() + ": refuses to use primary server world '" + def.worldName() + "'");
                            continue;
                        }
                        if (maps.containsKey(def.id())) {
                            plugin.getLogger().warning("Invalid map " + dir.getName() + ": duplicate map id '" + def.id() + "' (already loaded)");
                            continue;
                        }
                        worldOwners.put(def.worldName().toLowerCase(java.util.Locale.ROOT), def.id());
                        maps.put(def.id(), def);
                    } catch (Exception e) {
                        plugin.getLogger().warning("Invalid map " + dir.getName() + ": " + e.getMessage());
                    }
                }
            }
        }

        // legacy fallback: synthesize from config.yml when no maps/ entries
        if (maps.isEmpty() && cfg.get("arena.min") != null) {
            try {
                MapDefinition legacy = loadLegacy(cfg);
                maps.put(legacy.id(), legacy);
                plugin.getLogger().info("Loaded legacy flat config.yml as map '" + legacy.id()
                        + "'; this fallback is deprecated — move the settings to maps/" + legacy.id() + "/map.yml");
            } catch (Exception e) {
                plugin.getLogger().severe("Invalid legacy map config: " + e.getMessage());
            }
        }

        String configured = cfg.getString("active-map");
        if (configured == null || configured.isBlank()) configured = cfg.getString("map", MapIds.DEFAULT);
        activeId = MapIds.normalize(configured);
        if (activeId == null || !maps.containsKey(activeId)) {
            String fallback = maps.containsKey(MapIds.DEFAULT) ? MapIds.DEFAULT
                    : (!maps.isEmpty() ? maps.keySet().iterator().next() : null);
            plugin.getLogger().warning("Configured active-map '" + configured
                    + "' was not found among loaded maps" + (fallback == null ? "" : "; falling back to '" + fallback + "'"));
            activeId = fallback;
        }
    }

    private MapDefinition loadLegacy(FileConfiguration cfg) {
        // Build a synthetic map.yml-shaped config from the legacy flat config
        YamlConfiguration y = new YamlConfiguration();
        String worldName = cfg.getString("world", "world");
        String id = "laststand".equalsIgnoreCase(MapIds.normalize(worldName)) ? "subway" : MapIds.normalize(worldName);
        if (id == null || !MapIds.isValid(id)) id = "legacy";
        // Avoid naming collision with main world "world" by making dedicated name
        String dedicated = "world".equals(worldName) ? "laststand_" + id : worldName;
        if ("auto".equalsIgnoreCase(worldName)) dedicated = "laststand_" + id;
        y.set("id", id);
        y.set("display-name", id);
        y.set("world.name", dedicated);
        y.set("bounds", List.of(Map.of("min", cfg.getIntegerList("arena.min"), "max", cfg.getIntegerList("arena.max"))));
        y.set("objectives.core.at", cfg.getIntegerList("core"));
        y.set("player-spawns", List.of(Map.of("at", cfg.getIntegerList("player-spawn"))));
        // spawn groups
        List<Map<String, Object>> groups = new ArrayList<>();
        int i = 1;
        for (Map<?, ?> m : cfg.getMapList("spawns")) {
            groups.add(Map.of("id", "spawn_" + i++, "locations", List.of(m.get("at")), "radius", m.get("radius"),
                    "weight", 1, "no-build", true, "from-night", 1, "to-night", 99,
                    "surface", Map.of("mode", "derive", "headroom", 3, "max-rise", 4, "max-drop", 4, "tolerance", 6)));
        }
        y.set("spawn-groups", groups);
        // no-build
        List<Map<String, Object>> nb = new ArrayList<>();
        for (Map<?, ?> m : cfg.getMapList("no-build")) nb.add(Map.of("min", m.get("min"), "max", m.get("max")));
        y.set("no-build", nb);
        // materials
        var sec = cfg.getConfigurationSection("blocks");
        if (sec != null) y.createSection("build.materials", sec.getValues(false));
        y.set("build.max-height", cfg.getIntegerList("arena.max").size() == 3 ? cfg.getIntegerList("arena.max").get(1) : 320);
        // write temp then load through normal path for validation consistency
        File tmp = null;
        try {
            tmp = File.createTempFile("laststand-legacy-", ".yml");
            y.save(tmp);
            return MapDefinition.load(tmp);
        } catch (Exception e) {
            throw new IllegalStateException("Could not synthesize legacy map: " + e.getMessage(), e);
        } finally {
            // Always remove the temp file; the old happy-path-only delete leaked it on parse failure.
            if (tmp != null && !tmp.delete()) tmp.deleteOnExit();
        }
    }

    public MapDefinition active() {
        MapDefinition def = maps.get(activeId);
        if (def == null) {
            throw new IllegalStateException("No active map found. Configure active-map in config.yml and add maps/<id>/map.yml under "
                    + mapsDir.getPath() + " (a bundled map is installed automatically on clean setups).");
        }
        return def;
    }

    private void installBundledDefaults() {
        for (String id : MapIds.BUNDLED) {
            File file = new File(mapsDir, id + "/map.yml");
            if (file.isFile()) continue;
            try {
                if (!mapsDir.exists() && !mapsDir.mkdirs()) return;
                plugin.saveResource("maps/" + id + "/map.yml", false);
            } catch (IllegalArgumentException ignored) {
                // resource not bundled in this build
            } catch (Exception e) {
                plugin.getLogger().warning("Could not install bundled map " + id + ": " + e.getMessage());
            }
        }
    }

    public String activeId() { return activeId; }

    public void setActiveId(String id) {
        String n = MapIds.normalize(id);
        if (n == null || !maps.containsKey(n)) throw new IllegalArgumentException("Unknown map: " + id);
        this.activeId = n;
    }

    public MapDefinition get(String id) {
        String n = MapIds.normalize(id);
        return n == null ? null : maps.get(n);
    }

    /**
     * The physical map folder must equal the YAML id because every asset/edit/validate path resolves
     * the directory from the id. Package-private pure rule for unit testing (#130).
     */
    static boolean folderMatchesId(String folderName, String id) {
        return folderName != null && folderName.equals(id);
    }

    public List<MapDefinition> all() { return Collections.unmodifiableList(new ArrayList<>(maps.values())); }

    public boolean has(String id) { String n = MapIds.normalize(id); return n != null && maps.containsKey(n); }

    /** Load into a temp registry and swap only if the given active runtime map remains valid. */
    public synchronized String reloadKeepingActive(FileConfiguration cfg, String requiredActiveId) {
        MapRegistry temp = new MapRegistry(plugin);
        temp.load(cfg, false);
        String req = MapIds.normalize(requiredActiveId);
        if (req == null || !temp.maps.containsKey(req)) {
            return null; // caller should reject
        }
        this.maps.clear();
        this.maps.putAll(temp.maps);
        this.activeId = req;
        return this.activeId;
    }
}
