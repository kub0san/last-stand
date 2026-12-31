package dev.laststand.game;

import dev.laststand.core.Criterion;
import dev.laststand.core.PerkRules;
import dev.laststand.core.ReviveRule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * Owns the downed/revive/bleed-out simulation that used to live in {@code Game} (issue #150).
 *
 * <p>The pure clocks and outcome rules live in {@link ReviveRule}; this service keeps the
 * orchestration and presentation flow. {@code Game} supplies the live participant registry,
 * HUD/advancement/stats sinks and the current config values through small callbacks, so the
 * whole per-second loop can be characterized with mocked collaborators without a server.
 * Main thread only.</p>
 */
final class ReviveService {
    private final Map<UUID, Participant> players;
    private final Hud hud;
    private final Advancements advancements;
    private final FogVisuals fogVisuals;
    private final Map<UUID, Integer> sessionRevives;
    private final IntSupplier reviveSeconds;
    private final IntSupplier bleedSeconds;
    /** Whether the bleed clock runs this second (false by day). */
    private final BooleanSupplier bleedCounts;
    private final Consumer<Player> closeShop;
    private final Runnable refreshHud;
    private final ReviveEffects effects;

    /** One heartbeat per second at most; the countdown is shared across all downed players. */
    private int heartbeatWait;

    ReviveService(Map<UUID, Participant> players,
                 Hud hud,
                 Advancements advancements,
                 FogVisuals fogVisuals,
                 Map<UUID, Integer> sessionRevives,
                 IntSupplier reviveSeconds,
                 IntSupplier bleedSeconds,
                 BooleanSupplier bleedCounts,
                 Consumer<Player> closeShop,
                 Runnable refreshHud,
                 ReviveEffects effects) {
        this.players = players;
        this.hud = hud;
        this.advancements = advancements;
        this.fogVisuals = fogVisuals;
        this.sessionRevives = sessionRevives;
        this.reviveSeconds = reviveSeconds;
        this.bleedSeconds = bleedSeconds;
        this.bleedCounts = bleedCounts;
        this.closeShop = closeShop;
        this.refreshHud = refreshHud;
        this.effects = effects;
    }

    /** The per-second downed/revive update; also drives the heartbeat. */
    void tick() {
        int reviveBase = reviveSeconds.getAsInt();
        boolean bleedClockRuns = bleedCounts.getAsBoolean();
        List<Participant> downed = new ArrayList<>();
        for (Participant p : players.values()) {
            if (p.state != Participant.State.DOWNED) continue;
            downed.add(p);
            Participant helper = players.values().stream()
                    .filter(o -> o.state == Participant.State.STANDING && o.player.isSneaking()
                            && o.player.getWorld().equals(p.player.getWorld())
                            && o.player.getLocation().distanceSquared(p.player.getLocation()) <= 4)
                    .findFirst().orElse(null);
            int wasProgress = p.reviveProgress;
            int needed = helper == null ? reviveBase
                    : PerkRules.reviveSeconds(reviveBase, helper.perk("def_medic"));
            ReviveRule.Outcome outcome = ReviveRule.second(helper != null, wasProgress, needed, p.bleedLeft,
                    bleedClockRuns);
            p.reviveProgress = outcome.progress();
            p.bleedLeft = outcome.bleedLeft();
            bleedRing(p);
            if (helper != null) {
                Component msg = Component.text("Reviving " + p.reviveProgress + "/" + needed);
                hud.notice(helper.player, Notices.Priority.HIGH, msg);
                hud.notice(p.player, Notices.Priority.HIGH, msg);
                effects.reviveLine(helper.player.getLocation(), p.player.getLocation());
                effects.revivePling(p.player.getLocation(), p.reviveProgress);
                if (outcome.revived()) {
                    if (p.perk("def_adrenaline") > 0) p.grantAdrenaline();
                    p.stand(p.player.getLocation(), 8);
                    revived(p, helper);
                }
            } else {
                if (wasProgress > 0) effects.interrupted(p.player.getLocation());
                hud.notice(p.player, Notices.Priority.HIGH, Component.text("Down! " + p.bleedLeft + "s"));
                if (outcome.out()) bleedOut(p);
            }
        }
        heartbeat(downed);
    }

    /** Marks a participant down: closes their shop, applies the downed state and announces it. */
    void down(Participant p) {
        closeShop.accept(p.player);
        p.down(bleedSeconds.getAsInt());
        players.values().forEach(o -> o.player.sendMessage(Component.text(
                p.player.getName() + " is down. Sneak next to them to revive.")));
        refreshHud.run();
    }

    /** Moves a participant to OUT and removes their fog immediately. */
    void goOut(Player player) {
        Participant p = players.get(player.getUniqueId());
        if (p == null) return;
        p.out();
        fogVisuals.remove(player.getUniqueId());
        refreshHud.run();
    }

    private void bleedRing(Participant p) {
        int bleed = bleedSeconds.getAsInt();
        double fraction = bleed <= 0 ? 0 : Math.clamp(p.bleedLeft / (double) bleed, 0, 1);
        effects.bleedRing(p.player.getLocation(), fraction);
    }

    private void revived(Participant p, Participant helper) {
        sessionRevives.merge(helper.player.getUniqueId(), 1, Integer::sum);
        advancements.record(helper.player, Criterion.REVIVES, 1);
        effects.revived(p.player, helper.player);
    }

    private void bleedOut(Participant p) {
        effects.bleedOut(p.player);
        goOut(p.player);
    }

    /** One heartbeat per second at most, driven by whoever is closest to bleeding out. */
    private void heartbeat(List<Participant> downed) {
        List<Participant> stillDown = downed.stream().filter(p -> p.state == Participant.State.DOWNED).toList();
        if (stillDown.isEmpty()) {
            heartbeatWait = 0;
            return;
        }
        if (--heartbeatWait > 0) return;
        Participant weakest = stillDown.stream().min(Comparator.comparingInt(p -> p.bleedLeft)).orElseThrow();
        int bleed = bleedSeconds.getAsInt();
        int ticks = ReviveRule.heartbeatTicks(weakest.bleedLeft, bleed);
        effects.heartbeat(weakest.player.getLocation(), weakest.bleedLeft, bleed);
        heartbeatWait = Math.max(1, (ticks + 19) / 20);
    }
}
