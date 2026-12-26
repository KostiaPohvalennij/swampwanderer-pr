package com.swampwanderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.event.ArmorDefenseHandler;
import org.junit.jupiter.api.Test;

class CoreMathAndConfigTest {

    @Test
    void hyperbolicArmorDrUsesSeparatePlayerAndMobConstants() {
        assertEquals(0.0, ArmorDefenseHandler.computeHyperbolicDr(0.0, true), 1e-9);
        assertEquals(0.0, ArmorDefenseHandler.computeHyperbolicDr(-10.0, false), 1e-9);

        // Players: K = 20
        assertEquals(0.50, ArmorDefenseHandler.computeHyperbolicDr(20.0, true), 1e-9);
        assertEquals(16.0 / 36.0, ArmorDefenseHandler.computeHyperbolicDr(16.0, true), 1e-9);

        // Mobs / bosses: K = 50
        assertEquals(16.0 / 66.0, ArmorDefenseHandler.computeHyperbolicDr(16.0, false), 1e-9);
        assertEquals(14.5 / 64.5, ArmorDefenseHandler.computeHyperbolicDr(14.5, false), 1e-9);
        assertEquals(10.0 / 60.0, ArmorDefenseHandler.computeHyperbolicDr(10.0, false), 1e-9);

        // Hard cap 90%
        assertEquals(0.90, ArmorDefenseHandler.computeHyperbolicDr(5000.0, true), 1e-9);
        assertEquals(0.90, ArmorDefenseHandler.computeHyperbolicDr(5000.0, false), 1e-9);
    }

    @Test
    void warriorTankHealerAndMulticlassStatsMatchSpec() {
        ClassConfig cfg = ClassConfig.defaults();

        // Single-class Warrior (ADD_MULTIPLIED_BASE deltas: 0.0 = neutral)
        PlayerClassData warrior = new PlayerClassData();
        warrior.setCenterClass(ClassType.WARRIOR);
        ClassStatCalculator.ComputedClassStats wStats = ClassStatCalculator.compute(warrior, cfg);
        assertEquals(0.20, wStats.maxHealthMult(), 1e-6);
        assertEquals(0.20, wStats.staminaMult(), 1e-6);
        assertEquals(0.10, wStats.meleeDamageMult(), 1e-6);
        assertEquals(-0.20, wStats.spellPowerMult(), 1e-6);

        // Single-class Tank (center WARRIOR + subclass TANK: HP adds +20% Tank + +10% Warrior half = +30%)
        PlayerClassData tank = new PlayerClassData();
        tank.setCenterClass(ClassType.WARRIOR);
        tank.setWarriorSubclass(SubclassType.TANK);
        ClassStatCalculator.ComputedClassStats tStats = ClassStatCalculator.compute(tank, cfg);
        assertEquals(0.30, tStats.maxHealthMult(), 1e-6);
        assertEquals(-0.12, tStats.moveSpeedMult(), 1e-6);
        assertEquals(-0.10, tStats.spellPowerMult(), 1e-6);

        // Single-class Healer (center MAGE + subclass HEALER: Mage half -10% melee + Healer -15% offensive)
        PlayerClassData healer = new PlayerClassData();
        healer.setCenterClass(ClassType.MAGE);
        healer.setMageSubclass(SubclassType.HEALER);
        ClassStatCalculator.ComputedClassStats hStats = ClassStatCalculator.compute(healer, cfg);
        assertEquals(-0.10, hStats.meleeDamageMult(), 1e-6);
        assertEquals(0.85, hStats.outgoingOffensiveDamageMult(), 1e-6);

        // Multiclass suppresses subclass debuffs
        PlayerClassData multi = new PlayerClassData();
        multi.setCenterClass(ClassType.DUELIST);
        multi.setWarriorSubclass(SubclassType.TANK);
        multi.setMageSubclass(SubclassType.ELEMENTAL_MAGE);
        ClassStatCalculator.ComputedClassStats mStats = ClassStatCalculator.compute(multi, cfg);
        assertEquals(0.0, mStats.moveSpeedMult(), 1e-6);
        assertEquals(1.0, mStats.nonAttackSpellPowerMult(), 1e-6);
    }

    @Test
    void classConfigJsonRoundTripPreservesSchemaAndTraits() {
        ClassConfig original = ClassConfig.defaults();
        String json = original.toJson();
        ClassConfig parsed = ClassConfig.fromJson(json);
        assertNotNull(parsed);
        assertEquals(ClassConfig.CURRENT_SCHEMA_VERSION, parsed.schemaVersion);
        assertNotNull(parsed.classTraits);
        assertTrue(parsed.classTraits.containsKey("warrior"));
        assertEquals(original.classTraits.get("warrior").size(), parsed.classTraits.get("warrior").size());
    }
}
