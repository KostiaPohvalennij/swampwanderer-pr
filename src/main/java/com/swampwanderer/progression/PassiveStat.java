package com.swampwanderer.progression;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * Passive character attributes configurable via Dev Menu and upgradable with Passive Points.
 */
public enum PassiveStat {
    HEALTH(
        "health",
        ResourceLocation.withDefaultNamespace("generic.max_health"),
        1.0,
        0.5,
        0.5,
        20.0,
        10,
        0xFFE05A5A
    ),
    STAMINA(
        "stamina",
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"),
        1.5,
        0.5,
        0.5,
        20.0,
        10,
        0xFF56C271
    ),
    MANA(
        "mana",
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"),
        25.0,
        5.0,
        5.0,
        200.0,
        10,
        0xFF4CA8FF
    ),
    SPELL_SLOTS(
        "spell_slots",
        null,
        1.0,
        1.0,
        1.0,
        2.0,
        10,
        0xFFB07CE8
    ),
    CRIT_CHANCE(
        "crit_chance",
        null,
        1.0,
        0.5,
        0.5,
        5.0,
        10,
        0xFFFFB347
    ),
    CARRY_CAPACITY(
        "carry_capacity",
        null,
        3.0,
        1.0,
        1.0,
        9.0,
        9,
        0xFFD4A754
    );

