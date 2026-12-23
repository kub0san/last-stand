package dev.laststand.zombie;

import java.util.*;

/** Swaps some of a night's walkers for special zombies. No Bukkit types. */
public final class SpecialMix {
    private SpecialMix() {}

    public static int firstNight(ZombieType type) {
        return switch (type) {
            case CRAWLER -> 2;
            case ARMORED, SPITTER -> 4;
            case BOOMER, TOXIC -> 6;
            case LONGARM -> 8;
            case RIOT -> 9;
            case FLAMER -> 11;
            case ELECTRIC -> 12;
            case GUARDIAN -> 13;
            default -> 0; // not a special
        };
    }

    private static int cap(ZombieType type) {
        return switch (type) {
            case GUARDIAN -> 2;
            case ELECTRIC, FLAMER -> 4;
            default -> Integer.MAX_VALUE;
        };
    }

    public static List<ZombieType> debuts(int night, Set<ZombieType> disabled) {
        return Arrays.stream(ZombieType.values())
                .filter(t -> firstNight(t) == night && !disabled.contains(t)).toList();
    }

    /** @return exactly {@code walkers} zombies; a type debuting tonight appears at least twice if it fits */
    public static List<ZombieType> apply(int night, int walkers, Set<ZombieType> disabled, Random random) {
        List<ZombieType> unlocked = Arrays.stream(ZombieType.values())
                .filter(t -> firstNight(t) > 0 && firstNight(t) <= night && !disabled.contains(t)).toList();
        List<ZombieType> result = new ArrayList<>();
        if (!unlocked.isEmpty()) {
            int specials = (int) Math.round(walkers * Math.min(0.55, 0.12 + 0.035 * (night - 2)));
            for (ZombieType debut : debuts(night, disabled)) {
                for (int i = 0; i < 2 && result.size() < walkers; i++) result.add(debut);
            }
            List<ZombieType> pool = new ArrayList<>(unlocked);
            while (result.size() < specials && !pool.isEmpty()) {
                ZombieType pick = pool.get(random.nextInt(pool.size()));
                if (Collections.frequency(result, pick) >= cap(pick)) pool.remove(pick);
                else result.add(pick);
            }
        }
        while (result.size() < walkers) result.add(ZombieType.WALKER);
        return result;
    }
}
