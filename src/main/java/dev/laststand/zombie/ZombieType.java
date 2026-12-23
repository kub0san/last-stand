package dev.laststand.zombie;

public enum ZombieType {
    WALKER("Walker", 20, 0.23, false, false, 1, 1, 10),
    CLIMBER("Climber", 16, 0.27, true, false, 1, 1, 15),
    RUNNER("Runner", 12, 0.32, false, false, 1, 1, 12),
    BOMBER("Bomber", 24, 0.24, false, true, 1, 1, 25),
    BOSS("Brute", 250, 0.21, false, false, 5, 5, 200),
    CRAWLER("Crawler", 14, 0.30, false, false, 1, 1, 14),
    ARMORED("Armored", 30, 0.20, false, false, 1, 1, 20),
    SPITTER("Spitter", 18, 0.23, false, false, 1, 1, 20),
    BOOMER("Boomer", 30, 0.19, false, false, 1, 1, 20),
    TOXIC("Toxic", 22, 0.23, false, false, 1, 1, 18),
    LONGARM("Long Arm", 24, 0.22, false, false, 2, 1, 18),
    RIOT("Riot", 30, 0.21, false, false, 1, 1, 25),
    FLAMER("Flamer", 24, 0.23, false, false, 1, 1, 25),
    ELECTRIC("Electric", 22, 0.23, false, false, 1, 1, 30),
    GUARDIAN("Guardian", 40, 0.20, false, false, 1, 1, 35);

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

    /** How far this zombie can hit a player. */
    public double reach() { return this == LONGARM ? 3.8 : 2; }

    public String label() { return label; }
    public int defaultReward() { return reward; }
}
