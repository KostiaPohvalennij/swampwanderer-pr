package com.swampwanderer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.swampwanderer.classes.ClassConfig;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.combat.CombatCoreConfig;
import com.swampwanderer.combat.PostureCombatSystem;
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

    @Test
    void sekiroPostureFavorsParryAndStunsOverBasicHits() {
        CombatCoreConfig cfg = new CombatCoreConfig();
        float bossMaxPosture = 200.0f;

        // Hierarchy: weapon hit < normal block < unarmed/gauntlet < perfect parry (~1/3 bar)
        double weaponHitFill = Math.min(30.0 * cfg.meleePostureFactor, bossMaxPosture * cfg.meleeMaxPostureRatioPerHit);
        double normalBlockFill = Math.max(cfg.normalBlockMinPostureDamage, bossMaxPosture * cfg.normalBlockPostureRatio);
        double unarmedFill = Math.max(cfg.unarmedMinPostureDamage, bossMaxPosture * cfg.unarmedPostureRatio);
        double perfectParryFill = Math.max(cfg.parryMinPostureDamage, bossMaxPosture * cfg.parryPostureRatio);

        // Freshly deserialized legacy config (missing configVersion) must have version < CURRENT so migration runs
        assertTrue(cfg.configVersion < CombatCoreConfig.CURRENT_CONFIG_VERSION);
        assertTrue(weaponHitFill < normalBlockFill);
        assertTrue(weaponHitFill <= bossMaxPosture * 0.05);
        assertTrue(normalBlockFill < unarmedFill);
        assertTrue(unarmedFill < perfectParryFill);
        // Unarmed brawl must NOT stunlock in 2 hits even on minimum-posture mobs (needs >= 10 hits)
        double mobUnarmedFill = Math.max(cfg.unarmedMinPostureDamage, cfg.minMaxPosture * cfg.unarmedPostureRatio);
        assertTrue(mobUnarmedFill * 8.0 < cfg.minMaxPosture);
        // Three perfect parries fill >= 100% of the bar
        assertTrue(perfectParryFill * 3.0 >= bossMaxPosture);

        // SHORT weapon micro-stuns do not inflate posture; only medium/heavy stuns do
        float shortStun = PostureCombatSystem.computeStunPostureDamage(bossMaxPosture, PostureCombatSystem.STUN_SEVERITY_SHORT, cfg);
        float medStun = PostureCombatSystem.computeStunPostureDamage(bossMaxPosture, PostureCombatSystem.STUN_SEVERITY_MEDIUM, cfg);
        float heavyStun = PostureCombatSystem.computeStunPostureDamage(bossMaxPosture, PostureCombatSystem.STUN_SEVERITY_HEAVY, cfg);
        assertEquals(0.0f, shortStun, 1e-6f);
        assertTrue(medStun >= cfg.stunMinPostureDamage);
        assertTrue(heavyStun > medStun);
    }

    @Test
    void quenShockwaveTriggersOnlyAfterThreeSeconds() {
        assertFalse(com.swampwanderer.progression.ProgressionEvents.shouldTriggerQuenShockwave(0L));
        assertFalse(com.swampwanderer.progression.ProgressionEvents.shouldTriggerQuenShockwave(59L));
        assertTrue(com.swampwanderer.progression.ProgressionEvents.shouldTriggerQuenShockwave(60L));
        assertTrue(com.swampwanderer.progression.ProgressionEvents.shouldTriggerQuenShockwave(120L));
    }

    @Test
    void passiveRuleClampsNonFiniteValues() {
        com.swampwanderer.progression.PassiveStat stat = com.swampwanderer.progression.PassiveStat.HEALTH;
        var nanRule = new com.swampwanderer.progression.ProgressionConfig.PassiveRule(
            true, Double.NaN, 50, 2, java.util.List.of(Double.NaN, Double.POSITIVE_INFINITY, -5.0, 2.5)
        ).clamped(stat);
        assertTrue(Double.isFinite(nanRule.perLevel()));
        assertEquals(stat.defaultPerLevel(), nanRule.perLevel(), 1e-6);
        assertEquals(0.0, nanRule.levelValues().get(0), 1e-6);
        assertEquals(0.0, nanRule.levelValues().get(1), 1e-6);
        assertEquals(0.0, nanRule.levelValues().get(2), 1e-6);
        assertEquals(2.5, nanRule.levelValues().get(3), 1e-6);

        var infLayout = new com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout(
            Float.NaN, Float.NEGATIVE_INFINITY, java.util.List.of()
        );
        assertEquals(0.0f, infLayout.x(), 1e-6f);
        assertEquals(0.0f, infLayout.y(), 1e-6f);
    }

    @Test
    void playerProgressionXpAndSkillPointsResistOverflow() {
        var data = new com.swampwanderer.progression.PlayerProgressionData();
        data.setSkillPoints(Integer.MAX_VALUE - 2);
        data.addSkillPoints(100);
        assertEquals(Integer.MAX_VALUE, data.getSkillPoints());

        data.setRpgLevel(1);
        data.setRpgXp(Integer.MAX_VALUE - 10);
        int gained = data.addRpgXp(1000);
        assertTrue(gained >= 0);
        assertTrue(data.getRpgXp() >= 0);
    }

    @Test
    void reforgeModifierCategoryFilterSeparatesWeaponAndArmor() {
        var armorMod = com.swampwanderer.reforge.ReforgeModifier.byId("titanic");
        var weaponMod = com.swampwanderer.reforge.ReforgeModifier.byId("cataclysmic");
        assertNotNull(armorMod);
        assertNotNull(weaponMod);
        assertTrue(armorMod.supports(com.swampwanderer.reforge.ReforgeModifier.TargetCategory.ARMOR));
        assertFalse(armorMod.supports(com.swampwanderer.reforge.ReforgeModifier.TargetCategory.WEAPON_OR_TOMB));
        assertTrue(weaponMod.supports(com.swampwanderer.reforge.ReforgeModifier.TargetCategory.WEAPON_OR_TOMB));
        assertFalse(weaponMod.supports(com.swampwanderer.reforge.ReforgeModifier.TargetCategory.ARMOR));
    }

    @Test
    void lichVampirismMissPenaltyMatchesProgressiveRiskTable() {
        // Max HP = 40, current HP = 40
        assertEquals(34.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(40.0f, 40.0f, 0), 1e-4f); // -15% (-6)
        assertEquals(28.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(40.0f, 40.0f, 1), 1e-4f); // -30% (-12)
        assertEquals(20.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(40.0f, 40.0f, 2), 1e-4f); // -50% (-20)
        assertEquals(10.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(40.0f, 40.0f, 3), 1e-4f); // -75% (-30)
        assertEquals(1.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(40.0f, 40.0f, 4), 1e-4f);  // 50% tier -> 1 HP
        // Never kills below 1 HP even if current HP was already low
        assertEquals(1.0f, com.swampwanderer.combat.LichVampirismSystem.computeMissRemainingHp(5.0f, 40.0f, 2), 1e-4f);
    }

    @Test
    void estusFlaskTiersHaveExpectedHealAndCooldown() {
        assertEquals(3, com.swampwanderer.item.EstusFlaskItem.MAX_CHARGES);
        assertEquals(2400, com.swampwanderer.item.EstusFlaskItem.RECHARGE_COOLDOWN_TICKS);
        assertEquals(15, com.swampwanderer.item.EstusFlaskItem.Tier.T1.healPercent());
        assertEquals(24, com.swampwanderer.item.EstusFlaskItem.Tier.T2.healPercent());
        assertEquals(33, com.swampwanderer.item.EstusFlaskItem.Tier.T3.healPercent());
    }

    @Test
    void dodgeIFramesGrantOnlyFirstFewTicksAndBlockSpamUntilRecovery() {
        var st = new com.swampwanderer.combat.DodgeIFrameTracker.DodgeState();
        // First dodge at tick 100 grants 3 ticks of i-frames (ticks 100, 101, 102)
        assertTrue(com.swampwanderer.combat.DodgeIFrameTracker.recordDodge(st, 100L, 3, 30));
        assertTrue(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 100L));
        assertTrue(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 102L));
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 103L));

        // Spam roll at tick 112 (< 30 ticks recovery) gets 0 i-frames and resets timer
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.recordDodge(st, 112L, 3, 30));
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 112L));

        // Another spam roll at tick 135 (23 ticks after 112, still < 30!) still gets 0 i-frames
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.recordDodge(st, 135L, 3, 30));
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 135L));

        // After 30 ticks with NO dodges (tick 165), i-frames recharge cleanly
        assertTrue(com.swampwanderer.combat.DodgeIFrameTracker.recordDodge(st, 165L, 3, 30));
        assertTrue(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 165L));
        assertFalse(com.swampwanderer.combat.DodgeIFrameTracker.isInvulnerable(st, 168L));
    }

    @Test
    void realmWaygateMapsOverworldToHubAtOneToEightScale() {
        var pos1 = com.swampwanderer.block.RealmWaygateBlockEntity.toRealmHubPos(new net.minecraft.core.BlockPos(800, 72, -160));
        assertEquals(100, pos1.getX());
        assertEquals(64, pos1.getY());
        assertEquals(-20, pos1.getZ());

        var posNeg = com.swampwanderer.block.RealmWaygateBlockEntity.toRealmHubPos(new net.minecraft.core.BlockPos(-1, 100, -9));
        assertEquals(-1, posNeg.getX());
        assertEquals(64, posNeg.getY());
        assertEquals(-2, posNeg.getZ());
    }

    @Test
    void mageQuenClassGateAndCooldownMath() {
        var data = new com.swampwanderer.classes.PlayerClassData();
        assertFalse(com.swampwanderer.combat.MageQuenSystem.canUseMageQuen(data, false));
        assertTrue(com.swampwanderer.combat.MageQuenSystem.canUseMageQuen(data, true));

        data.setCenterClass(com.swampwanderer.classes.ClassType.WARRIOR);
        assertFalse(com.swampwanderer.combat.MageQuenSystem.canUseMageQuen(data, false));

        data.setCenterClass(com.swampwanderer.classes.ClassType.MAGE);
        assertTrue(com.swampwanderer.combat.MageQuenSystem.canUseMageQuen(data, false));

        data.setCenterClass(com.swampwanderer.classes.ClassType.BATTLE_MAGE);
        assertTrue(com.swampwanderer.combat.MageQuenSystem.canUseMageQuen(data, false));

        assertEquals(200L, com.swampwanderer.combat.MageQuenSystem.COOLDOWN_TICKS);
        assertEquals(400, com.swampwanderer.combat.MageQuenSystem.DURATION_TICKS);
        assertEquals(150.0f, com.swampwanderer.combat.MageQuenSystem.computeManaCost(300.0f), 1.0e-4f);
        assertEquals(120L, com.swampwanderer.combat.MageQuenSystem.remainingCooldownTicks(240L, 120L));
        assertEquals(0L, com.swampwanderer.combat.MageQuenSystem.remainingCooldownTicks(240L, 300L));
    }
}
