package com.swampwanderer.progression;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;

/**
 * Defines the 4 Base Classes (Mage, Warrior, Duelist, Battle Mage),
 * 6 Subclasses (Alchemist, Healer, Elemental Mage, Assassin, Berserk, Tank),
 * compatibility rules (3-of-4 connections), and synergy multipliers.
 */
public final class SpecializationType {
    private SpecializationType() {}

    public static final List<ResourceLocation> ALL_SPEC_MODIFIER_IDS = List.of(
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_max_health"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_attack_damage"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_attack_speed"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_armor"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_knockback_res"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_move_speed"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_max_mana"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_spell_power"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_mana_regen"),
        ResourceLocation.fromNamespaceAndPath("swampwanderer", "spec_cast_time")
    );

    public enum BaseClass {
        MAGE("mage", 0xFF1E9BE8, -48, -4),
        WARRIOR("warrior", 0xFF7A7D86, 48, -4),
        DUELIST("duelist", 0xFF7A1822, 8, -44),
        BATTLE_MAGE("battle_mage", 0xFFE52B2B, -8, 34);

        private final String id;
        private final int ringColor;
        private final int layoutX;
        private final int layoutY;

        BaseClass(String id, int ringColor, int layoutX, int layoutY) {
            this.id = id;
            this.ringColor = ringColor;
            this.layoutX = layoutX;
            this.layoutY = layoutY;
        }

        public String id() { return id; }
        public int ringColor() { return ringColor; }
        public int layoutX() { return layoutX; }
        public int layoutY() { return layoutY; }
        public String titleKey() { return "spec.swampwanderer.base." + id; }
        public String descKey() { return "spec.swampwanderer.base." + id + ".desc"; }

        public static BaseClass byId(String id) {
            if (id == null || id.isEmpty()) return null;
            for (BaseClass c : values()) {
                if (c.id.equals(id)) return c;
            }
            return null;
        }
    }

    public enum Subclass {
        ALCHEMIST("alchemist", true, 0xFFD6D2F8, 0xFF1E9BE8, -128, -40),
        HEALER("healer", true, 0xFF2EC458, 0xFF1E9BE8, -118, 28),
        ELEMENTAL_MAGE("elemental_mage", true, 0xFFFF8524, 0xFF1E9BE8, -72, 86),
        ASSASSIN("assassin", false, 0xFF59120E, 0xFF7A7D86, 106, -86),
        BERSERK("berserk", false, 0xFFF03030, 0xFF7A7D86, 134, -36),
        TANK("tank", false, 0xFF8D9199, 0xFF7A7D86, 140, 26);

        private final String id;
        private final boolean mageGroup;
        private final int fillColor;
        private final int borderColor;
        private final int layoutX;
        private final int layoutY;

        Subclass(String id, boolean mageGroup, int fillColor, int borderColor, int layoutX, int layoutY) {
            this.id = id;
            this.mageGroup = mageGroup;
            this.fillColor = fillColor;
            this.borderColor = borderColor;
            this.layoutX = layoutX;
            this.layoutY = layoutY;
        }

        public String id() { return id; }
        public boolean isMageGroup() { return mageGroup; }
        public int fillColor() { return fillColor; }
        public int borderColor() { return borderColor; }
        public int layoutX() { return layoutX; }
        public int layoutY() { return layoutY; }
        public String titleKey() { return "spec.swampwanderer.sub." + id; }
        public String descKey() { return "spec.swampwanderer.sub." + id + ".desc"; }

        public static Subclass byId(String id) {
            if (id == null || id.isEmpty()) return null;
            for (Subclass s : values()) {
                if (s.id.equals(id)) return s;
            }
            return null;
        }
    }

    /**
     * Each minor subclass can connect to only 3 of the 4 base classes:
     * - Mage group (Alchemist, Healer, Elemental Mage) -> Mage, Battle Mage, Duelist (NOT Warrior)
     * - Warrior group (Assassin, Berserk, Tank) -> Warrior, Duelist, Battle Mage (NOT Mage)
     */
    public static boolean isCompatible(BaseClass base, Subclass sub) {
        if (base == null || sub == null) {
            return true;
        }
        return sub.isMageGroup() ? (base != BaseClass.WARRIOR) : (base != BaseClass.MAGE);
    }

