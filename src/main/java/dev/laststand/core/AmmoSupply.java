package dev.laststand.core;

/** The team's one shared ammo stock. Held in hundredths so cheap rounds (flame fuel) stay exact. */
public final class AmmoSupply {
    private int capacity;
    private long stock;

    public AmmoSupply(int capacity) {
        this.capacity = Math.max(1, capacity);
        fill();
    }

    public void fill() { stock = capacity * 100L; }

    public int capacity() { return capacity; }

    /** Whole units left, rounded up so a box with a fraction left never reads empty. */
    public int units() { return (int) ((stock + 99) / 100); }

    public int used() { return capacity - units(); }

    public double fraction() { return stock / (capacity * 100.0); }

    public boolean canAfford(int costCenti) { return stock >= costCenti; }

    /** Takes up to {@code wanted} rounds. @return how many rounds the stock could pay for */
    public int draw(int wanted, int costCenti) {
        if (wanted <= 0 || costCenti <= 0) return 0;
        int rounds = (int) Math.min(wanted, stock / costCenti);
        stock -= (long) rounds * costCenti;
        return rounds;
    }

    /** @return units actually added */
    public int restock(int units) {
        int added = Math.max(0, Math.min(units, capacity - units()));
        stock = Math.min(capacity * 100L, stock + added * 100L);
        return added;
    }

    /**
     * Units one shop purchase adds: what is missing, at most the larger of {@code minLot} and a quarter
     * of capacity, at most what the buyer can pay for.
     */
    public int purchasable(int minLot, int cash, int pricePerUnit) {
        int lot = Math.min(capacity - units(), Math.max(minLot, capacity / 4));
        if (pricePerUnit > 0) lot = Math.min(lot, cash / pricePerUnit);
        return Math.max(0, lot);
    }
}