    /**
     * Cleanup list for attribute modifiers from stats removed in earlier versions.
     */
    public static final List<ResourceLocation> LEGACY_REMOVED_ATTRIBUTES_AND_MODIFIERS = List.of(
        ResourceLocation.withDefaultNamespace("generic.attack_damage"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "prog_strength"),
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "prog_spell_power")
    );

    private final String id;
    private final ResourceLocation attributeId;
    private final double defaultPerLevel;
    private final double stepAmount;
    private final double minPerLevel;
    private final double maxPerLevel;
    private final int defaultMaxLevel;
    private final int accentColor;

    PassiveStat(
        String id,
        ResourceLocation attributeId,
        double defaultPerLevel,
        double stepAmount,
        double minPerLevel,
        double maxPerLevel,
        int defaultMaxLevel,
        int accentColor
    ) {
        this.id = id;
        this.attributeId = attributeId;
        this.defaultPerLevel = defaultPerLevel;
        this.stepAmount = stepAmount;
        this.minPerLevel = minPerLevel;
        this.maxPerLevel = maxPerLevel;
        this.defaultMaxLevel = defaultMaxLevel;
        this.accentColor = accentColor;
    }

    public String id() {
        return id;
    }

    public ResourceLocation attributeId() {
        return attributeId;
    }

    public double defaultPerLevel() {
        return defaultPerLevel;
    }

    public double stepAmount() {
        return stepAmount;
    }

    public double minPerLevel() {
        return minPerLevel;
    }

    public double maxPerLevel() {
        return maxPerLevel;
    }

    public int defaultMaxLevel() {
        return defaultMaxLevel;
    }

    public int accentColor() {
        return accentColor;
    }

    public AttributeModifier.Operation operation() {
        return AttributeModifier.Operation.ADD_VALUE;
    }

    public String titleKey() {
        return "stat.swampwanderer." + id;
    }

    public String descKey() {
        return "stat.swampwanderer." + id + ".desc";
    }

    public ResourceLocation modifierId() {
        return ResourceLocation.fromNamespaceAndPath("swampwanderer", "prog_" + id);
    }

    public Optional<Holder.Reference<Attribute>> resolveAttribute() {
        if (attributeId == null) {
            return Optional.empty();
        }
        return BuiltInRegistries.ATTRIBUTE.getHolder(attributeId);
    }

    /**
     * Progressive per-step multiplier: early ranks grant 1x, mid ranks 1.25x,
     * and late ranks scale up so a 10-rank column matches the old 20-rank total bonus (20x base).
     */
    public static double stepMultiplier(int stepRank, int maxLevel) {
        if (stepRank <= 0 || maxLevel <= 0) {
            return 0.0;
        }
        int clampedStep = Math.min(stepRank, maxLevel);
        if (maxLevel <= 3) {
            return 1.0;
        }
        if (maxLevel == 10) {
            if (clampedStep <= 3) {
                return 1.0;
            }
            if (clampedStep <= 7) {
                return 1.25;
            }
            if (clampedStep == 8) {
                return 3.0;
            }
            if (clampedStep == 9) {
                return 4.0;
            }
            return 5.0;
        }
        int firstCount = Math.max(1, Math.round(maxLevel * 0.3f));
        int midCount = Math.max(1, Math.min(maxLevel - firstCount - 1, Math.round(maxLevel * 0.4f)));
        int lastCount = Math.max(1, maxLevel - firstCount - midCount);
        if (clampedStep <= firstCount) {
            return 1.0;
        }
        if (clampedStep <= firstCount + midCount) {
            return 1.25;
        }
        double remainingTotal = Math.max(1.5 * lastCount, 2.0 * maxLevel - firstCount - midCount * 1.25);
        if (lastCount == 1) {
            return remainingTotal;
        }
        int lastIndex = clampedStep - firstCount - midCount - 1;
        double mean = remainingTotal / lastCount;
        double delta = 1.0;
        if (mean - (lastCount - 1) * 0.5 * delta < 1.5) {
            delta = Math.max(0.25, (mean - 1.5) / ((lastCount - 1) * 0.5));
        }
        return mean + (lastIndex - (lastCount - 1) * 0.5) * delta;
    }

    public boolean isLinear() {
        return this == SPELL_SLOTS || this == CRIT_CHANCE || this == CARRY_CAPACITY;
    }

    public static double stepMultiplier(PassiveStat stat, int stepRank, int maxLevel) {
        if (stat != null && stat.isLinear()) {
            return (stepRank > 0 && maxLevel > 0) ? 1.0 : 0.0;
        }
        return stepMultiplier(stepRank, maxLevel);
    }

    public static double stepBonus(PassiveStat stat, double basePerLevel, int stepRank, int maxLevel) {
        return basePerLevel * stepMultiplier(stat, stepRank, maxLevel);
    }

    public static double cumulativeBonus(PassiveStat stat, double basePerLevel, int rank, int maxLevel) {
        if (stat != null && stat.isLinear()) {
            int clampedRank = Math.max(0, Math.min(rank, maxLevel));
            return Math.round(clampedRank * basePerLevel * 10000.0) / 10000.0;
        }
        return cumulativeBonus(basePerLevel, rank, maxLevel);
    }

    public static double stepBonus(double basePerLevel, int stepRank, int maxLevel) {
        return basePerLevel * stepMultiplier(stepRank, maxLevel);
    }

    public static double cumulativeBonus(double basePerLevel, int rank, int maxLevel) {
        int clampedRank = Math.max(0, Math.min(rank, maxLevel));
        double total = 0.0;
        for (int r = 1; r <= clampedRank; r++) {
            total += stepBonus(basePerLevel, r, maxLevel);
        }
        return Math.round(total * 10000.0) / 10000.0;
    }

    public static String formatAmount(double amount) {
        if (Math.abs(amount - Math.rint(amount)) < 1e-4) {
            return "+" + Math.round(amount);
        }
        double rounded = Math.round(amount * 1000.0) / 1000.0;
        String raw = String.format(Locale.ROOT, "%.3f", rounded)
            .replaceAll("0+$", "")
            .replaceAll("\\.$", "");
        return "+" + raw;
    }

    public static String formatMultiplier(double multiplier) {
        if (Math.abs(multiplier - Math.rint(multiplier)) < 1e-4) {
            return "x" + Math.round(multiplier);
        }
        double rounded = Math.round(multiplier * 100.0) / 100.0;
        String raw = String.format(Locale.ROOT, "%.2f", rounded)
            .replaceAll("0+$", "")
            .replaceAll("\\.$", "");
        return "x" + raw;
    }

    public static PassiveStat byId(String id) {
        for (PassiveStat stat : values()) {
            if (stat.id.equals(id)) {
                return stat;
            }
        }
        return null;
    }
}