    /**
     * Returns synergy multiplier for the active Base + Subclass pair:
     * - Pure class match (Mage + MageSub / Warrior + WarriorSub): 1.50x
     * - Duelist + WarriorSub: 1.35x | Duelist + MageSub: 1.10x
     * - Battle Mage + MageSub: 1.35x | Battle Mage + WarriorSub: 1.10x
     */
    public static double synergyMultiplier(BaseClass base, Subclass sub) {
        if (base == null || sub == null || !isCompatible(base, sub)) {
            return 1.0;
        }
        return switch (base) {
            case MAGE -> sub.isMageGroup() ? 1.50 : 0.0;
            case WARRIOR -> !sub.isMageGroup() ? 1.50 : 0.0;
            case DUELIST -> sub.isMageGroup() ? 1.10 : 1.35;
            case BATTLE_MAGE -> sub.isMageGroup() ? 1.35 : 1.10;
        };
    }

    public static double getExtraCritChance(BaseClass base, Subclass sub) {
        double mult = synergyMultiplier(base, sub);
        double crit = 0.0;
        if (base == BaseClass.DUELIST) crit += 4.0;
        if (sub == Subclass.ASSASSIN && isCompatible(base, sub)) crit += 6.0 * mult;
        return crit;
    }

    public static float getHealerRegenAmount(BaseClass base, Subclass sub) {
        if (sub != Subclass.HEALER || !isCompatible(base, sub)) {
            return 0.0f;
        }
        double mult = base != null ? synergyMultiplier(base, sub) : 1.0;
        return (float) (0.5 * mult);
    }

