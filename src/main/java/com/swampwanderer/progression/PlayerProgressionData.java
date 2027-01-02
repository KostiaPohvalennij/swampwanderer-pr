package com.swampwanderer.progression;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persistent player progression data storing separate category points and ranks.
 */
public class PlayerProgressionData implements INBTSerializable<CompoundTag> {
    private static final Logger LOGGER = LoggerFactory.getLogger(PlayerProgressionData.class);
    private static final String TAG_PASSIVES = "Passives";
    private static final String TAG_ACTIVES = "Actives";
    private static final String TAG_MAGICS = "Magics";
    private static final String TAG_PASSIVE_POINTS = "PassivePoints";
    private static final String TAG_ACTIVE_POINTS = "ActivePoints";
    private static final String TAG_MAGIC_POINTS = "MagicPoints";
    private static final String TAG_SKILL_POINTS = "SkillPoints";
    private static final String TAG_RPG_LEVEL = "RpgLevel";
    private static final String TAG_RPG_XP = "RpgXp";
    private static final String TAG_LEARNED_MIRROR = "LearnedMirror";
    private static final String TAG_EQUIPPED_MIRROR = "EquippedMirror";
    private static final String TAG_COEXISTING_EQUIPPED = "CoexistingEquipped";
    private static final String TAG_EQUIPPED_SPELLS = "EquippedSpells";
    private static final String TAG_SELECTED_SPELL_SLOT = "SelectedSpellSlot";
    private static final String TAG_EXTRA_BAG = "ExtraBag";
    private static final String TAG_UNLOCKED_MAGIC_SPELLS = "UnlockedMagicSpells";
    private static final String TAG_QUEN_SHIELD_HP = "QuenShieldHp";
    private static final String TAG_QUEN_COOLDOWN_TICKS = "QuenCooldownTicks";
    private static final String TAG_MULTICLASS_ENDERSTEP = "MulticlassEnderstep";
    public static final int BASE_SPELL_SLOTS = 2;
    public static final int MAX_SPELL_SLOTS_CAP = 12;
    public static final int EXTRA_BAG_SIZE = 54;

    private int skillPoints = 0;
    private int rpgLevel = 1;
    private int rpgXp = 0;
    private final EnumMap<PassiveStat, Integer> passiveRanks = new EnumMap<>(PassiveStat.class);
    private final Map<ResourceLocation, Integer> activeRanks = new HashMap<>();
    private final Map<ResourceLocation, Integer> magicRanks = new HashMap<>();
    private final Set<ResourceLocation> learnedMirror = new HashSet<>();
    private final Set<ResourceLocation> equippedMirror = new HashSet<>();
    private final Set<ResourceLocation> coexistingEquipped = new HashSet<>();
    private final java.util.List<ResourceLocation> equippedSpells = new java.util.ArrayList<>();
    private final Set<ResourceLocation> unlockedMagicSpells = new HashSet<>();
    private int selectedSpellSlot = 0;
    private float quenShieldHp = 0.0f;
    private int quenCooldownTicks = 0;
    private final com.swampwanderer.classes.PlayerClassData classData = new com.swampwanderer.classes.PlayerClassData();
    private NonNullList<ItemStack> extraBag;

    public PlayerProgressionData() {
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
    }

    public int getSkillPoints() {
        return skillPoints;
    }

    public void setSkillPoints(int points) {
        this.skillPoints = Math.max(0, points);
    }

    public void addSkillPoints(int delta) {
        long next = (long) this.skillPoints + delta;
        setSkillPoints((int) Math.max(0L, Math.min(Integer.MAX_VALUE, next)));
    }

    public int getRpgLevel() {
        return Math.max(1, rpgLevel);
    }

    public void setRpgLevel(int level) {
        this.rpgLevel = Math.max(1, level);
    }

    public int getRpgXp() {
        return Math.max(0, rpgXp);
    }

    public void setRpgXp(int xp) {
        this.rpgXp = Math.max(0, xp);
    }

    public static int xpForNextLevel(int level) {
        return 100 + Math.max(0, level - 1) * 50;
    }

