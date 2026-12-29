package com.swampwanderer.reforge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.RandomSource;

/**
 * Reforge modifier definitions for all classes and universal base pool,
 * obeying the hard balance caps in the specification.
 */
public final class ReforgeModifier {
    public enum TargetCategory {
        WEAPON_OR_TOMB,
        ARMOR
    }

    public static final double ARMOR_HP_CAP_TOTAL = 0.50;
    public static final double ARMOR_ARMOR_CAP_TOTAL = 0.40;
    public static final double ARMOR_HP_CAP_PER_PIECE = 0.12;
    public static final double ARMOR_ARMOR_CAP_PER_PIECE = 0.09;

    private static final Map<String, ReforgeModifier> REGISTRY = new LinkedHashMap<>();

    // --- Universal Base Pool ---
    public static final ReforgeModifier TEMPERED = register(new ReforgeModifier(
        "tempered", "Загартований", TargetCategory.WEAPON_OR_TOMB, false, false,
        0.04, 0.0, 0.03, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier ARCANE = register(new ReforgeModifier(
        "arcane", "Арканний", TargetCategory.WEAPON_OR_TOMB, false, false,
        0.0, 0.0, 0.0, 0.0, 0.05, 0.08, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier STURDY = register(new ReforgeModifier(
        "sturdy", "Стійкий", TargetCategory.ARMOR, false, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.025, 0.02, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier BALANCED = register(new ReforgeModifier(
        "balanced", "Рівноважний", TargetCategory.ARMOR, false, false,
        0.015, 0.0, 0.0, 0.0, 0.015, 0.02, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));

    // --- Assassin ---
    public static final ReforgeModifier SERRATED = register(new ReforgeModifier(
        "serrated", "Рваний", TargetCategory.WEAPON_OR_TOMB, false, true,
        0.03, 0.0, 0.0, 4.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier SHADOWED = register(new ReforgeModifier(
        "shadowed", "Тіньовий", TargetCategory.ARMOR, true, false,
        0.0, 0.0, 0.0, 2.0, 0.0, 0.0, 0.0, 0.01, 0.0, 0.0, 0.012, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier SHADOWED_ADVANCED = register(new ReforgeModifier(
        "shadowed_advanced", "Тіньовий (Просунутий)", TargetCategory.ARMOR, true, false,
        0.0, 0.0, 0.0, 3.0, 0.0, 0.0, 0.0, 0.015, 0.0, 0.012, 0.018, 0.0, 0.0, 0.0, 0.0, 0.0
    ));

    // --- Berserk ---
    public static final ReforgeModifier FIERCE = register(new ReforgeModifier(
        "fierce", "Лютий", TargetCategory.ARMOR, false, false,
        0.025, 0.0, 0.015, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.016, 0.018, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier BLOODTHIRSTY = register(new ReforgeModifier(
        "bloodthirsty", "Кривавий", TargetCategory.WEAPON_OR_TOMB, true, false,
        0.06, 0.0, 0.0, 3.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));

    // --- Tank ---
    public static final ReforgeModifier TITANIC = register(new ReforgeModifier(
        "titanic", "Титановий", TargetCategory.ARMOR, false, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.015, 0.048, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier BASTION = register(new ReforgeModifier(
        "bastion", "Бастіон", TargetCategory.ARMOR, true, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.015, 0.040, 0.030, 0.0, 0.0, 0.0, 0.0, 0.0
    ));

    // --- Elemental Mage ---
    public static final ReforgeModifier WISE = register(new ReforgeModifier(
        "wise", "Мудрий", TargetCategory.ARMOR, false, false,
        0.0, 0.0, 0.0, 0.0, 0.02, 0.07, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier CATACLYSMIC = register(new ReforgeModifier(
        "cataclysmic", "Катаклізмічний", TargetCategory.WEAPON_OR_TOMB, true, false,
        0.0, 0.0, 0.0, 3.5, 0.08, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));

    // --- Healer ---
    public static final ReforgeModifier QUICKENED = register(new ReforgeModifier(
        "quickened", "Стрімкий", TargetCategory.WEAPON_OR_TOMB, false, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.04, 0.04
    ));
    public static final ReforgeModifier BLESSED = register(new ReforgeModifier(
        "blessed", "Благословенний", TargetCategory.ARMOR, true, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.03, 0.0, 0.0, 0.0, 0.014, 0.015, 0.0, 0.045, 0.0, 0.0, 0.0
    ));

    // --- Alchemist ---
    public static final ReforgeModifier BLIGHTED = register(new ReforgeModifier(
        "blighted", "Чумний", TargetCategory.ARMOR, false, false,
        0.02, 0.0, 0.0, 0.0, 0.02, 0.03, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ));
    public static final ReforgeModifier VENOMOUS = register(new ReforgeModifier(
        "venomous", "Токсичний", TargetCategory.WEAPON_OR_TOMB, true, false,
        0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.07, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.04
    ));

    public final String id;
    public final String displayName;
    public final TargetCategory category;
    public final boolean stoneExclusive;
    public final boolean deepWounds;

    public final double attackDamagePct;
    public final double attackDamageFlat;
    public final double attackSpeedPct;
    public final double critChancePct;
    public final double spellPowerPct;
    public final double maxManaPct;
    public final double debuffDamagePct;
    public final double moveSpeedPct;
    public final double knockbackResist;
    public final double maxHpPct;
    public final double armorPct;
    public final double spellResistPct;
    public final double healPowerPct;
    public final double lifestealRatio;
    public final double castTimeReductionPct;
    public final double cooldownReductionPct;

    private ReforgeModifier(
        String id,
        String displayName,
        TargetCategory category,
        boolean stoneExclusive,
        boolean deepWounds,
        double attackDamagePct,
        double attackDamageFlat,
        double attackSpeedPct,
        double critChancePct,
        double spellPowerPct,
        double maxManaPct,
        double debuffDamagePct,
        double moveSpeedPct,
        double knockbackResist,
        double maxHpPct,
        double armorPct,
        double spellResistPct,
        double healPowerPct,
        double lifestealRatio,
        double castTimeReductionPct,
        double cooldownReductionPct
    ) {
        this.id = id;
        this.displayName = displayName;
        this.category = category;
        this.stoneExclusive = stoneExclusive;
        this.deepWounds = deepWounds;
        this.attackDamagePct = attackDamagePct;
        this.attackDamageFlat = attackDamageFlat;
        this.attackSpeedPct = attackSpeedPct;
        this.critChancePct = critChancePct;
        this.spellPowerPct = spellPowerPct;
        this.maxManaPct = maxManaPct;
        this.debuffDamagePct = debuffDamagePct;
        this.moveSpeedPct = moveSpeedPct;
        this.knockbackResist = knockbackResist;
        this.maxHpPct = maxHpPct;
        this.armorPct = armorPct;
        this.spellResistPct = spellResistPct;
        this.healPowerPct = healPowerPct;
        this.lifestealRatio = lifestealRatio;
        this.castTimeReductionPct = castTimeReductionPct;
        this.cooldownReductionPct = cooldownReductionPct;
    }

    private static ReforgeModifier register(ReforgeModifier m) {
        REGISTRY.put(m.id, m);
        return m;
    }

    public boolean supports(TargetCategory targetCat) {
        return targetCat != null && this.category == targetCat;
    }

    public static ReforgeModifier byId(String id) {
        return id == null ? null : REGISTRY.get(id);
    }

    public static ReforgeModifier rollRandom(TargetCategory category, String excludeId, RandomSource rand) {
        List<ReforgeModifier> pool = new ArrayList<>();
        for (ReforgeModifier m : REGISTRY.values()) {
            if (m.category == category && !m.stoneExclusive && !m.id.equals(excludeId)) {
                pool.add(m);
            }
        }
        if (pool.isEmpty()) {
            for (ReforgeModifier m : REGISTRY.values()) {
                if (m.category == category && !m.stoneExclusive) {
                    pool.add(m);
                }
            }
        }
        return pool.get(rand.nextInt(pool.size()));
    }

    public double scaledMaxHpPct(ItemRarity rarity) {
        double v = maxHpPct * rarity.multiplier();
        return category == TargetCategory.ARMOR ? Math.min(ARMOR_HP_CAP_PER_PIECE, v) : v;
    }

    public double scaledArmorPct(ItemRarity rarity) {
        double v = armorPct * rarity.multiplier();
        return category == TargetCategory.ARMOR ? Math.min(ARMOR_ARMOR_CAP_PER_PIECE, v) : v;
    }

    public List<String> describeBonuses(ItemRarity rarity) {
        float m = rarity.multiplier();
        List<String> lines = new ArrayList<>();
        if (attackDamagePct > 0) lines.add(String.format("+%.1f%% Фіз. урону", attackDamagePct * m * 100.0));
        if (attackDamageFlat > 0) lines.add(String.format("+%.1f Урону зброї", attackDamageFlat * m));
        if (attackSpeedPct > 0) lines.add(String.format("+%.1f%% Швидкості атаки", attackSpeedPct * m * 100.0));
        if (critChancePct > 0) lines.add(String.format("+%.1f%% Крит-шансу", critChancePct * m));
        if (spellPowerPct > 0) lines.add(String.format("+%.1f%% Сили заклинань", spellPowerPct * m * 100.0));
        if (maxManaPct > 0) lines.add(String.format("+%.1f%% Макс. мани", maxManaPct * m * 100.0));
        if (castTimeReductionPct > 0) lines.add(String.format("+%.1f%% Швидкості касту", castTimeReductionPct * m * 100.0));
        if (cooldownReductionPct > 0) lines.add(String.format("+%.1f%% CDR", cooldownReductionPct * m * 100.0));
        if (debuffDamagePct > 0) lines.add(String.format("+%.1f%% Урону по дебафах", debuffDamagePct * m * 100.0));
        if (moveSpeedPct > 0) lines.add(String.format("+%.1f%% Швидкості руху", moveSpeedPct * m * 100.0));
        if (knockbackResist > 0) lines.add(String.format("+%.1f%% Опору відкиданню", knockbackResist * m * 100.0));
        double hp = scaledMaxHpPct(rarity);
        if (hp > 0) lines.add(String.format("+%.1f%% Макс. HP", hp * 100.0));
        double arm = scaledArmorPct(rarity);
        if (arm > 0) lines.add(String.format("+%.1f%% Броні", arm * 100.0));
        if (spellResistPct > 0) lines.add(String.format("+%.1f%% Опору магії", spellResistPct * m * 100.0));
        if (healPowerPct > 0) lines.add(String.format("+%.1f%% Сили хілу", healPowerPct * m * 100.0));
        if (lifestealRatio > 0) lines.add(String.format("%.2f%% Вампіризму", lifestealRatio * m * 100.0));
        if (deepWounds) lines.add("Глибокі порізи: до 5 стаків по 3% пробиття броні");
        switch (id) {
            case "shadowed" -> lines.add("Сет 4/4: -15% стам. на dodge, +12% у спину, +15% витрат мани");
            case "shadowed_advanced" -> lines.add("Сет 4/4: -22.5% стам. на dodge, +18% у спину, +15% витрат мани");
            case "bloodthirsty" -> lines.add("Жага бою: до 5 стаків (+2% шв. та урону/стак), -10% опору магії");
            case "bastion" -> lines.add("Перехоплює 6.25% урону союзників у радіусі 5 бл. (пауза <25% HP)");
            case "cataclysmic" -> lines.add("Пасивка: +15% урону закл. по цілях >70% HP, +10% витрат мани");
            case "blessed" -> lines.add("Сет 4/4: лікування скорочує дебафи на цілі на 20%");
            case "venomous" -> lines.add("Пасивка: подовжує накладені отрути й дебафи на +25%");
            default -> {}
        }
        return lines;
    }
}
