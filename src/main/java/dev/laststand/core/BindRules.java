package dev.laststand.core;

/** What the offhand key (F) does, kept free of Bukkit so it can be unit-tested. */
public final class BindRules {
    public enum Action { NONE, RELOAD, REFILL, SHOP }

    /** The action plus the action-bar hint (null = say nothing). */
    public record Decision(Action action, String hint) {
        public static final Decision NONE = new Decision(Action.NONE, null);
    }

    private BindRules() {}

    /**
     * @param spec     the held gun's numbers, or null when no gun is held
     * @param rounds   what that gun holds, ignored when {@code spec} is null
     * @param atBox    the player is in range of the ammo box and looking at it
     * @param inShopRange whether the player is in shop range
     * @param duringDay whether it is currently daytime
     */
    public static Decision decide(boolean standing, AmmoSpec spec, Rounds rounds, boolean atBox,
                                   boolean inShopRange, boolean duringDay) {
        if (!standing) return Decision.NONE;
        if (spec != null) {
            if (atBox && rounds.missing(spec) > 0) return new Decision(Action.REFILL, "F: refill");
        }
        if (inShopRange && duringDay) return new Decision(Action.SHOP, "F: open shop");
        if (spec != null) {
            if (rounds.canReload(spec)) return new Decision(Action.RELOAD, "F: reload");
            if (rounds.magazine() >= spec.magazine()) return new Decision(Action.NONE, "F: magazine full");
            return new Decision(Action.NONE, "No reserve ammo - use the ammo box");
        }
        return Decision.NONE;
    }
}