    public static void applyAttributes(Player player, BaseClass base, Subclass sub) {
        removeAllModifiers(player);
        if (base == null && sub == null) {
            return;
        }
        double mult = (base != null && sub != null && isCompatible(base, sub)) ? synergyMultiplier(base, sub) : 1.0;
        Subclass validSub = (base == null || isCompatible(base, sub)) ? sub : null;

        double maxHealth = 0.0;
        double atkDmgMult = 0.0;
        double atkSpdMult = 0.0;
        double armor = 0.0;
        double knockbackRes = 0.0;
        double moveSpdMult = 0.0;
        double maxMana = 0.0;
        double spellPower = 0.0;
        double manaRegen = 0.0;
        double castTimeRed = 0.0;

        if (base != null) {
            switch (base) {
                case MAGE -> { maxMana += 60.0; spellPower += 0.10; }
                case WARRIOR -> { maxHealth += 4.0; atkDmgMult += 0.10; }
                case DUELIST -> { atkSpdMult += 0.10; }
                case BATTLE_MAGE -> { maxMana += 30.0; atkDmgMult += 0.05; spellPower += 0.05; }
            }
        }
        if (validSub != null) {
            switch (validSub) {
                case ALCHEMIST -> { manaRegen += 0.20 * mult; maxMana += 20.0 * mult; }
                case HEALER -> { maxHealth += 2.0 * mult; manaRegen += 0.15 * mult; }
                case ELEMENTAL_MAGE -> { spellPower += 0.15 * mult; castTimeRed += 0.10 * mult; }
                case ASSASSIN -> { moveSpdMult += 0.10 * mult; atkSpdMult += 0.08 * mult; }
                case BERSERK -> { atkDmgMult += 0.15 * mult; atkSpdMult += 0.10 * mult; }
                case TANK -> { armor += 4.0 * mult; maxHealth += 6.0 * mult; knockbackRes += 0.20 * mult; }
            }
        }

        applyMod(player, ResourceLocation.withDefaultNamespace("generic.max_health"), "spec_max_health", maxHealth, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_damage"), "spec_attack_damage", atkDmgMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.attack_speed"), "spec_attack_speed", atkSpdMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.armor"), "spec_armor", armor, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.knockback_resistance"), "spec_knockback_res", knockbackRes, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.withDefaultNamespace("generic.movement_speed"), "spec_move_speed", moveSpdMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"), "spec_max_mana", maxMana, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"), "spec_spell_power", spellPower, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"), "spec_mana_regen", manaRegen, AttributeModifier.Operation.ADD_VALUE);
        applyMod(player, ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction"), "spec_cast_time", castTimeRed, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void removeAllModifiers(Player player) {
        List<ResourceLocation> attrs = List.of(
            ResourceLocation.withDefaultNamespace("generic.max_health"),
            ResourceLocation.withDefaultNamespace("generic.attack_damage"),
            ResourceLocation.withDefaultNamespace("generic.attack_speed"),
            ResourceLocation.withDefaultNamespace("generic.armor"),
            ResourceLocation.withDefaultNamespace("generic.knockback_resistance"),
            ResourceLocation.withDefaultNamespace("generic.movement_speed"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cast_time_reduction")
        );
        for (ResourceLocation attrId : attrs) {
            BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
                AttributeInstance inst = player.getAttribute(holder);
                if (inst != null) {
                    for (ResourceLocation modId : ALL_SPEC_MODIFIER_IDS) {
                        inst.removeModifier(modId);
                    }
                }
            });
        }
    }

    private static void applyMod(
        Player player,
        ResourceLocation attrId,
        String modName,
        double value,
        AttributeModifier.Operation op
    ) {
        if (Math.abs(value) < 1.0E-5) {
            return;
        }
        BuiltInRegistries.ATTRIBUTE.getHolder(attrId).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst != null) {
                inst.addTransientModifier(new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("swampwanderer", modName),
                    value,
                    op
                ));
            }
        });
    }

    public static List<String> buildBuffSummaryLines(BaseClass base, Subclass sub) {
        List<String> lines = new ArrayList<>();
        if (base == null && sub == null) {
            return lines;
        }
        double mult = (base != null && sub != null && isCompatible(base, sub)) ? synergyMultiplier(base, sub) : 1.0;
        if (base != null) {
            switch (base) {
                case MAGE -> lines.add("+60 Мана, +10% Сила закл.");
                case WARRIOR -> lines.add("+4 HP, +10% Шкода");
                case DUELIST -> lines.add("+10% Швидк. атаки, +4% Кріт");
                case BATTLE_MAGE -> lines.add("+30 Мана, +5% Шкода/Закл.");
            }
        }
        if (sub != null && (base == null || isCompatible(base, sub))) {
            String mStr = String.format(java.util.Locale.ROOT, "x%.2f", mult);
            switch (sub) {
                case ALCHEMIST -> lines.add("Алхімік (" + mStr + "): +" + Math.round(20 * mult) + " Мана, +" + Math.round(20 * mult) + "% Реген мани");
                case HEALER -> lines.add("Хілер (" + mStr + "): +" + String.format(java.util.Locale.ROOT, "%.1f", 2 * mult) + " HP, реген +" + String.format(java.util.Locale.ROOT, "%.2f", 0.5 * mult) + " HP/4с");
                case ELEMENTAL_MAGE -> lines.add("Елем. маг (" + mStr + "): +" + Math.round(15 * mult) + "% Сила закл., +" + Math.round(10 * mult) + "% Каст");
                case ASSASSIN -> lines.add("Асасин (" + mStr + "): +" + String.format(java.util.Locale.ROOT, "%.1f", 6 * mult) + "% Кріт, +" + Math.round(10 * mult) + "% Швидкість");
                case BERSERK -> lines.add("Берсерк (" + mStr + "): +" + Math.round(15 * mult) + "% Шкода, +" + Math.round(10 * mult) + "% Шв. атаки");
                case TANK -> lines.add("Танк (" + mStr + "): +" + String.format(java.util.Locale.ROOT, "%.1f", 4 * mult) + " Броня, +" + String.format(java.util.Locale.ROOT, "%.1f", 6 * mult) + " HP");
            }
        }
        return lines;
    }
}
