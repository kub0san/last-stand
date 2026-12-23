package dev.laststand.core;

/** What the offhand key (F) does, kept free of Bukkit so it can be unit-tested. */
public final class BindRules {
    public enum Action { NONE, RELOAD, SHOP }

    /** The action plus the action-bar hint (null = say nothing). */
    public record Decision(Action action, String hint) {
        public static final Decision NONE = new Decision(Action.NONE, null);
    }

    private BindRules() {}

    public static Decision decide(boolean standing, boolean rodHeld, int fuel, int capacity,
                                  int canisters, boolean tokenHeld) {
        if (!standing) return Decision.NONE;
        if (rodHeld) {
            if (fuel >= capacity) return new Decision(Action.NONE, "F: fuel full");
            if (canisters <= 0) return new Decision(Action.NONE, "F: no canisters");
            return new Decision(Action.RELOAD, "F: reload (" + canisters + ")");
        }
        if (tokenHeld) return new Decision(Action.SHOP, "F: shop");
        return Decision.NONE;
    }
}
