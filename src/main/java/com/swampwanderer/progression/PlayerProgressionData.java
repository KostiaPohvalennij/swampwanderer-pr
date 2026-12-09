package com.swampwanderer.progression;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.INBTSerializable;

/**
 * Persistent player progression data storing separate category points and ranks.
 */
public class PlayerProgressionData implements INBTSerializable<CompoundTag> {
    private static final String TAG_PASSIVES = "Passives";
    private static final String TAG_ACTIVES = "Actives";
    private static final String TAG_PASSIVE_POINTS = "PassivePoints";
    private static final String TAG_ACTIVE_POINTS = "ActivePoints";
    private static final String TAG_LEARNED_MIRROR = "LearnedMirror";
    private static final String TAG_EQUIPPED_MIRROR = "EquippedMirror";
    private static final String TAG_COEXISTING_EQUIPPED = "CoexistingEquipped";

    private int passivePoints = 0;
    private int activePoints = 0;
    private final EnumMap<PassiveStat, Integer> passiveRanks = new EnumMap<>(PassiveStat.class);
    private final Map<ResourceLocation, Integer> activeRanks = new HashMap<>();
    private final Set<ResourceLocation> learnedMirror = new HashSet<>();
    private final Set<ResourceLocation> equippedMirror = new HashSet<>();
    private final Set<ResourceLocation> coexistingEquipped = new HashSet<>();

    public PlayerProgressionData() {
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
    }

    public int getPassivePoints() {
        return passivePoints;
    }

    public void setPassivePoints(int points) {
        this.passivePoints = Math.max(0, points);
    }

    public void addPassivePoints(int delta) {
        setPassivePoints(this.passivePoints + delta);
    }

    public int getActivePoints() {
        return activePoints;
    }

    public void setActivePoints(int points) {
        this.activePoints = Math.max(0, points);
    }

    public void addActivePoints(int delta) {
        setActivePoints(this.activePoints + delta);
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

    public void resetAllRanks() {
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
        activeRanks.clear();
        coexistingEquipped.clear();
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
                double bonus = PassiveStat.cumulativeBonus(rule.perLevel(), rank, rule.maxLevel());
                if (rank > 0 && bonus > 0.0) {
                    instance.addTransientModifier(new AttributeModifier(
                        modifierId,
                        bonus,
                        stat.operation()
                    ));
                }
            });
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        root.putInt(TAG_PASSIVE_POINTS, passivePoints);
        root.putInt(TAG_ACTIVE_POINTS, activePoints);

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
        ListTag coexistList = new ListTag();
        for (ResourceLocation id : coexistingEquipped) {
            coexistList.add(StringTag.valueOf(id.toString()));
        }
        root.put(TAG_COEXISTING_EQUIPPED, coexistList);
        return root;
    }

    public CompoundTag writeSyncTag(Set<ResourceLocation> serverLearned, Set<ResourceLocation> serverEquipped) {
        CompoundTag root = serializeNBT(null);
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
        passivePoints = 0;
        activePoints = 0;
        for (PassiveStat stat : PassiveStat.values()) {
            passiveRanks.put(stat, 0);
        }
        activeRanks.clear();
        learnedMirror.clear();
        equippedMirror.clear();
        coexistingEquipped.clear();

        if (root == null) {
            return;
        }
        passivePoints = Math.max(0, root.getInt(TAG_PASSIVE_POINTS));
        activePoints = Math.max(0, root.getInt(TAG_ACTIVE_POINTS));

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
    }
}
