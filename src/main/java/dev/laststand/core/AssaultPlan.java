package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/** Builds the list of assault groups for one night. Pure rules, no Bukkit. */
public final class AssaultPlan {

    private AssaultPlan() {}

    /**
     * @param night   1-based round number
     * @param players number of participants
     * @return ordered list of assault groups for this night
     */
    public static List<AssaultGroup> groups(int night, int players) {
        return groups(night, players, Modifier.NONE);
    }

    public static List<AssaultGroup> groups(int night, int players, Modifier modifier) {
        int p = Math.max(1, players);
        double base = (4 + 2 * night) * (0.5 + 0.25 * p);
        int horde = (int) Math.round(base);

        // number of assault groups scales with round
        int groupCount = groupCount(night);

        // split horde across groups, last group gets remainder
        int perGroup = horde / groupCount;
        int remainder = horde - perGroup * groupCount;

        double healthMult = 1 + 0.08 * (night - 1);

        // special zombie shares
        double climbShare = night < 4 ? 0 : Math.min(0.30, 0.10 + 0.02 * (night - 4));
        int totalClimbers = (int) Math.round(horde * climbShare);
        int totalRunners = night < 3 ? 0 : (int) Math.round(horde * 0.15);
        int totalBombers = night < 7 ? 0 : Math.max(1, (int) Math.round(horde * 0.08));
        int totalBosses = night % 5 == 0 ? 1 : 0;

        // distribute specials across groups (bosses in last group)
        List<AssaultGroup> groups = new ArrayList<>();
        int climbersLeft = totalClimbers;
        int runnersLeft = totalRunners;
        int bombersLeft = totalBombers;

        for (int g = 0; g < groupCount; g++) {
            int size = perGroup + (g == groupCount - 1 ? remainder : 0);
            // walkers = remainder after specials
            int groupClimbers = (g == groupCount - 1) ? climbersLeft : climbersLeft / (groupCount - g);
            climbersLeft -= groupClimbers;
            int groupRunners = (g == groupCount - 1) ? runnersLeft : runnersLeft / (groupCount - g);
            runnersLeft -= groupRunners;
            int groupBombers = (g == groupCount - 1) ? bombersLeft : bombersLeft / (groupCount - g);
            bombersLeft -= groupBombers;
            int groupBosses = (g == groupCount - 1) ? totalBosses : 0;
            int walkers = Math.max(0, size - groupClimbers - groupRunners - groupBombers - groupBosses);

            groups.add(new AssaultGroup(walkers, groupClimbers, groupRunners, groupBombers, groupBosses, healthMult));
        }

        List<AssaultGroup> result = groups;

        // Apply modifier effects
        if (modifier == Modifier.SWARM) {
            List<AssaultGroup> modified = new ArrayList<>();
            for (AssaultGroup g : result) {
                int newWalkers = (int) Math.round(g.walkers() * 1.6);
                modified.add(new AssaultGroup(newWalkers, g.climbers(),
                        (int) Math.round(g.runners() * 1.6), g.bombers(), g.bosses(),
                        g.healthMultiplier() * 0.6));
            }
            result = modified;
        } else if (modifier == Modifier.CLIMBERS) {
            List<AssaultGroup> modified = new ArrayList<>();
            for (AssaultGroup g : result) {
                int moved = g.walkers() / 2;
                modified.add(new AssaultGroup(g.walkers() - moved, g.climbers() + moved,
                        g.runners(), g.bombers(), g.bosses(), g.healthMultiplier()));
            }
            result = modified;
        }
        // FOG and NONE: no composition change

        return result;
    }

    /** Number of assault groups for a given round. */
    public static int groupCount(int night) {
        if (night <= 3) return 2;
        if (night <= 7) return 3;
        if (night <= 11) return 4;
        return 5;
    }

    /** Total zombies across all groups (for HUD/announce). */
    public static int totalZombies(int night, int players) {
        return totalZombies(night, players, Modifier.NONE);
    }

    public static int totalZombies(int night, int players, Modifier modifier) {
        return groups(night, players, modifier).stream().mapToInt(AssaultGroup::total).sum();
    }
}