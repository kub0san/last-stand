package dev.laststand.core;

/**
 * Pure placement and effect math for deployable utilities. Bukkit-facing behaviour lives in the
 * utility package; everything here is deterministic and unit tested.
 */
public final class UtilityRules {
    private UtilityRules() {}

    /** Per-type toggle and team-wide active cap. */
    public record Limits(boolean enabled, int maxActive) {
        public Limits {
            maxActive = Math.max(0, maxActive);
        }
    }

    public enum Placement {
        OK,
        DISABLED,
        LIMIT_REACHED,
        OUTSIDE_ARENA,
        TOO_HIGH,
        NO_BUILD_ZONE,
        BLOCKED
    }

    /**
     * Validates a deployment anchor. Terrain facts are passed in so the rule stays independent of
     * Bukkit: the block below must be solid, the anchor and its headroom must be clear, and no
     * player, zombie or other utility may be crowding the spot.
     */
    public static Placement placement(Limits limits, int active, BuildRules rules, BlockPos at,
                                      boolean groundSolid, boolean anchorClear, boolean headroomClear,
                                      boolean crowded) {
        if (limits == null || !limits.enabled()) return Placement.DISABLED;
        if (active >= limits.maxActive()) return Placement.LIMIT_REACHED;
        BuildRules.Verdict position = rules.position(at);
        if (position != BuildRules.Verdict.OK) {
            return switch (position) {
                case OUTSIDE_ARENA -> Placement.OUTSIDE_ARENA;
                case TOO_HIGH -> Placement.TOO_HIGH;
                case NO_BUILD_ZONE -> Placement.NO_BUILD_ZONE;
                case MATERIAL_NOT_ALLOWED, OK -> Placement.BLOCKED;
            };
        }
        if (!groundSolid || !anchorClear || !headroomClear || crowded) return Placement.BLOCKED;
        return Placement.OK;
    }

    /** True when the offset is inside a sphere of {@code radius}. */
    public static boolean within(double dx, double dy, double dz, double radius) {
        return radius > 0 && dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * Linear blast falloff: full damage at the centre, {@code edgeFraction} at the rim, zero outside.
     */
    public static double areaDamage(double base, double distance, double radius, double edgeFraction) {
        if (base <= 0 || radius <= 0 || distance < 0 || distance > radius) return 0;
        double edge = Math.clamp(edgeFraction, 0.0, 1.0);
        double t = radius == 0 ? 0 : distance / radius;
        return base * (1.0 - t * (1.0 - edge));
    }
}
