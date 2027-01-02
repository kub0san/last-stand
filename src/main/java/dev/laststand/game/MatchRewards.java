package dev.laststand.game;

import dev.laststand.core.Criterion;
import dev.laststand.core.Match;
import dev.laststand.core.PerkProgression;
import dev.laststand.core.PerkRules;
import dev.laststand.core.Rewards;
import dev.laststand.core.Wallet;
import dev.laststand.store.ProfileStore;
import dev.laststand.zombie.ZombieType;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.Configuration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Owns kill cash rewards and end-of-match perk XP/progression (issue #150 decomposition).
 *
 * <p>Extracted verbatim from {@code Game}: the session kill/revive counters stay in Game (they
 * are shared with the revive flow and the results summary) and are passed in, while this class
 * owns the reward/XP rules and their persistence. Main thread only.</p>
 */
final class MatchRewards {

    private final Plugin plugin;
    private final Match match;
    private final Wallet wallet;
    private final ProfileStore profiles;
    private final Map<UUID, Participant> players;
    private final Map<UUID, Integer> sessionKills;
    private final Map<UUID, Integer> sessionRevives;
    private final Supplier<Set<UUID>> departedIds;
    private final Hud hud;
    private final Advancements advancements;

    private PerkProgression.XpRates xpRates;
    private int xpKillCap;

    MatchRewards(Plugin plugin, Match match, Wallet wallet, ProfileStore profiles,
                 Map<UUID, Participant> players,
                 Map<UUID, Integer> sessionKills, Map<UUID, Integer> sessionRevives,
                 Supplier<Set<UUID>> departedIds, Hud hud, Advancements advancements) {
        this.plugin = plugin;
        this.match = match;
        this.wallet = wallet;
        this.profiles = profiles;
        this.players = players;
        this.sessionKills = sessionKills;
        this.sessionRevives = sessionRevives;
        this.departedIds = departedIds;
        this.hud = hud;
        this.advancements = advancements;
        reload(plugin.getConfig());
    }

    /** Re-reads the perk XP tuning after {@code /laststand maps reload} (#118). */
    void reload(Configuration cfg) {
        xpRates = new PerkProgression.XpRates(
                cfg.getInt("perks.xp.participation", 40),
                cfg.getInt("perks.xp.per-night", 20),
                cfg.getInt("perks.xp.per-kill", 2),
                cfg.getInt("perks.xp.per-revive", 15),
                cfg.getInt("perks.xp.win", 100));
        xpKillCap = cfg.getInt("perks.xp.kill-cap", 100);
    }

    /** Zombie kill: session stat + advancements for participants, then cash reward. */
    void onKill(Player killer, ZombieType type) {
        Participant killerParticipant = players.get(killer.getUniqueId());
        if (match.running() && killerParticipant != null) {
            sessionKills.merge(killer.getUniqueId(), 1, Integer::sum);
            advancements.record(killer, Criterion.FIRST_KILL, 1);
            advancements.record(killer, Criterion.KILLS, 1);
            if (type == ZombieType.BOSS) advancements.record(killer, Criterion.BOSS_KILLS, 1);
        }
        int configured = plugin.getConfig().getInt("rewards." + type.name().toLowerCase(Locale.ROOT),
                type.defaultReward());
        int reward = Rewards.forKill(match.running(), killerParticipant != null, configured);
        if (reward <= 0) return;
        if (killerParticipant != null) {
            reward = PerkRules.killReward(reward, killerParticipant.perk("econ_scavenger"));
        }
        wallet.add(killer.getUniqueId(), reward);
        hud.notice(killer, Notices.Priority.NORMAL,
                Component.text("+$" + reward + " ($" + wallet.balance(killer.getUniqueId()) + ")"));
    }

    /** Grants match XP to present players and mid-match leavers, persisting each profile. */
    void grantProgression(boolean victory) {
        int nightsSurvived = victory ? match.nights() : Math.max(0, match.night() - 1);
        // Include mid-match leavers: they played part of the round and their kills are already
        // counted in the results totals, so dropping their XP was inconsistent (#199).
        Set<UUID> everyone = new HashSet<>(departedIds.get());
        players.values().forEach(p -> everyone.add(p.player.getUniqueId()));
        for (UUID id : everyone) {
            boolean present = players.containsKey(id);
            int kills = Math.min(sessionKills.getOrDefault(id, 0), xpKillCap);
            int revives = sessionRevives.getOrDefault(id, 0);
            long earned = PerkProgression.matchXp(xpRates, victory && present,
                    victory && present ? nightsSurvived : Math.max(0, match.night() - 1), kills, revives);
            PerkProfile profile = profiles.loadPerks(id);
            int before = profile.playerLevel();
            profile.addXp(earned);
            if (!profiles.savePerks(id, profile)) {
                Player online = Bukkit.getPlayer(id);
                if (online != null && online.isOnline()) {
                    online.sendMessage(Component.text("Could not save your perk XP", NamedTextColor.RED));
                }
                continue;
            }
            Player online = Bukkit.getPlayer(id);
            if (online != null && online.isOnline()) {
                int gained = profile.playerLevel() - before;
                String levelUp = gained > 0
                        ? " - level " + profile.playerLevel() + "! (+" + gained + " perk point(s))" : "";
                online.sendMessage(Component.text("+" + earned + " perk XP" + levelUp, NamedTextColor.AQUA));
            }
        }
    }
}