    /**
     * Adds custom mob-kill RPG XP, leveling up up to ClassConfig.maxRpgLevel and granting skillPointsPerLevel.
     * @return number of levels gained
     */
    public int addRpgXp(int amount) {
        if (amount <= 0) {
            return 0;
        }
        com.swampwanderer.classes.ClassConfig cfg = com.swampwanderer.classes.ClassConfigManager.get();
        int maxLevel = Math.max(1, cfg.maxRpgLevel);
        if (this.rpgLevel >= maxLevel) {
            this.rpgLevel = maxLevel;
            this.rpgXp = 0;
            return 0;
        }
        long xpPool = (long) this.rpgXp + amount;
        int gained = 0;
        while (this.rpgLevel < maxLevel && xpPool >= xpForNextLevel(this.rpgLevel)) {
            xpPool -= xpForNextLevel(this.rpgLevel);
            this.rpgLevel++;
            addSkillPoints(Math.max(0, cfg.skillPointsPerLevel));
            gained++;
        }
        if (this.rpgLevel >= maxLevel) {
            this.rpgXp = 0;
        } else {
            this.rpgXp = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, xpPool));
        }
        return gained;
    }

    public int getPassivePoints() {
        return getSkillPoints();
    }

    public void setPassivePoints(int points) {
        setSkillPoints(points);
    }

    public void addPassivePoints(int delta) {
        addSkillPoints(delta);
    }

    public int getActivePoints() {
        return getSkillPoints();
    }

    public void setActivePoints(int points) {
        setSkillPoints(points);
    }

    public void addActivePoints(int delta) {
        addSkillPoints(delta);
    }

    public int getMagicPoints() {
        return getSkillPoints();
    }

    public void setMagicPoints(int points) {
        setSkillPoints(points);
    }

    public void addMagicPoints(int delta) {
        addSkillPoints(delta);
    }

    public int getPassiveRank(PassiveStat stat) {
        return passiveRanks.getOrDefault(stat, 0);
    }

    public void setPassiveRank(PassiveStat stat, int rank) {
        passiveRanks.put(stat, Math.max(0, rank));
    }

    public int getActiveRank(ResourceLocation skillId) {
        if (skillId == null) {
            return 0;
        }
        return activeRanks.getOrDefault(skillId, 0);
    }

    public void setActiveRank(ResourceLocation skillId, int rank) {
        if (skillId == null) {
            return;
        }
        int clamped = Math.max(0, rank);
        if (clamped == 0) {
            activeRanks.remove(skillId);
        } else {
            activeRanks.put(skillId, clamped);
        }
    }

    public int getMagicRank(ResourceLocation spellId) {
        if (spellId == null) {
            return 0;
        }
        return magicRanks.getOrDefault(spellId, 0);
    }

    public void setMagicRank(ResourceLocation spellId, int rank) {
        if (spellId == null) {
            return;
        }
        int clamped = Math.max(0, rank);
        if (clamped == 0) {
            magicRanks.remove(spellId);
        } else {
            magicRanks.put(spellId, clamped);
        }
    }

    public void resetAllRanks() {
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
        activeRanks.clear();
        magicRanks.clear();
        coexistingEquipped.clear();
        equippedSpells.clear();
        selectedSpellSlot = 0;
    }

    public int getUnlockedSpellSlotCount(ProgressionConfig config) {
        ProgressionConfig.PassiveRule rule = config.getPassiveRule(PassiveStat.SPELL_SLOTS);
        if (!rule.enabled()) {
            return BASE_SPELL_SLOTS;
        }
        int rank = Math.min(getPassiveRank(PassiveStat.SPELL_SLOTS), rule.maxLevel());
        int bonus = (int) Math.round(rank * rule.perLevel());
        return Math.max(1, Math.min(MAX_SPELL_SLOTS_CAP, BASE_SPELL_SLOTS + bonus));
    }

    public java.util.List<ResourceLocation> getEquippedSpells() {
        return Collections.unmodifiableList(equippedSpells);
    }

    public ResourceLocation getEquippedSpellInSlot(int slot) {
        if (slot < 0 || slot >= equippedSpells.size()) {
            return null;
        }
        return equippedSpells.get(slot);
    }

    public int findSpellSlot(ResourceLocation spellId) {
        if (spellId == null) {
            return -1;
        }
        for (int i = 0; i < equippedSpells.size(); i++) {
            if (spellId.equals(equippedSpells.get(i))) {
                return i;
            }
        }
        return -1;
    }

    public void setEquippedSpellInSlot(int slot, ResourceLocation spellId, int maxSlots) {
        if (slot < 0 || slot >= maxSlots) {
            return;
        }
        while (equippedSpells.size() < maxSlots) {
            equippedSpells.add(null);
        }
        if (spellId != null) {
            for (int i = 0; i < equippedSpells.size(); i++) {
                if (i != slot && spellId.equals(equippedSpells.get(i))) {
                    equippedSpells.set(i, null);
                }
            }
        }
        equippedSpells.set(slot, spellId);
    }

    public boolean equipSpellInFirstFreeSlot(ResourceLocation spellId, int maxSlots) {
        if (spellId == null || maxSlots <= 0) {
            return false;
        }
        if (findSpellSlot(spellId) >= 0) {
            return true;
        }
        while (equippedSpells.size() < maxSlots) {
            equippedSpells.add(null);
        }
        for (int i = 0; i < maxSlots; i++) {
            if (equippedSpells.get(i) == null) {
                equippedSpells.set(i, spellId);
                return true;
            }
        }
        int target = Math.max(0, Math.min(maxSlots - 1, selectedSpellSlot));
        equippedSpells.set(target, spellId);
        return true;
    }

    public void unequipSpell(ResourceLocation spellId) {
        if (spellId == null) {
            return;
        }
        for (int i = 0; i < equippedSpells.size(); i++) {
            if (spellId.equals(equippedSpells.get(i))) {
                equippedSpells.set(i, null);
            }
        }
    }

    public int getSelectedSpellSlot() {
        return selectedSpellSlot;
    }

    public void setSelectedSpellSlot(int slot) {
        this.selectedSpellSlot = Math.max(0, slot);
    }

    public com.swampwanderer.classes.PlayerClassData getClassData() {
        return classData;
    }

    public float getQuenShieldHp() {
        return quenShieldHp;
    }

    public void setQuenShieldHp(float hp) {
        this.quenShieldHp = Math.max(0.0f, hp);
    }

    public int getQuenCooldownTicks() {
        return quenCooldownTicks;
    }

    public void setQuenCooldownTicks(int ticks) {
        this.quenCooldownTicks = Math.max(0, ticks);
    }

    public int getUnlockedExtraBagSlots(ProgressionConfig config) {
        if (config == null) {
            return 0;
        }
        ProgressionConfig.PassiveRule rule = config.getPassiveRule(PassiveStat.CARRY_CAPACITY);
        int bonus = (int) Math.round(rule.cumulativeBonus(PassiveStat.CARRY_CAPACITY, getPassiveRank(PassiveStat.CARRY_CAPACITY)));
        return Math.max(0, Math.min(EXTRA_BAG_SIZE, bonus));
    }

    public ItemStack getExtraBagStack(int index) {
        NonNullList<ItemStack> bag = getExtraBag();
        if (index < 0 || index >= bag.size()) {
            return ItemStack.EMPTY;
        }
        return bag.get(index);
    }

    public void setExtraBagStack(int index, ItemStack stack) {
        NonNullList<ItemStack> bag = getExtraBag();
        if (index < 0 || index >= bag.size()) {
            return;
        }
        bag.set(index, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    public NonNullList<ItemStack> getExtraBag() {
        if (extraBag == null) {
            extraBag = NonNullList.withSize(EXTRA_BAG_SIZE, ItemStack.EMPTY);
        }
        return extraBag;
    }

    public boolean isMagicScrollUnlocked(ResourceLocation spellId) {
        return spellId != null && (unlockedMagicSpells.contains(spellId) || getMagicRank(spellId) > 0);
    }

    public boolean unlockMagicScroll(ResourceLocation spellId) {
        if (spellId == null) {
            return false;
        }
        return unlockedMagicSpells.add(spellId);
    }

    public Set<ResourceLocation> getUnlockedMagicSpells() {
        return Collections.unmodifiableSet(unlockedMagicSpells);
    }

    public Set<ResourceLocation> getCoexistingEquipped() {
        return Collections.unmodifiableSet(coexistingEquipped);
    }

    public boolean isCoexistingEquipped(ResourceLocation skillId) {
        return skillId != null && coexistingEquipped.contains(skillId);
    }

    public void setCoexistingEquipped(ResourceLocation skillId, boolean equipped) {
        if (skillId == null) {
            return;
        }
        if (equipped) {
            coexistingEquipped.add(skillId);
        } else {
            coexistingEquipped.remove(skillId);
        }
    }

    public Set<ResourceLocation> getLearnedMirror() {
        return Collections.unmodifiableSet(learnedMirror);
    }

    public Set<ResourceLocation> getEquippedMirror() {
        return Collections.unmodifiableSet(equippedMirror);
    }

    public void applyAttributes(Player player, ProgressionConfig config) {
        for (int i = 0; i < PassiveStat.LEGACY_REMOVED_ATTRIBUTES_AND_MODIFIERS.size(); i += 2) {
            ResourceLocation attrId = PassiveStat.LEGACY_REMOVED_ATTRIBUTES_AND_MODIFIERS.get(i);
            ResourceLocation modId = PassiveStat.LEGACY_REMOVED_ATTRIBUTES_AND_MODIFIERS.get(i + 1);
            BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                AttributeInstance instance = player.getAttribute(holder);
                if (instance != null) {
                    instance.removeModifier(modId);
                }
            });
        }

        for (PassiveStat stat : PassiveStat.values()) {
            ProgressionConfig.PassiveRule rule = config.getPassiveRule(stat);
            stat.resolveAttribute().ifPresent(holder -> {
                AttributeInstance instance = player.getAttribute(holder);
                if (instance == null) {
                    return;
                }
                int rank = rule.enabled() ? Math.min(getPassiveRank(stat), rule.maxLevel()) : 0;
                ResourceLocation modifierId = stat.modifierId();
                instance.removeModifier(modifierId);
                double bonus = rule.cumulativeBonus(stat, rank);
                if (rank > 0 && bonus > 0.0) {
                    instance.addTransientModifier(new AttributeModifier(
                        modifierId,
                        bonus,
                        stat.operation()
                    ));
                }
            });
        }
        com.swampwanderer.classes.ClassAttributeApplier.applyAttributes(
            player, classData, com.swampwanderer.classes.ClassConfigManager.get()
        );
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private boolean multiclassEnderstep = false;

    public boolean isMulticlassEnderstep() {
        return multiclassEnderstep;
    }

    public void setMulticlassEnderstep(boolean multiclassEnderstep) {
        this.multiclassEnderstep = multiclassEnderstep;
    }

    public boolean shouldUseEnderstepDodge() {
        com.swampwanderer.classes.ClassType center = classData.getCenterClass();
        if (center == com.swampwanderer.classes.ClassType.MAGE) {
            return true;
        }
        if (center != null && center.isMulticlass()) {
            return multiclassEnderstep;
        }
        return false;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        root.putInt(TAG_SKILL_POINTS, skillPoints);
        root.putInt(TAG_RPG_LEVEL, getRpgLevel());
        root.putInt(TAG_RPG_XP, getRpgXp());
        root.put(com.swampwanderer.classes.PlayerClassData.NBT_KEY, classData.serializeNBT());
        root.putBoolean(TAG_MULTICLASS_ENDERSTEP, multiclassEnderstep);

        CompoundTag passivesTag = new CompoundTag();
        for (PassiveStat stat : PassiveStat.values()) {
            int rank = getPassiveRank(stat);
            if (rank > 0) {
                passivesTag.putInt(stat.id(), rank);
            }
        }
        root.put(TAG_PASSIVES, passivesTag);

        CompoundTag activesTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : activeRanks.entrySet()) {
            if (entry.getValue() > 0) {
                activesTag.putInt(entry.getKey().toString(), entry.getValue());
            }
        }
        root.put(TAG_ACTIVES, activesTag);

        CompoundTag magicsTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : magicRanks.entrySet()) {
            if (entry.getValue() > 0) {
                magicsTag.putInt(entry.getKey().toString(), entry.getValue());
            }
        }
        root.put(TAG_MAGICS, magicsTag);
        ListTag coexistList = new ListTag();
        for (ResourceLocation id : coexistingEquipped) {
            coexistList.add(StringTag.valueOf(id.toString()));
        }
        root.put(TAG_COEXISTING_EQUIPPED, coexistList);

        ListTag unlockedMagicList = new ListTag();
        for (ResourceLocation id : unlockedMagicSpells) {
            unlockedMagicList.add(StringTag.valueOf(id.toString()));
        }
        root.put(TAG_UNLOCKED_MAGIC_SPELLS, unlockedMagicList);

        ListTag spellsList = new ListTag();
        for (ResourceLocation id : equippedSpells) {
            spellsList.add(StringTag.valueOf(id != null ? id.toString() : ""));
        }
        root.put(TAG_EQUIPPED_SPELLS, spellsList);
        root.putInt(TAG_SELECTED_SPELL_SLOT, selectedSpellSlot);
        root.putFloat(TAG_QUEN_SHIELD_HP, quenShieldHp);
        root.putInt(TAG_QUEN_COOLDOWN_TICKS, quenCooldownTicks);

        if (provider != null) {
            ListTag bagList = new ListTag();
            NonNullList<ItemStack> bag = getExtraBag();
            for (int i = 0; i < bag.size(); i++) {
                ItemStack stack = bag.get(i);
                if (!stack.isEmpty()) {
                    try {
                        Tag itemTag = stack.save(provider);
                        if (itemTag instanceof CompoundTag compound) {
                            CompoundTag entry = new CompoundTag();
                            entry.putByte("Slot", (byte) i);
                            entry.put("Item", compound);
                            bagList.add(entry);
                        }
                    } catch (Exception e) {
                        LOGGER.error("Failed to serialize ExtraBag slot {} ({})", i, stack.getItem(), e);
                    }
                }
            }
            root.put(TAG_EXTRA_BAG, bagList);
        }
        return root;
    }

    public CompoundTag writeSyncTag(Set<ResourceLocation> serverLearned, Set<ResourceLocation> serverEquipped, HolderLookup.Provider provider) {
        CompoundTag root = serializeNBT(provider);
        ListTag learnedList = new ListTag();
        for (ResourceLocation id : serverLearned) {
            learnedList.add(StringTag.valueOf(id.toString()));
        }
        root.put(TAG_LEARNED_MIRROR, learnedList);

        Set<ResourceLocation> mergedEquipped = new HashSet<>(serverEquipped);
        mergedEquipped.addAll(coexistingEquipped);
        ListTag equippedList = new ListTag();
        for (ResourceLocation id : mergedEquipped) {
            equippedList.add(StringTag.valueOf(id.toString()));
        }
        root.put(TAG_EQUIPPED_MIRROR, equippedList);
        return root;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag root) {
        skillPoints = 0;
        rpgLevel = 1;
        rpgXp = 0;
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
        activeRanks.clear();
        magicRanks.clear();
        learnedMirror.clear();
        equippedMirror.clear();
        coexistingEquipped.clear();
        unlockedMagicSpells.clear();
        quenShieldHp = 0.0f;
        quenCooldownTicks = 0;

        if (root == null) {
            return;
        }
        if (root.contains(TAG_SKILL_POINTS)) {
            skillPoints = Math.max(0, root.getInt(TAG_SKILL_POINTS));
        } else {
            skillPoints = Math.max(0, root.getInt(TAG_PASSIVE_POINTS) + root.getInt(TAG_ACTIVE_POINTS) + root.getInt(TAG_MAGIC_POINTS));
        }
        rpgLevel = Math.max(1, root.contains(TAG_RPG_LEVEL) ? root.getInt(TAG_RPG_LEVEL) : 1);
        rpgXp = Math.max(0, root.getInt(TAG_RPG_XP));

        if (root.contains(TAG_PASSIVES, Tag.TAG_COMPOUND)) {
            CompoundTag passivesTag = root.getCompound(TAG_PASSIVES);
            for (PassiveStat stat : PassiveStat.values()) {
                if (passivesTag.contains(stat.id(), Tag.TAG_INT)) {
                    setPassiveRank(stat, passivesTag.getInt(stat.id()));
                }
            }
        }
        if (root.contains(TAG_ACTIVES, Tag.TAG_COMPOUND)) {
            CompoundTag activesTag = root.getCompound(TAG_ACTIVES);
            for (String key : activesTag.getAllKeys()) {
                ResourceLocation skillId = ResourceLocation.tryParse(key);
                if (skillId != null) {
                    setActiveRank(skillId, activesTag.getInt(key));
                }
            }
        }
        if (root.contains(TAG_MAGICS, Tag.TAG_COMPOUND)) {
            CompoundTag magicsTag = root.getCompound(TAG_MAGICS);
            for (String key : magicsTag.getAllKeys()) {
                ResourceLocation spellId = ResourceLocation.tryParse(key);
                if (spellId != null) {
                    setMagicRank(spellId, magicsTag.getInt(key));
                }
            }
        }
        if (root.contains(TAG_LEARNED_MIRROR, Tag.TAG_LIST)) {
            ListTag learnedList = root.getList(TAG_LEARNED_MIRROR, Tag.TAG_STRING);
            for (int i = 0; i < learnedList.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(learnedList.getString(i));
                if (id != null) {
                    learnedMirror.add(id);
                }
            }
        }
        if (root.contains(TAG_EQUIPPED_MIRROR, Tag.TAG_LIST)) {
            ListTag equippedList = root.getList(TAG_EQUIPPED_MIRROR, Tag.TAG_STRING);
            for (int i = 0; i < equippedList.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(equippedList.getString(i));
                if (id != null) {
                    equippedMirror.add(id);
                }
            }
        }
        if (root.contains(TAG_COEXISTING_EQUIPPED, Tag.TAG_LIST)) {
            ListTag coexistList = root.getList(TAG_COEXISTING_EQUIPPED, Tag.TAG_STRING);
            for (int i = 0; i < coexistList.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(coexistList.getString(i));
                if (id != null) {
                    coexistingEquipped.add(id);
                }
            }
        }
        if (root.contains(TAG_UNLOCKED_MAGIC_SPELLS, Tag.TAG_LIST)) {
            ListTag unlockedMagicList = root.getList(TAG_UNLOCKED_MAGIC_SPELLS, Tag.TAG_STRING);
            for (int i = 0; i < unlockedMagicList.size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(unlockedMagicList.getString(i));
                if (id != null) {
                    unlockedMagicSpells.add(id);
                }
            }
        }
        equippedSpells.clear();
        if (root.contains(TAG_EQUIPPED_SPELLS, Tag.TAG_LIST)) {
            ListTag spellsList = root.getList(TAG_EQUIPPED_SPELLS, Tag.TAG_STRING);
            for (int i = 0; i < spellsList.size(); i++) {
                String raw = spellsList.getString(i);
                equippedSpells.add(raw.isEmpty() ? null : ResourceLocation.tryParse(raw));
            }
        }
        selectedSpellSlot = Math.max(0, root.getInt(TAG_SELECTED_SPELL_SLOT));
        quenShieldHp = Math.max(0.0f, root.getFloat(TAG_QUEN_SHIELD_HP));
        quenCooldownTicks = Math.max(0, root.getInt(TAG_QUEN_COOLDOWN_TICKS));
        if (root.contains(com.swampwanderer.classes.PlayerClassData.NBT_KEY, Tag.TAG_COMPOUND)) {
            classData.deserializeNBT(root.getCompound(com.swampwanderer.classes.PlayerClassData.NBT_KEY));
        } else {
            classData.clearAll();
        }
        multiclassEnderstep = root.getBoolean(TAG_MULTICLASS_ENDERSTEP);

        NonNullList<ItemStack> bag = getExtraBag();
        for (int i = 0; i < bag.size(); i++) {
            bag.set(i, ItemStack.EMPTY);
        }
        if (provider != null && root.contains(TAG_EXTRA_BAG, Tag.TAG_LIST)) {
            ListTag bagList = root.getList(TAG_EXTRA_BAG, Tag.TAG_COMPOUND);
            for (int i = 0; i < bagList.size(); i++) {
                CompoundTag entry = bagList.getCompound(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot >= 0 && slot < bag.size() && entry.contains("Item", Tag.TAG_COMPOUND)) {
                    try {
                        bag.set(slot, ItemStack.parseOptional(provider, entry.getCompound("Item")));
                    } catch (Exception e) {
                        LOGGER.error("Failed to deserialize ExtraBag slot {}", slot, e);
                    }
                }
            }
        }
    }
}
