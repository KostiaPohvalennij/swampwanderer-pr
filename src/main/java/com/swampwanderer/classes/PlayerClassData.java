package com.swampwanderer.classes;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * Persistent 3-slot class state (Center + Warrior Subclass + Mage Subclass),
 * permanent perk ranks, player-bound skill cooldowns, and temporary class effects to clean on switch.
 */
public class PlayerClassData {
    public static final String NBT_KEY = "ClassSystem";
    private static final String TAG_CENTER = "CenterClass";
    private static final String TAG_WARRIOR_SUB = "WarriorSubclass";
    private static final String TAG_MAGE_SUB = "MageSubclass";
    private static final String TAG_PERK_RANKS = "PerkRanks";
    private static final String TAG_COOLDOWNS = "SkillCooldowns";
    private static final String TAG_TEMP_EFFECTS = "TempEffects";
    private static final String TAG_FAITH = "MonkFaith";

    public static final String PERK_ASSASSIN_SPECIAL_INVIS = "assassin:special_invis";

    private ClassType centerClass = null;
    private SubclassType warriorSubclass = null;
    private SubclassType mageSubclass = null;
    private float faith = -1.0f;
    private final Map<String, Integer> perkRanks = new HashMap<>();
    private final Map<String, Long> skillCooldownEndTicks = new HashMap<>();
    private final Set<ResourceLocation> activeClassTempEffects = new HashSet<>();
    private transient int revision = 0;
    private transient volatile CachedStats statsCache = null;

    private record CachedStats(int revision, ClassConfig config, ClassStatCalculator.ComputedClassStats stats) {}

    int getRevision() {
        return revision;
    }

    ClassStatCalculator.ComputedClassStats getCachedStats(ClassConfig cfg) {
        CachedStats c = statsCache;
        if (c != null && c.revision == revision && c.config == cfg) {
            return c.stats;
        }
        return null;
    }

    void putCachedStats(int rev, ClassConfig cfg, ClassStatCalculator.ComputedClassStats stats) {
        if (rev == revision) {
            statsCache = new CachedStats(rev, cfg, stats);
        }
    }

    public ClassType getCenterClass() {
        return centerClass;
    }

    public void setCenterClass(ClassType centerClass) {
        if (this.centerClass != centerClass) {
            this.centerClass = centerClass;
            revision++;
        }
    }

    public SubclassType getStoredWarriorSubclass() {
        return warriorSubclass;
    }

    public SubclassType getStoredMageSubclass() {
        return mageSubclass;
    }

    public void setWarriorSubclass(SubclassType sub) {
        if ((sub == null || sub.isWarriorGroup()) && this.warriorSubclass != sub) {
            this.warriorSubclass = sub;
            revision++;
        }
    }

    public void setMageSubclass(SubclassType sub) {
        if ((sub == null || sub.isMageGroup()) && this.mageSubclass != sub) {
            this.mageSubclass = sub;
            revision++;
        }
    }

    public boolean isWarriorSlotLocked() {
        return centerClass == null || !centerClass.allowsWarriorSlot();
    }

    public boolean isMageSlotLocked() {
        return centerClass == null || !centerClass.allowsMageSlot();
    }

    public SubclassType getActiveWarriorSubclass() {
        if (isWarriorSlotLocked()) {
            return null;
        }
        return warriorSubclass;
    }

    public SubclassType getActiveMageSubclass() {
        if (isMageSlotLocked()) {
            return null;
        }
        return mageSubclass;
    }

    public boolean isSubclassActive(SubclassType sub) {
        if (sub == null) {
            return false;
        }
        return sub == getActiveWarriorSubclass() || sub == getActiveMageSubclass();
    }

    public float getFaith() {
        return faith;
    }

    public void setFaith(float value) {
        this.faith = Math.max(0.0f, value);
    }

    public int getPerkRank(String key) {
        if (key == null || key.isEmpty()) {
            return 0;
        }
        return Math.max(0, perkRanks.getOrDefault(key, 0));
    }

    public void setPerkRank(String key, int rank) {
        if (key == null || key.isEmpty()) {
            return;
        }
        int clamped = Math.max(0, rank);
        Integer prev = clamped == 0 ? perkRanks.remove(key) : perkRanks.put(key, clamped);
        if ((prev == null ? 0 : prev) != clamped) {
            revision++;
        }
    }

    public Map<String, Integer> getPerkRanksView() {
        return Collections.unmodifiableMap(perkRanks);
    }

    public long getSkillCooldownEndTick(String skillKey) {
        if (skillKey == null || skillKey.isEmpty()) {
            return 0L;
        }
        return skillCooldownEndTicks.getOrDefault(skillKey, 0L);
    }

