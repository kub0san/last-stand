package dev.laststand.model.bettermodel;

import dev.laststand.model.ModelDefinition;
import dev.laststand.model.ModelRegistry;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.BetterModelPlatform;
import kr.toxicity.model.api.bukkit.BetterModelBukkit;
import kr.toxicity.model.api.data.ModelAsset;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.event.ModelAssetsEvent;
import kr.toxicity.model.api.event.ModelEventListener;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;
import java.util.logging.Level;

/**
 * BetterModel bootstrap: asset discovery, injection and one reload, producing the generated pack
 * directory and the {@link ModelRegistry} the runtime uses.
 *
 * <p><b>Isolated on purpose.</b> This and the other {@code bettermodel} package classes are the
 * only places importing {@code kr.toxicity.model.api.*}. BetterModel is a REQUIRED server plugin
 * (declared {@code required: true}), so its absence is not a normal load state; only an
 * initialization or reload failure degrades startup to the static pack and an empty registry.</p>
 */
public final class BetterModelBootstrap {

    private static final java.util.logging.Logger LOGGER =
            java.util.logging.Logger.getLogger(BetterModelBootstrap.class.getName());

    private static volatile ModelEventListener assetsListener;

    private BetterModelBootstrap() {
    }

    /** True when the BetterModel plugin is installed and its API is reachable. */
    public static boolean isAvailable() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BetterModel");
        return plugin != null && plugin.isEnabled();
    }

    /**
     * Subscribes the asset-injection listener exactly once, injecting every discovered asset.
     * Idempotent: repeated calls reuse the existing subscription (BetterModel does not dedup, and a
     * second {@code addAsset} of the same name throws).
     */
    public static synchronized void installModelAssets(
            JavaPlugin plugin, List<BetterModelAssetLoader.DiscoveredAsset> assets) {
        if (assetsListener != null) return;
        assetsListener = BetterModelBukkit.platform().eventBus()
                .subscribe(plugin, ModelAssetsEvent.class, event -> {
                    if (event.type() != ModelRenderer.Type.GENERAL) return;
                    for (var asset : assets) {
                        event.addAsset(ModelAsset.of(asset.id().betterModelName(),
                                () -> new ByteArrayInputStream(asset.bytes())));
                    }
                });
    }

    /** Unregisters the asset listener if installed. Safe to call repeatedly. */
    public static synchronized void uninstallModelAssets() {
        var listener = assetsListener;
        if (listener == null) return;
        if (tryUnregister(listener::unregister)) {
            assetsListener = null;
        }
    }

    /**
     * Runs an unregister action; returns true only when it completed, so a failure keeps the handle
     * installed for a later retry instead of leaking a listener nobody can reach any more.
     */
    static boolean tryUnregister(Runnable unregister) {
        try {
            unregister.run();
            return true;
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Failed to unregister BetterModel asset listener", e);
            return false;
        }
    }

    /** The generated pack directory (if any) and the registry populated from the reload. */
    public record LoadResult(Optional<java.nio.file.Path> packDirectory, ModelRegistry registry) {
    }

    /**
     * Injects all discovered assets, reloads BetterModel once, and returns the generated pack
     * directory plus a registry populated with the animations BetterModel reports. Never throws:
     * any failure (discovery error, unavailable platform, failed reload) yields an empty result with
     * an empty registry, so startup can fall back to the static pack and a fail-closed model system.
     */
    public static LoadResult safeReloadAndLoad(JavaPlugin plugin) {
        try {
            var registry = new ModelRegistry();
            if (!isAvailable()) {
                return new LoadResult(Optional.empty(), registry);
            }
            var modelsDir = plugin.getDataFolder().toPath().resolve("models");
            BetterModelAssetLoader.extractBundled(plugin, modelsDir, BetterModelAssetLoader.BUNDLED);
            List<BetterModelAssetLoader.DiscoveredAsset> assets =
                    BetterModelAssetLoader.discover(modelsDir);
            installModelAssets(plugin, assets);

            // Inject our bundled bbmodel assets into the generated pack so vanilla clients
            // receive the custom model geometry. ModelAssetsEvent loads them into the engine
            // at runtime; this handler puts them in the resource pack for client download.
            BetterModelBukkit.platform().addReloadStartHandler(zipper -> {
                for (var asset : assets) {
                    var models = zipper.assets().bettermodel().models();
                    if (asset.id().namespace().isEmpty()) {
                        models.add(asset.id().value() + ".bbmodel", () -> asset.bytes().clone());
                    } else {
                        models.resolve(asset.id().namespace()).add(
                                asset.id().value() + ".bbmodel", () -> asset.bytes().clone());
                    }
                }
            });

            BetterModelPlatform.ReloadResult result = BetterModelBukkit.platform().reload();
            if (!(result instanceof BetterModelPlatform.ReloadResult.Success success)) {
                plugin.getLogger().warning("[bettermodel] reload did not succeed: " + result);
                uninstallModelAssets();
                return new LoadResult(Optional.empty(), registry);
            }
            for (var asset : assets) {
                BetterModel.model(asset.id().betterModelName()).ifPresent(renderer ->
                        registry.register(new ModelDefinition(asset.id(), renderer.animations().keySet())));
            }
            return new LoadResult(
                    Optional.ofNullable(success.packResult().directory()).map(java.io.File::toPath),
                    registry);
        } catch (RuntimeException | LinkageError | java.io.IOException e) {
            plugin.getLogger().log(Level.WARNING,
                    "[bettermodel] initialization failed; using the static pack", e);
            uninstallModelAssets();
            return new LoadResult(Optional.empty(), new ModelRegistry());
        }
    }
}
