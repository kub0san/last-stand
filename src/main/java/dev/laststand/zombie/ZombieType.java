package dev.laststand.zombie;

public enum ZombieType {
    WALKER("Walker", 20, 0.23, false, false, 1, 1, 10),
    CLIMBER("Climber", 16, 0.27, true, false, 1, 1, 15),
    RUNNER("Runner", 12, 0.32, false, false, 1, 1, 12),
    BOMBER("Bomber", 24, 0.24, false, true, 1, 1, 25),
    BOSS("Brute", 250, 0.21, false, false, 5, 5, 200);

    final String label;
    final double health;
    final double speed;
    final boolean climbs;
    final boolean explodes;
    /** Claw hits dealt each second. */
    final int claw;
    /** Multiplies the configured shop damage. */
    final int shopDamage;
    private final int reward;

    ZombieType(String label, double health, double speed, boolean climbs, boolean explodes,
               int claw, int shopDamage, int reward) {
        this.label = label;
        this.health = health;
        this.speed = speed;
        this.climbs = climbs;
        this.explodes = explodes;
        this.claw = claw;
        this.shopDamage = shopDamage;
        this.reward = reward;
    }

    public String label() { return label; }
    public int defaultReward() { return reward; }
}
