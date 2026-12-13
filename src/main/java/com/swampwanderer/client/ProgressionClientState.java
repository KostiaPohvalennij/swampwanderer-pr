package com.swampwanderer.client;

import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionConfig;
import com.swampwanderer.progression.SpecializationType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Client-side mirror of player progression data, points, and server Dev configuration.
 */
public final class ProgressionClientState {
    private static final PlayerProgressionData DATA = new PlayerProgressionData();
    private static final ProgressionConfig CONFIG = new ProgressionConfig();

    private ProgressionClientState() {}

    public static void applySync(CompoundTag dataTag, CompoundTag configTag) {
        Minecraft mc = Minecraft.getInstance();
        HolderLookup.Provider provider = mc.player != null
            ? mc.player.registryAccess()
            : (mc.level != null ? mc.level.registryAccess() : null);
        DATA.deserializeNBT(provider, dataTag);
        CONFIG.fromTag(configTag);
    }

    public static ProgressionConfig getConfig() {
        return CONFIG;
    }

    public static int getSkillPoints() {
        return DATA.getSkillPoints();
    }

    public static int getRpgLevel() {
        return DATA.getRpgLevel();
    }

    public static int getRpgXp() {
        return DATA.getRpgXp();
    }

    public static int getRpgXpNext() {
        return PlayerProgressionData.xpForNextLevel(DATA.getRpgLevel());
    }

    public static int getPassivePoints() {
        return DATA.getSkillPoints();
    }

    public static int getActivePoints() {
        return DATA.getSkillPoints();
    }

    public static int getMagicPoints() {
        return DATA.getSkillPoints();
    }

    public static int getPassiveRank(PassiveStat stat) {
        ProgressionConfig.PassiveRule rule = CONFIG.getPassiveRule(stat);
        return Math.min(DATA.getPassiveRank(stat), rule.maxLevel());
    }

    public static int getActiveRank(ResourceLocation skillId) {
        ProgressionConfig.ActiveRule rule = CONFIG.getActiveRule(skillId);
        return Math.min(DATA.getActiveRank(skillId), rule.maxLevel());
    }

    public static int getMagicRank(ResourceLocation spellId) {
        ProgressionConfig.ActiveRule rule = CONFIG.getMagicRule(spellId);
        return Math.min(DATA.getMagicRank(spellId), rule.maxLevel());
    }

    public static boolean isSkillLearned(ResourceLocation skillId) {
        return CONFIG.getActiveRule(skillId).mode() == ProgressionConfig.SkillAvailability.ALWAYS_ACTIVE
            || DATA.getLearnedMirror().contains(skillId);
    }

    public static boolean isMagicLearned(ResourceLocation spellId) {
        ProgressionConfig.SkillAvailability mode = CONFIG.getMagicRule(spellId).mode();
        return mode == ProgressionConfig.SkillAvailability.ALWAYS_ACTIVE
            || mode == ProgressionConfig.SkillAvailability.STARTER_LEARNED
            || DATA.getMagicRank(spellId) > 0;
    }

    public static boolean isMagicScrollUnlocked(ResourceLocation spellId) {
        ProgressionConfig.SkillAvailability mode = CONFIG.getMagicRule(spellId).mode();
        return mode != ProgressionConfig.SkillAvailability.LEARNABLE
            || DATA.isMagicScrollUnlocked(spellId)
            || DATA.getMagicRank(spellId) > 0;
    }

    public static boolean isSkillEquipped(ResourceLocation skillId) {
        return DATA.getEquippedMirror().contains(skillId);
    }

    public static int getUnlockedSpellSlotCount() {
        return DATA.getUnlockedSpellSlotCount(CONFIG);
    }

    public static ResourceLocation getEquippedSpellInSlot(int slot) {
        return DATA.getEquippedSpellInSlot(slot);
    }

    public static int findSpellSlot(ResourceLocation spellId) {
        return DATA.findSpellSlot(spellId);
    }

    public static boolean isSpellEquipped(ResourceLocation spellId) {
        return DATA.findSpellSlot(spellId) >= 0;
    }

    public static int getSelectedSpellSlot() {
        int max = getUnlockedSpellSlotCount();
        return Math.max(0, Math.min(max - 1, DATA.getSelectedSpellSlot()));
    }

    public static void setSelectedSpellSlotLocal(int slot) {
        int max = getUnlockedSpellSlotCount();
        if (max > 0) {
            DATA.setSelectedSpellSlot(Math.floorMod(slot, max));
        }
    }

    public static SpecializationType.BaseClass getBaseClass() {
        return DATA.getBaseClass();
    }

    public static boolean isMulticlassEnderstep() {
        return DATA.isMulticlassEnderstep();
    }

    public static boolean shouldUseEnderstepDodge() {
        return DATA.shouldUseEnderstepDodge();
    }

    public static PlayerProgressionData getData() {
        return DATA;
    }

    public static SpecializationType.Subclass getSubclass() {
        return DATA.getSubclass();
    }

    public static SpecializationType.Subclass getActiveMageSubclass() {
        return DATA.getActiveMageSubclass();
    }

    public static SpecializationType.Subclass getActiveWarriorSubclass() {
        return DATA.getActiveWarriorSubclass();
    }

    public static boolean isSubclassActive(SpecializationType.Subclass sub) {
        return DATA.isSubclassActive(sub);
    }

    public static int getBaseClassRank() {
        return DATA.getBaseClassRank();
    }

    public static int getBaseClassRank(SpecializationType.BaseClass base) {
        return DATA.getBaseClassRank(base);
    }

    public static int getSubclassRank() {
        return DATA.getSubclassRank();
    }

    public static int getSubclassRank(SpecializationType.Subclass sub) {
        return DATA.getSubclassRank(sub);
    }

    public static SpecializationType.Subclass getBridgeSubclass() {
        return DATA.getBridgeSubclass();
    }

    public static int getBridgeRank() {
        return DATA.getBridgeRank();
    }

    public static int getUnlockedExtraBagSlots() {
        return DATA.getUnlockedExtraBagSlots(CONFIG);
    }

    public static ItemStack getExtraBagStack(int index) {
        return DATA.getExtraBagStack(index);
    }
}
