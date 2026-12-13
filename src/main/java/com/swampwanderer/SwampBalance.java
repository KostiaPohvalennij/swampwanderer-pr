package com.swampwanderer;

/**
 * Centralized combat and weapon balance constants for Swamp Wanderer.
 */
public final class SwampBalance {
    private SwampBalance() {}

    // Twin Bog-Iron Fangs combo scaling (+20% per hit, max +100% at 5 stacks)
    public static final float COMBO_BONUS_PER_STACK = 0.20f;
    public static final int MAX_COMBO_STACKS = 5;
    public static final long COMBO_WINDOW_TICKS = 60L;

    // Epic Fight Twin Fangs attack speed divisors (matched to Twin Bog-Iron Fangs 2.0 base attack speed)
    public static final float AUTO_ATTACK_BASIS_SPEED = 2.00f;
    public static final float AUTO3_BASIS_SPEED = 2.00f;
    public static final float AUTO4_BASIS_SPEED = 1.95f;
    public static final float DASH_BASIS_SPEED = 2.05f;
    public static final float AIRSLASH_BASIS_SPEED = 2.00f;
}
