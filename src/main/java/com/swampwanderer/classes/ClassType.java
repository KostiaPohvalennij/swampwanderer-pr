package com.swampwanderer.classes;

import java.util.Locale;

/**
 * Center slot class selection: pure base classes (Lv 10+) and multiclasses (Lv 20+).
 */
public enum ClassType {
    WARRIOR("warrior", "Воїн", false),
    MAGE("mage", "Маг", false),
    DUELIST("duelist", "Дуелянт", true),
    BATTLE_MAGE("battle_mage", "Бойовий маг", true);

    private final String id;
    private final String displayName;
    private final boolean multiclass;

    ClassType(String id, String displayName, boolean multiclass) {
        this.id = id;
        this.displayName = displayName;
        this.multiclass = multiclass;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isMulticlass() {
        return multiclass;
    }

    public int requiredLevel() {
        ClassConfig cfg = ClassConfigManager.get();
        return multiclass ? cfg.multiclassUnlockLevel : cfg.baseUnlockLevel;
    }

    public boolean allowsWarriorSlot() {
        return this == WARRIOR || this == DUELIST || this == BATTLE_MAGE;
    }

    public boolean allowsMageSlot() {
        return this == MAGE || this == DUELIST || this == BATTLE_MAGE;
    }

    public String titleKey() {
        return "class.swampwanderer." + id;
    }

    public static ClassType byId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String norm = id.trim().toLowerCase(Locale.ROOT);
        for (ClassType value : values()) {
            if (value.id.equals(norm)) {
                return value;
            }
        }
        return null;
    }
}
