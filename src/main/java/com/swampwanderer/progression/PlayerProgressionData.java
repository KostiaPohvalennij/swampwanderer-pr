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

/**
 * Persistent player progression data storing separate category points and ranks.
 */
public class PlayerProgressionData implements INBTSerializable<CompoundTag> {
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
    private static final String TAG_BASE_CLASS = "BaseClass";
    private static final String TAG_SUBCLASS = "Subclass";
    private static final String TAG_MAGE_SUBCLASS = "MageSubclass";
    private static final String TAG_WARRIOR_SUBCLASS = "WarriorSubclass";
    private static final String TAG_BASE_CLASS_RANK = "BaseClassRank";
    private static final String TAG_SUBCLASS_RANK = "SubclassRank";
    private static final String TAG_BASE_CLASS_RANKS = "BaseClassRanks";
    private static final String TAG_SUBCLASS_RANKS = "SubclassRanks";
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
    private String selectedBaseClass = "";
    private String selectedMageSubclass = "";
    private String selectedWarriorSubclass = "";
    private final EnumMap<SpecializationType.BaseClass, Integer> baseClassRanks = new EnumMap<>(SpecializationType.BaseClass.class);
    private final EnumMap<SpecializationType.Subclass, Integer> subclassRanks = new EnumMap<>(SpecializationType.Subclass.class);
    private final NonNullList<ItemStack> extraBag = NonNullList.withSize(EXTRA_BAG_SIZE, ItemStack.EMPTY);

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
        setSkillPoints(this.skillPoints + delta);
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
     * Adds custom mob-kill RPG XP, leveling up and granting +1 unified skill point per level gained.
     * @return number of levels gained
     */
    public int addRpgXp(int amount) {
        if (amount <= 0) {
            return 0;
        }
        this.rpgXp += amount;
        int gained = 0;
        while (this.rpgXp >= xpForNextLevel(this.rpgLevel)) {
            this.rpgXp -= xpForNextLevel(this.rpgLevel);
            this.rpgLevel++;
            this.skillPoints++;
            gained++;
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
        selectedBaseClass = "";
        selectedMageSubclass = "";
        selectedWarriorSubclass = "";
        baseClassRanks.clear();
        subclassRanks.clear();
        unlockedMagicSpells.clear();
        multiclassEnderstep = false;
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

    public SpecializationType.BaseClass getBaseClass() {
        return SpecializationType.BaseClass.byId(this.selectedBaseClass);
    }

    public void setBaseClass(SpecializationType.BaseClass baseClass) {
        this.selectedBaseClass = baseClass == null ? "" : baseClass.id();
        if (baseClass == null) {
            this.selectedMageSubclass = "";
            this.selectedWarriorSubclass = "";
            return;
        }
        this.baseClassRanks.putIfAbsent(baseClass, 0);
        SpecializationType.Subclass mage = getMageSubclass();
        if (mage != null && !SpecializationType.isCompatible(baseClass, mage)) {
            this.selectedMageSubclass = "";
        }
        SpecializationType.Subclass warrior = getWarriorSubclass();
        if (warrior != null && !SpecializationType.isCompatible(baseClass, warrior)) {
            this.selectedWarriorSubclass = "";
        }
    }

    public SpecializationType.Subclass getMageSubclass() {
        return SpecializationType.Subclass.byId(this.selectedMageSubclass);
    }

    public SpecializationType.Subclass getWarriorSubclass() {
        return SpecializationType.Subclass.byId(this.selectedWarriorSubclass);
    }

    public SpecializationType.Subclass getActiveMageSubclass() {
        SpecializationType.BaseClass b = getBaseClass();
        if (b == null) {
            return null;
        }
        SpecializationType.Subclass m = getMageSubclass();
        return (m != null && SpecializationType.isCompatible(b, m)) ? m : null;
    }

    public SpecializationType.Subclass getActiveWarriorSubclass() {
        SpecializationType.BaseClass b = getBaseClass();
        if (b == null) {
            return null;
        }
        SpecializationType.Subclass w = getWarriorSubclass();
        return (w != null && SpecializationType.isCompatible(b, w)) ? w : null;
    }

    public boolean isSubclassActive(SpecializationType.Subclass sub) {
        return sub != null && (sub == getActiveMageSubclass() || sub == getActiveWarriorSubclass());
    }

    public SpecializationType.Subclass getSubclass() {
        SpecializationType.Subclass w = getActiveWarriorSubclass();
        return w != null ? w : getActiveMageSubclass();
    }

    public void setSubclass(SpecializationType.Subclass subclass) {
        if (subclass == null) {
            this.selectedMageSubclass = "";
            this.selectedWarriorSubclass = "";
            return;
        }
        SpecializationType.BaseClass base = getBaseClass();
        if (base == null || !SpecializationType.isCompatible(base, subclass)) {
            return;
        }
        if (subclass.isMageGroup()) {
            this.selectedMageSubclass = subclass.id();
        } else {
            this.selectedWarriorSubclass = subclass.id();
        }
        this.subclassRanks.putIfAbsent(subclass, 0);
    }

    public void toggleSubclass(SpecializationType.Subclass subclass) {
        if (subclass == null) return;
        SpecializationType.BaseClass base = getBaseClass();
        if (base == null || !SpecializationType.isCompatible(base, subclass)) {
            return;
        }
        if (subclass.isMageGroup()) {
            if (subclass.id().equals(this.selectedMageSubclass)) {
                this.selectedMageSubclass = "";
            } else {
                this.selectedMageSubclass = subclass.id();
                this.subclassRanks.putIfAbsent(subclass, 0);
            }
        } else {
            if (subclass.id().equals(this.selectedWarriorSubclass)) {
                this.selectedWarriorSubclass = "";
            } else {
                this.selectedWarriorSubclass = subclass.id();
                this.subclassRanks.putIfAbsent(subclass, 0);
            }
        }
    }

    public int getBaseClassRank() {
        SpecializationType.BaseClass b = getBaseClass();
        return b != null ? getBaseClassRank(b) : 0;
    }

    public int getBaseClassRank(SpecializationType.BaseClass baseClass) {
        if (baseClass == null) return 0;
        return Math.max(0, Math.min(baseClass.maxRank(), baseClassRanks.getOrDefault(baseClass, 0)));
    }

    public void setBaseClassRank(int rank) {
        setBaseClassRank(getBaseClass(), rank);
    }

    public void setBaseClassRank(SpecializationType.BaseClass baseClass, int rank) {
        if (baseClass == null) return;
        baseClassRanks.put(baseClass, Math.max(0, Math.min(baseClass.maxRank(), rank)));
    }

    public int getSubclassRank() {
        SpecializationType.Subclass s = getSubclass();
        return s != null ? getSubclassRank(s) : 0;
    }

    public int getSubclassRank(SpecializationType.Subclass subclass) {
        if (subclass == null) return 0;
        return Math.max(0, Math.min(subclass.maxRank(), subclassRanks.getOrDefault(subclass, 0)));
    }

    public void setSubclassRank(int rank) {
        setSubclassRank(getSubclass(), rank);
    }

    public void setSubclassRank(SpecializationType.Subclass subclass, int rank) {
        if (subclass == null) return;
        subclassRanks.put(subclass, Math.max(0, Math.min(subclass.maxRank(), rank)));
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
        if (index < 0 || index >= extraBag.size()) {
            return ItemStack.EMPTY;
        }
        return extraBag.get(index);
    }

    public void setExtraBagStack(int index, ItemStack stack) {
        if (index < 0 || index >= extraBag.size()) {
            return;
        }
        extraBag.set(index, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    public NonNullList<ItemStack> getExtraBag() {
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
        SpecializationType.applyAttributes(player, this);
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
        SpecializationType.BaseClass base = getBaseClass();
        if (base == SpecializationType.BaseClass.MAGE) {
            return true;
        }
        if (base != null && base.isHybridMulticlass()) {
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
        if (!selectedBaseClass.isEmpty()) {
            root.putString(TAG_BASE_CLASS, selectedBaseClass);
        }
        if (!selectedMageSubclass.isEmpty()) {
            root.putString(TAG_MAGE_SUBCLASS, selectedMageSubclass);
        }
        if (!selectedWarriorSubclass.isEmpty()) {
            root.putString(TAG_WARRIOR_SUBCLASS, selectedWarriorSubclass);
        }
        CompoundTag baseRanksTag = new CompoundTag();
        for (Map.Entry<SpecializationType.BaseClass, Integer> e : baseClassRanks.entrySet()) {
            baseRanksTag.putInt(e.getKey().id(), e.getValue());
        }
        root.put(TAG_BASE_CLASS_RANKS, baseRanksTag);
        CompoundTag subRanksTag = new CompoundTag();
        for (Map.Entry<SpecializationType.Subclass, Integer> e : subclassRanks.entrySet()) {
            subRanksTag.putInt(e.getKey().id(), e.getValue());
        }
        root.put(TAG_SUBCLASS_RANKS, subRanksTag);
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
            for (int i = 0; i < extraBag.size(); i++) {
                ItemStack stack = extraBag.get(i);
                if (!stack.isEmpty()) {
                    CompoundTag entry = new CompoundTag();
                    entry.putByte("Slot", (byte) i);
                    Tag itemTag = stack.save(provider);
                    if (itemTag instanceof CompoundTag compound) {
                        entry.put("Item", compound);
                        bagList.add(entry);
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
        selectedBaseClass = root.getString(TAG_BASE_CLASS);
        selectedMageSubclass = root.getString(TAG_MAGE_SUBCLASS);
        selectedWarriorSubclass = root.getString(TAG_WARRIOR_SUBCLASS);
        baseClassRanks.clear();
        subclassRanks.clear();
        if (root.contains(TAG_BASE_CLASS_RANKS, Tag.TAG_COMPOUND)) {
            CompoundTag brTag = root.getCompound(TAG_BASE_CLASS_RANKS);
            for (SpecializationType.BaseClass b : SpecializationType.BaseClass.values()) {
                if (brTag.contains(b.id())) {
                    baseClassRanks.put(b, Math.max(0, Math.min(b.maxRank(), brTag.getInt(b.id()))));
                }
            }
        }
        if (root.contains(TAG_SUBCLASS_RANKS, Tag.TAG_COMPOUND)) {
            CompoundTag srTag = root.getCompound(TAG_SUBCLASS_RANKS);
            for (SpecializationType.Subclass s : SpecializationType.Subclass.values()) {
                if (srTag.contains(s.id())) {
                    subclassRanks.put(s, Math.max(0, Math.min(s.maxRank(), srTag.getInt(s.id()))));
                }
            }
        }
        // Legacy migration
        String legacySub = root.getString(TAG_SUBCLASS);
        if (!legacySub.isEmpty() && selectedMageSubclass.isEmpty() && selectedWarriorSubclass.isEmpty()) {
            SpecializationType.Subclass subObj = SpecializationType.Subclass.byId(legacySub);
            if (subObj != null) {
                if (subObj.isMageGroup()) selectedMageSubclass = subObj.id();
                else selectedWarriorSubclass = subObj.id();
            }
        }
        if (root.contains(TAG_BASE_CLASS_RANK) && getBaseClass() != null && !baseClassRanks.containsKey(getBaseClass())) {
            baseClassRanks.put(getBaseClass(), Math.max(1, Math.min(getBaseClass().maxRank(), root.getInt(TAG_BASE_CLASS_RANK))));
        }
        if (root.contains(TAG_SUBCLASS_RANK) && getSubclass() != null && !subclassRanks.containsKey(getSubclass())) {
            SpecializationType.Subclass sub = getSubclass();
            subclassRanks.put(sub, Math.max(1, Math.min(sub.maxRank(), root.getInt(TAG_SUBCLASS_RANK))));
        }
        if (getBaseClass() == null) {
            selectedMageSubclass = "";
            selectedWarriorSubclass = "";
        }
        multiclassEnderstep = root.getBoolean(TAG_MULTICLASS_ENDERSTEP);

        for (int i = 0; i < extraBag.size(); i++) {
            extraBag.set(i, ItemStack.EMPTY);
        }
        if (provider != null && root.contains(TAG_EXTRA_BAG, Tag.TAG_LIST)) {
            ListTag bagList = root.getList(TAG_EXTRA_BAG, Tag.TAG_COMPOUND);
            for (int i = 0; i < bagList.size(); i++) {
                CompoundTag entry = bagList.getCompound(i);
                int slot = entry.getByte("Slot") & 255;
                if (slot >= 0 && slot < extraBag.size() && entry.contains("Item", Tag.TAG_COMPOUND)) {
                    extraBag.set(slot, ItemStack.parseOptional(provider, entry.getCompound("Item")));
                }
            }
        }
    }
}
