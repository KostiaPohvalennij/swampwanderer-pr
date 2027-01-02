package com.swampwanderer.classes;

import java.util.Locale;

/**
 * Side-slot subclasses: 4 Warrior subclasses and 4 Mage subclasses (Lv 20+).
 */
public enum SubclassType {
    ASSASSIN("assassin", "Асасин", true),
    BERSERK("berserk", "Берсерк", true),
    TANK("tank", "Танк", true),
    MONK("monk", "Монах", true),
    ELEMENTAL_MAGE("elemental_mage", "Маг стихій", false),
    HEALER("healer", "Хілер", false),
    ALCHEMIST("alchemist", "Алхімік", false),
    RUNE_MAGE("rune_mage", "Рунний маг", false);

    private final String id;
    private final String displayName;
    private final boolean warriorGroup;

    SubclassType(String id, String displayName, boolean warriorGroup) {
        this.id = id;
        this.displayName = displayName;
        this.warriorGroup = warriorGroup;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isWarriorGroup() {
        return warriorGroup;
    }

    public boolean isMageGroup() {
        return !warriorGroup;
    }

    public int requiredLevel() {
        return ClassConfigManager.get().subclassUnlockLevel;
    }

    public String titleKey() {
        return "subclass.swampwanderer." + id;
    }

    public static SubclassType byId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (SubclassType value : values()) {
            if (value.id.equals(norm)) {
                return value;
            }
        }
        return null;
    }
}
