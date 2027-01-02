package com.swampwanderer.client;

import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.progression.PassiveStat;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionConfig;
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
    private static int localSelectedSlot = -1;
    private static long syncVersion = 0L;

    private ProgressionClientState() {}

    public static long getSyncVersion() {
        return syncVersion;
    }

    public static void resetClientState() {
        DATA.deserializeNBT(null, new CompoundTag());
        CONFIG.fromTag(new CompoundTag());
        localSelectedSlot = -1;
        syncVersion++;
    }

    public static void applySync(CompoundTag dataTag, CompoundTag configTag, String classConfigJson) {
        Minecraft mc = Minecraft.getInstance();
        HolderLookup.Provider provider = mc.player != null
            ? mc.player.registryAccess()
            : (mc.level != null ? mc.level.registryAccess() : null);
        DATA.deserializeNBT(provider, dataTag);
        CONFIG.fromTag(configTag);
        if (localSelectedSlot >= 0) {
            int max = getUnlockedSpellSlotCount();
            if (max > 0) {
                DATA.setSelectedSpellSlot(Math.min(max - 1, localSelectedSlot));
            }
        }
        if (classConfigJson != null && !classConfigJson.isBlank()) {
            ClassConfigManager.applySyncedJson(classConfigJson);
        }
        syncVersion++;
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
            int clamped = Math.floorMod(slot, max);
            localSelectedSlot = clamped;
            DATA.setSelectedSpellSlot(clamped);
        }
    }

    public static PlayerClassData getClassData() {
        return DATA.getClassData();
    }

    public static ClassType getCenterClass() {
        return DATA.getClassData().getCenterClass();
    }

    public static SubclassType getActiveMageSubclass() {
        return DATA.getClassData().getActiveMageSubclass();
    }

    public static SubclassType getActiveWarriorSubclass() {
        return DATA.getClassData().getActiveWarriorSubclass();
    }

    public static SubclassType getStoredMageSubclass() {
        return DATA.getClassData().getStoredMageSubclass();
    }

    public static SubclassType getStoredWarriorSubclass() {
        return DATA.getClassData().getStoredWarriorSubclass();
    }

    private static volatile float clientFaith = 100.0f;
    private static volatile float clientMaxFaith = 100.0f;

    public static void handleFaithSync(float faith, float maxFaith) {
        clientMaxFaith = Math.max(0.0f, maxFaith);
        clientFaith = Math.max(0.0f, Math.min(clientMaxFaith, faith));
    }

    public static float getClientFaith() {
        return clientFaith;
    }

    public static float getClientMaxFaith() {
        return clientMaxFaith;
    }

    public static boolean isSubclassActive(SubclassType sub) {
        return DATA.getClassData().isSubclassActive(sub);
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

    public static int getUnlockedExtraBagSlots() {
        return DATA.getUnlockedExtraBagSlots(CONFIG);
    }

    public static ItemStack getExtraBagStack(int index) {
        return DATA.getExtraBagStack(index);
    }
}
