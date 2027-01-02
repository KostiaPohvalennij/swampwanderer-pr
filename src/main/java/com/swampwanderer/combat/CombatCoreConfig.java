package com.swampwanderer.combat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Config for Phase 2 combat systems: Sekiro Posture/Stagger, Perfect Guard/Parry,
 * Guard Break, Perfect Dodge, Berserk Charged Heavy, Armor Weight, and Class-Gear Affinity.
 * Zero client imports — safe on dedicated server.
 */
public final class CombatCoreConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampWandererCombat");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile CombatCoreConfig INSTANCE;

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("swampwanderer_combat.json");
    }

    public static final int CURRENT_CONFIG_VERSION = 9;
    // Defaults to 0 so legacy JSON files without "configVersion" always trigger migration
    public int configVersion = 0;

    // Posture (#1) — God of War / Sekiro hybrid (long unarmed brawl, no 2-hit stunlock)
    public double mobPosturePerHp = 1.40;
    public double bossPosturePerHp = 1.60;
    public double minMaxPosture = 60.0;
    public double playerMaxPosture = 100.0;
    public int postureDecayDelayTicks = 120;
    public double postureDecayPerSecondRatio = 0.08;
    public int staggerDurationTicks = 60;
    public double riposteDamageMultiplier = 1.85;
    public boolean finishersEnabled = false;
    public double meleePostureFactor = 0.03;
    public double meleeMaxPostureRatioPerHit = 0.035;
    public double twoHandedPostureMultiplier = 1.25;
    public double unarmedPostureRatio = 0.08;
    public double unarmedMinPostureDamage = 5.0;

    // Guard, Perfect Parry & Guard Break (#2, #32)
    public int perfectGuardWindowTicks = 3;
    public double normalBlockPostureRatio = 0.07;
    public double normalBlockMinPostureDamage = 5.0;
    public double parryPostureRatio = 0.34;
    public double parryMinPostureDamage = 20.0;
    public int guardCounterWindowTicks = 30;
    public double guardCounterDamageBonus = 0.35;
    public double guardCounterPostureBonus = 0.85;
    public int guardBreakDurationTicks = 30;
    public double guardBreakVulnerabilityBonus = 0.25;

    // Heavy Stun -> Posture amplification (SHORT weapon micro-stuns do not inflate posture)
    public double stunShortPostureRatio = 0.0;
    public double stunMediumPostureRatio = 0.05;
    public double stunHeavyPostureRatio = 0.10;
    public double stunMinPostureDamage = 3.0;
    public double stunnedIncomingPostureMult = 1.25;

    // Perfect Dodge & Dodge I-Frames (#3)
    public int dodgeBaseIFrameTicks = 3;
    public int dodgeIFrameRecoveryTicks = 20;
    public double perfectDodgeStaminaRefund = 4.0;
    public double perfectDodgeManaRefund = 12.0;
    public int perfectDodgeWindowTicks = 25;
    public double perfectDodgeDamageBonus = 0.15;

    // Berserk Charged Heavy (#33)
    public int berserkHeavyMinChargeTicks = 18;
    public int berserkHeavyMaxChargeTicks = 26;
    public int berserkHeavyCooldownTicks = 100;
    public double berserkHeavyStaminaCost = 4.5;
    public double berserkHeavyDamageMultiplier = 1.75;
    public double berserkHeavyPostureRatio = 0.55;
    public double berserkHeavyMinPostureDamage = 45.0;
    public double berserkHeavyChargeVulnerability = 0.20;
    public double berserkHeavyRange = 3.6;

    // Armor Weight (#34)
    public double lightDodgeStaminaMult = 0.82;
    public int lightExtraDodgeIFrames = 1;
    public double lightPostureStabilityMult = 0.85;
    public double heavyDodgeStaminaMult = 1.18;
    public double heavyBlockStaminaMult = 0.75;
    public double heavyPostureStabilityMult = 1.35;

    // Soft Class-Gear Affinity (#14)
    public double minClassGearAffinity = 0.55;

    // Phase 3: Healing Potions & Alchemist passive (#10)
    public int healingPotionDrinkTicks = 14;
    public double alchemistPotionHealMinShare = 0.25;
    public double alchemistPotionHealMaxShare = 0.70;
    public double alchemistPotionHealRadius = 6.0;

    // Phase 3: Elemental Reaction Framework (#22)
    public int elementAuraDurationTicks = 100;
    public boolean elementalReactionsEnabled = true;

    // Phase 4: Threat / Aggro System (#13)
    public boolean threatEnabled = true;
    public double threatDecayPerSecondRatio = 0.04;
    public double tankThreatMultiplier = 2.5;
    public double assassinThreatMultiplier = 0.55;
    public double healerThreatPerHp = 0.45;
    public double threatSwitchHysteresis = 1.15;
    public double tauntInstantThreatBonus = 250.0;

    // Phase 4: Two-Phase Co-op Downed State (#15)
    public boolean coopDownedEnabled = true;
    public int downedPhase1Ticks = 300;
    public int downedPhase2ExtraTicks = 300;
    public double downedAllySearchRadius = 64.0;
    public int allyReviveHoldTicks = 60;
    public double allyReviveRange = 3.6;
    public double allyReviveHpRatio = 0.30;

    // Phase 4: Healer Starter Passive Highlight (#44)
    public double healerCriticalHpRatio = 0.35;

    // Phase 4: Friendly 1v1 Duel & Global PvP Multiplier (#35)
    public double pvpDamageMultiplier = 0.50;
    public int duelRequestTimeoutTicks = 600;
    public double duelMaxRadius = 48.0;

    public static CombatCoreConfig get() {
        CombatCoreConfig inst = INSTANCE;
        if (inst == null) {
            synchronized (CombatCoreConfig.class) {
                inst = INSTANCE;
                if (inst == null) {
                    inst = loadInternal();
                    INSTANCE = inst;
                }
            }
        }
        return inst;
    }

    public static void reload() {
        synchronized (CombatCoreConfig.class) {
            INSTANCE = loadInternal();
        }
    }

    private static CombatCoreConfig loadInternal() {
        Path path = configPath();
        try {
            if (Files.exists(path)) {
                String json = Files.readString(path, StandardCharsets.UTF_8);
                CombatCoreConfig loaded = GSON.fromJson(json, CombatCoreConfig.class);
                if (loaded != null) {
                    if (loaded.configVersion < CURRENT_CONFIG_VERSION) {
                        CombatCoreConfig def = new CombatCoreConfig();
        def.configVersion = CURRENT_CONFIG_VERSION;
                        loaded.configVersion = CURRENT_CONFIG_VERSION;
                        loaded.mobPosturePerHp = def.mobPosturePerHp;
                        loaded.bossPosturePerHp = def.bossPosturePerHp;
                        loaded.minMaxPosture = def.minMaxPosture;
                        loaded.postureDecayDelayTicks = def.postureDecayDelayTicks;
                        loaded.postureDecayPerSecondRatio = def.postureDecayPerSecondRatio;
                        loaded.staggerDurationTicks = def.staggerDurationTicks;
                        loaded.finishersEnabled = def.finishersEnabled;
                        loaded.meleePostureFactor = def.meleePostureFactor;
                        loaded.meleeMaxPostureRatioPerHit = def.meleeMaxPostureRatioPerHit;
                        loaded.twoHandedPostureMultiplier = def.twoHandedPostureMultiplier;
                        loaded.unarmedPostureRatio = def.unarmedPostureRatio;
                        loaded.unarmedMinPostureDamage = def.unarmedMinPostureDamage;
                        loaded.perfectGuardWindowTicks = def.perfectGuardWindowTicks;
                        loaded.normalBlockPostureRatio = def.normalBlockPostureRatio;
                        loaded.normalBlockMinPostureDamage = def.normalBlockMinPostureDamage;
                        loaded.parryPostureRatio = def.parryPostureRatio;
                        loaded.parryMinPostureDamage = def.parryMinPostureDamage;
                        loaded.guardCounterPostureBonus = def.guardCounterPostureBonus;
                        loaded.stunShortPostureRatio = def.stunShortPostureRatio;
                        loaded.stunMediumPostureRatio = def.stunMediumPostureRatio;
                        loaded.stunHeavyPostureRatio = def.stunHeavyPostureRatio;
                        loaded.stunMinPostureDamage = def.stunMinPostureDamage;
                        loaded.stunnedIncomingPostureMult = def.stunnedIncomingPostureMult;
                        loaded.dodgeBaseIFrameTicks = def.dodgeBaseIFrameTicks;
                        loaded.dodgeIFrameRecoveryTicks = def.dodgeIFrameRecoveryTicks;
                        loaded.lightExtraDodgeIFrames = def.lightExtraDodgeIFrames;
                        try {
                            Files.writeString(path, GSON.toJson(loaded), StandardCharsets.UTF_8);
                        } catch (IOException e) {
                            LOGGER.warn("[CombatCoreConfig] Failed to migrate config {}", path, e);
                        }
                    }
                    return loaded;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[CombatCoreConfig] Failed to load {}, using defaults", path, e);
        }
        CombatCoreConfig def = new CombatCoreConfig();
        def.configVersion = CURRENT_CONFIG_VERSION;
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(def), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[CombatCoreConfig] Failed to save default config to {}", path, e);
        }
        return def;
    }
}
