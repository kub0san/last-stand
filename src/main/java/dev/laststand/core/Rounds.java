package dev.laststand.core;

/** What one gun currently holds. Immutable. */
public record Rounds(int magazine, int reserve) {
    public Rounds {
        magazine = Math.max(0, magazine);
        reserve = Math.max(0, reserve);
    }

    public static Rounds full(AmmoSpec spec) { return new Rounds(spec.magazine(), spec.reserve()); }

    public boolean canReload(AmmoSpec spec) { return reserve > 0 && magazine < spec.magazine(); }

    public Rounds reloaded(AmmoSpec spec) {
        int moved = Math.max(0, Math.min(reserve, spec.magazine() - magazine));
        return new Rounds(magazine + moved, reserve - moved);
    }

    public int missing(AmmoSpec spec) { return Math.max(0, spec.reserve() - reserve); }

    public Rounds withMagazine(int rounds) { return new Rounds(rounds, reserve); }

    public Rounds addReserve(int rounds) { return new Rounds(magazine, reserve + rounds); }
}
