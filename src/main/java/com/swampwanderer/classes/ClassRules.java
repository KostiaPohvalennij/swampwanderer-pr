package com.swampwanderer.classes;

import com.swampwanderer.progression.PlayerProgressionData;
import net.minecraft.resources.ResourceLocation;

/**
 * Shared class rules used by server logic, mixins, and client UI.
 */
public final class ClassRules {
    public static final ResourceLocation INVISIBILITY_SPELL_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "invisibility");
    public static final int INVISIBILITY_DEFAULT_MAX_LEVEL = 3;
    public static final int INVISIBILITY_ASSASSIN_MAX_LEVEL = 6;

    private ClassRules() {}

    public static int getEffectiveMagicMaxLevel(PlayerProgressionData data, ResourceLocation spellId, int ruleMaxLevel) {
        if (INVISIBILITY_SPELL_ID.equals(spellId)) {
            boolean unlocked = data != null && data.getClassData().hasActiveAssassinInvisibilityPerk();
            int cap = unlocked ? INVISIBILITY_ASSASSIN_MAX_LEVEL : INVISIBILITY_DEFAULT_MAX_LEVEL;
            return Math.max(1, Math.min(ruleMaxLevel, cap));
        }
        return ruleMaxLevel;
    }

    public static boolean hasFullInvisibilityUnlocked(PlayerProgressionData data) {
        return data != null && data.getClassData().hasActiveAssassinInvisibilityPerk();
    }
}
