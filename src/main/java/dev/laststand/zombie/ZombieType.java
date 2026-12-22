package dev.laststand.zombie;

public enum ZombieType {
    WALKER("Walker", 20, 0.23, false),
    CLIMBER("Climber", 16, 0.27, true);

    final String label;
    final double health;
    final double speed;
    final boolean climbs;

    ZombieType(String label, double health, double speed, boolean climbs) {
        this.label = label;
        this.health = health;
        this.speed = speed;
        this.climbs = climbs;
    }
}