    public void setSkillCooldownEndTick(String skillKey, long endTick) {
        if (skillKey == null || skillKey.isEmpty()) {
            return;
        }
        if (endTick <= 0L) {
            skillCooldownEndTicks.remove(skillKey);
        } else {
            skillCooldownEndTicks.put(skillKey, endTick);
        }
    }

    public boolean isSkillOnCooldown(String skillKey, long currentGameTime) {
        return getSkillCooldownEndTick(skillKey) > currentGameTime;
    }

    public Map<String, Long> getSkillCooldownsView() {
        return Collections.unmodifiableMap(skillCooldownEndTicks);
    }

    public void trackTempEffect(ResourceLocation effectId) {
        if (effectId != null) {
            activeClassTempEffects.add(effectId);
        }
    }

    public Set<ResourceLocation> drainTempEffects() {
        Set<ResourceLocation> copy = new HashSet<>(activeClassTempEffects);
        activeClassTempEffects.clear();
        return copy;
    }

    public Set<ResourceLocation> getTempEffectsView() {
        return Collections.unmodifiableSet(activeClassTempEffects);
    }

    public boolean hasActiveAssassinInvisibilityPerk() {
        return isSubclassActive(SubclassType.ASSASSIN) && getPerkRank(PERK_ASSASSIN_SPECIAL_INVIS) >= 1;
    }

    public void clearAll() {
        centerClass = null;
        warriorSubclass = null;
        mageSubclass = null;
        perkRanks.clear();
        skillCooldownEndTicks.clear();
        activeClassTempEffects.clear();
        faith = 0.0f;
        revision++;
        statsCache = null;
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        if (centerClass != null) {
            tag.putString(TAG_CENTER, centerClass.id());
        }
        if (warriorSubclass != null) {
            tag.putString(TAG_WARRIOR_SUB, warriorSubclass.id());
        }
        if (mageSubclass != null) {
            tag.putString(TAG_MAGE_SUB, mageSubclass.id());
        }
        CompoundTag perksTag = new CompoundTag();
        for (Map.Entry<String, Integer> e : perkRanks.entrySet()) {
            if (e.getValue() > 0) {
                perksTag.putInt(e.getKey(), e.getValue());
            }
        }
        tag.put(TAG_PERK_RANKS, perksTag);

        CompoundTag cdsTag = new CompoundTag();
        for (Map.Entry<String, Long> e : skillCooldownEndTicks.entrySet()) {
            if (e.getValue() > 0L) {
                cdsTag.putLong(e.getKey(), e.getValue());
            }
        }
        tag.put(TAG_COOLDOWNS, cdsTag);

        ListTag tempTag = new ListTag();
        for (ResourceLocation id : activeClassTempEffects) {
            tempTag.add(StringTag.valueOf(id.toString()));
        }
        tag.put(TAG_TEMP_EFFECTS, tempTag);
        tag.putFloat(TAG_FAITH, faith);
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        centerClass = null;
        warriorSubclass = null;
        mageSubclass = null;
        perkRanks.clear();
        skillCooldownEndTicks.clear();
        activeClassTempEffects.clear();
        faith = -1.0f;
        revision++;
        statsCache = null;
        if (tag == null) {
            return;
        }
        if (tag.contains(TAG_FAITH, Tag.TAG_ANY_NUMERIC)) {
            float saved = tag.getFloat(TAG_FAITH);
            faith = saved < 0.0f ? -1.0f : Math.max(0.0f, saved);
        }
        centerClass = ClassType.byId(tag.getString(TAG_CENTER));
        SubclassType w = SubclassType.byId(tag.getString(TAG_WARRIOR_SUB));
        if (w != null && w.isWarriorGroup()) {
            warriorSubclass = w;
        }
        SubclassType m = SubclassType.byId(tag.getString(TAG_MAGE_SUB));
        if (m != null && m.isMageGroup()) {
            mageSubclass = m;
        }
        if (tag.contains(TAG_PERK_RANKS, Tag.TAG_COMPOUND)) {
            CompoundTag perksTag = tag.getCompound(TAG_PERK_RANKS);
            for (String k : perksTag.getAllKeys()) {
                int r = perksTag.getInt(k);
                if (r > 0) {
                    perkRanks.put(k, r);
                }
            }
        }
        if (tag.contains(TAG_COOLDOWNS, Tag.TAG_COMPOUND)) {
            CompoundTag cdsTag = tag.getCompound(TAG_COOLDOWNS);
            for (String k : cdsTag.getAllKeys()) {
                long end = cdsTag.getLong(k);
                if (end > 0L) {
                    skillCooldownEndTicks.put(k, end);
                }
            }
        }
        if (tag.contains(TAG_TEMP_EFFECTS, Tag.TAG_LIST)) {
            ListTag list = tag.getList(TAG_TEMP_EFFECTS, Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
                if (id != null) {
                    activeClassTempEffects.add(id);
                }
            }
        }
    }
}
