package com.swampwanderer.client;

import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * Client-side mirror of player progression data, points, and server Dev configuration.
 */
public final class ProgressionClientState {
    private static final PlayerProgressionData DATA = new PlayerProgressionData();
    private static final ProgressionConfig CONFIG = new ProgressionConfig();

    private ProgressionClientState() {}

    public static void applySync(CompoundTag dataTag, CompoundTag configTag) {
        DATA.deserializeNBT(null, dataTag);
        CONFIG.fromTag(configTag);
    }

    public static ProgressionConfig getConfig() {
        return CONFIG;
    }

    public static int getPassivePoints() {
        return DATA.getPassivePoints();
    }

    public static int getActivePoints() {
        return DATA.getActivePoints();
    }

    public static int getPassiveRank(PassiveStat stat) {
        ProgressionConfig.PassiveRule rule = CONFIG.getPassiveRule(stat);
        return Math.min(DATA.getPassiveRank(stat), rule.maxLevel());
    }

    public static int getActiveRank(ResourceLocation skillId) {
        ProgressionConfig.ActiveRule rule = CONFIG.getActiveRule(skillId);
        return Math.min(DATA.getActiveRank(skillId), rule.maxLevel());
    }

    public static boolean isSkillLearned(ResourceLocation skillId) {
        return CONFIG.getActiveRule(skillId).mode() == ProgressionConfig.SkillAvailability.ALWAYS_ACTIVE
            || DATA.getLearnedMirror().contains(skillId);
    }

    public static boolean isSkillEquipped(ResourceLocation skillId) {
        return DATA.getEquippedMirror().contains(skillId);
    }
}
