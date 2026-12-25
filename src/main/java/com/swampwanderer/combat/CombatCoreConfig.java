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
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_combat.json");
    private static volatile CombatCoreConfig INSTANCE;

    // Posture (#1)
    public double mobPosturePerHp = 0.85;
    public double bossPosturePerHp = 1.15;
    public double minMaxPosture = 25.0;
    public double playerMaxPosture = 100.0;
    public int postureDecayDelayTicks = 80;
    public double postureDecayPerSecondRatio = 0.12;
    public int staggerDurationTicks = 55;
    public double riposteDamageMultiplier = 1.85;
    public double meleePostureFactor = 1.35;
    public double twoHandedPostureMultiplier = 1.35;

    // Perfect Guard & Guard Break (#2, #32)
    public int perfectGuardWindowTicks = 6;
    public double parryPostureRatio = 0.35;
    public double parryMinPostureDamage = 25.0;
    public int guardCounterWindowTicks = 30;
    public double guardCounterDamageBonus = 0.35;
    public double guardCounterPostureBonus = 0.80;
    public int guardBreakDurationTicks = 30;
    public double guardBreakVulnerabilityBonus = 0.25;

    // Perfect Dodge (#3)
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
    public int lightExtraDodgeIFrames = 3;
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
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                CombatCoreConfig loaded = GSON.fromJson(json, CombatCoreConfig.class);
                if (loaded != null) {
                    return loaded;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[CombatCoreConfig] Failed to load {}, using defaults", CONFIG_PATH, e);
        }
        CombatCoreConfig def = new CombatCoreConfig();
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(def), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[CombatCoreConfig] Failed to save default config to {}", CONFIG_PATH, e);
        }
        return def;
    }
}
