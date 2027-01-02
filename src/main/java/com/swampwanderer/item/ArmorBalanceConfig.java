package com.swampwanderer.item;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Editable JSON config (config/swampwanderer_armor.json) for all class armor stats,
 * durability progression, and 4/4 set bonuses.
 */
public final class ArmorBalanceConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampWandererArmorConfig");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_armor.json");

    private static ArmorBalanceConfig INSTANCE;
    private static int VERSION = 1;

    public static int getVersion() {
        return VERSION;
    }

    public static final class TierStats {
        public int durability;
        public double armor;
        public double toughness;
        public double maxHealth;
        public double magicResist;
        public double moveSpeedPct;
        public double attackSpeedPct;
        public double maxMana;
        public double manaRegenPct;
        public double cdrPct;
        public double poisonWitherReductionPct;
        public double elementalSpellPowerPct;

        public TierStats() {}

        public TierStats(
            int durability, double armor, double toughness, double maxHealth, double magicResist,
            double moveSpeedPct, double attackSpeedPct, double maxMana, double manaRegenPct,
            double cdrPct, double poisonWitherReductionPct
        ) {
            this(durability, armor, toughness, maxHealth, magicResist, moveSpeedPct, attackSpeedPct, maxMana, manaRegenPct, cdrPct, poisonWitherReductionPct, 0.0);
        }

        public TierStats(
            int durability, double armor, double toughness, double maxHealth, double magicResist,
            double moveSpeedPct, double attackSpeedPct, double maxMana, double manaRegenPct,
            double cdrPct, double poisonWitherReductionPct, double elementalSpellPowerPct
        ) {
            this.durability = durability;
            this.armor = armor;
            this.toughness = toughness;
            this.maxHealth = maxHealth;
            this.magicResist = magicResist;
            this.moveSpeedPct = moveSpeedPct;
            this.attackSpeedPct = attackSpeedPct;
            this.maxMana = maxMana;
            this.manaRegenPct = manaRegenPct;
            this.cdrPct = cdrPct;
            this.poisonWitherReductionPct = poisonWitherReductionPct;
            this.elementalSpellPowerPct = elementalSpellPowerPct;
        }
    }

    // Starter Apprentice Mage (4/4 totals)
    public TierStats apprenticeMage = new TierStats(500, 8.0, 0.0, 2.0, 4.0, 0.00, 0.00, 100.0, 0.06, 0.02, 0.00);

    // Mid-game Alchemist (4/4 totals)
    public TierStats alchemistT1 = new TierStats(750,  11.0, 0.0,  5.0,  5.0, 0.00, 0.00, 0.0,   0.00, 0.00, 0.20);
    public TierStats alchemistT2 = new TierStats(1000, 14.0, 2.0,  8.0,  7.0, 0.00, 0.00, 0.0,   0.00, 0.00, 0.35);
    public TierStats alchemistT3 = new TierStats(1250, 17.0, 4.0, 12.0,  9.0, 0.00, 0.00, 0.0,   0.00, 0.00, 0.50);

    // Mid-game Healer (4/4 totals)
    public TierStats healerT1    = new TierStats(750,  12.0, 0.0,  6.0,  6.0, 0.00, 0.00, 100.0, 0.10, 0.04, 0.00);
    public TierStats healerT2    = new TierStats(1000, 15.0, 2.0, 10.0,  9.0, 0.00, 0.00, 160.0, 0.15, 0.08, 0.00);
    public TierStats healerT3    = new TierStats(1250, 18.0, 4.0, 14.0, 12.0, 0.00, 0.00, 220.0, 0.20, 0.12, 0.00);

    // Mid-game Shadow Assassin (4/4 totals)
    public TierStats assassinT1  = new TierStats(750,  14.0, 1.0,  6.0,  4.0, 0.04, 0.08, 0.0,   0.00, 0.00, 0.00);
    public TierStats assassinT2  = new TierStats(1000, 17.0, 3.0, 10.0,  6.0, 0.08, 0.12, 0.0,   0.00, 0.00, 0.00);
    public TierStats assassinT3  = new TierStats(1250, 20.0, 6.0, 14.0,  8.0, 0.12, 0.16, 0.0,   0.00, 0.00, 0.00);

    // Late-game Blight Shroud (4/4 totals)
    public TierStats blightT1    = new TierStats(1500, 22.0,  8.0, 20.0, 10.0, 0.16, 0.20, 0.0, 0.00, 0.00, 0.00);
    public TierStats blightT2    = new TierStats(1750, 25.0, 10.0, 26.0, 12.0, 0.20, 0.24, 0.0, 0.00, 0.00, 0.00);

    // Mid-game Elemental Mages (4/4 totals)
    public TierStats pyromancerT1    = new TierStats(750,  11.0, 0.0,  5.0, 5.0, 0.0, 0.0,  80.0, 0.08, 0.00, 0.0, 0.10);
    public TierStats pyromancerT2    = new TierStats(1000, 14.0, 2.0,  8.0, 7.0, 0.0, 0.0, 140.0, 0.12, 0.00, 0.0, 0.15);
    public TierStats pyromancerT3    = new TierStats(1250, 17.0, 4.0, 12.0, 9.0, 0.0, 0.0, 200.0, 0.16, 0.00, 0.0, 0.20);

    public TierStats electromancerT1 = new TierStats(750,  11.0, 0.0,  5.0, 5.0, 0.0, 0.0, 100.0, 0.12, 0.08, 0.0, 0.10);
    public TierStats electromancerT2 = new TierStats(1000, 14.0, 2.0,  8.0, 7.0, 0.0, 0.0, 160.0, 0.18, 0.12, 0.0, 0.15);
    public TierStats electromancerT3 = new TierStats(1250, 17.0, 4.0, 12.0, 9.0, 0.0, 0.0, 220.0, 0.24, 0.16, 0.0, 0.20);

    public TierStats cryomancerT1    = new TierStats(750,  11.0, 0.0,  5.0, 5.0, 0.0, 0.0, 100.0, 0.10, 0.04, 0.0, 0.10);
    public TierStats cryomancerT2    = new TierStats(1000, 14.0, 2.0,  8.0, 7.0, 0.0, 0.0, 160.0, 0.14, 0.08, 0.0, 0.15);
    public TierStats cryomancerT3    = new TierStats(1250, 17.0, 4.0, 12.0, 9.0, 0.0, 0.0, 220.0, 0.18, 0.12, 0.0, 0.20);

    // Late-game Monk Pilgrim's Attire (4/4 totals)
    public TierStats pilgrimAttire   = new TierStats(1500, 18.0, 4.0, 12.0, 8.0, 0.08, 0.05, 0.0, 0.0, 0.0, 0.0);

    // Reserved for future set bonus tuning (currently disabled for mid-game Alchemist/Healer)

    public static synchronized ArmorBalanceConfig get() {
        if (INSTANCE == null) {
            INSTANCE = loadOrCreate();
        }
        return INSTANCE;
    }

    public static synchronized void reload() {
        INSTANCE = loadOrCreate();
        VERSION++;
    }

    public static synchronized void save() {
        if (INSTANCE == null) {
            INSTANCE = new ArmorBalanceConfig();
        }
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(INSTANCE));
        } catch (IOException e) {
            LOGGER.warn("Failed to save armor balance config at {}", CONFIG_PATH, e);
        }
        VERSION++;
    }

    public static synchronized void resetDefaults() {
        INSTANCE = new ArmorBalanceConfig();
        save();
    }

    private static ArmorBalanceConfig loadOrCreate() {
        ArmorBalanceConfig cfg = new ArmorBalanceConfig();
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH);
                ArmorBalanceConfig loaded = GSON.fromJson(json, ArmorBalanceConfig.class);
                if (loaded != null) {
                    if (loaded.apprenticeMage == null) loaded.apprenticeMage = cfg.apprenticeMage;
                    if (loaded.alchemistT1 == null) loaded.alchemistT1 = cfg.alchemistT1;
                    if (loaded.alchemistT2 == null) loaded.alchemistT2 = cfg.alchemistT2;
                    if (loaded.alchemistT3 == null) loaded.alchemistT3 = cfg.alchemistT3;
                    if (loaded.healerT1 == null) loaded.healerT1 = cfg.healerT1;
                    if (loaded.healerT2 == null) loaded.healerT2 = cfg.healerT2;
                    if (loaded.healerT3 == null) loaded.healerT3 = cfg.healerT3;
                    if (loaded.assassinT1 == null) loaded.assassinT1 = cfg.assassinT1;
                    if (loaded.assassinT2 == null) loaded.assassinT2 = cfg.assassinT2;
                    if (loaded.assassinT3 == null) loaded.assassinT3 = cfg.assassinT3;
                    if (loaded.blightT1 == null) loaded.blightT1 = cfg.blightT1;
                    if (loaded.blightT2 == null) loaded.blightT2 = cfg.blightT2;
                    if (loaded.pyromancerT1 == null) loaded.pyromancerT1 = cfg.pyromancerT1;
                    if (loaded.pyromancerT2 == null) loaded.pyromancerT2 = cfg.pyromancerT2;
                    if (loaded.pyromancerT3 == null) loaded.pyromancerT3 = cfg.pyromancerT3;
                    if (loaded.electromancerT1 == null) loaded.electromancerT1 = cfg.electromancerT1;
                    if (loaded.electromancerT2 == null) loaded.electromancerT2 = cfg.electromancerT2;
                    if (loaded.electromancerT3 == null) loaded.electromancerT3 = cfg.electromancerT3;
                    if (loaded.cryomancerT1 == null) loaded.cryomancerT1 = cfg.cryomancerT1;
                    if (loaded.cryomancerT2 == null) loaded.cryomancerT2 = cfg.cryomancerT2;
                    if (loaded.cryomancerT3 == null) loaded.cryomancerT3 = cfg.cryomancerT3;
                    if (loaded.pilgrimAttire == null) loaded.pilgrimAttire = cfg.pilgrimAttire;
                    cfg = loaded;
                }
            }
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(cfg));
        } catch (IOException | com.google.gson.JsonParseException e) {
            LOGGER.warn("Failed to load/save armor balance config at {}, using defaults", CONFIG_PATH, e);
        }
        return cfg;
    }

    public TierStats getAlchemist(int tier) {
        return switch (tier) {
            case 1 -> alchemistT1;
            case 2 -> alchemistT2;
            default -> alchemistT3;
        };
    }

    public TierStats getHealer(int tier) {
        return switch (tier) {
            case 1 -> healerT1;
            case 2 -> healerT2;
            default -> healerT3;
        };
    }

    public TierStats getAssassin(int tier) {
        return switch (tier) {
            case 1 -> assassinT1;
            case 2 -> assassinT2;
            default -> assassinT3;
        };
    }

    public TierStats getBlight(int tier) {
        return tier == 1 ? blightT1 : blightT2;
    }

    public TierStats getPyromancer(int tier) {
        return switch (tier) {
            case 1 -> pyromancerT1;
            case 2 -> pyromancerT2;
            default -> pyromancerT3;
        };
    }

    public TierStats getElectromancer(int tier) {
        return switch (tier) {
            case 1 -> electromancerT1;
            case 2 -> electromancerT2;
            default -> electromancerT3;
        };
    }

    public TierStats getCryomancer(int tier) {
        return switch (tier) {
            case 1 -> cryomancerT1;
            case 2 -> cryomancerT2;
            default -> cryomancerT3;
        };
    }

    /**
     * Splits a 4/4 total across [HELMET, CHESTPLATE, LEGGINGS, BOOTS] in 0.5-step increments
     * so the sum of all 4 pieces matches the exact 4/4 target.
     */
    public static double splitSlotHalfStep(double total, int slotIdx) {
        if (total <= 0.0) {
            return 0.0;
        }
        double[] weights = {0.18, 0.36, 0.28, 0.18};
        double h = Math.round(total * weights[0] * 2.0) / 2.0;
        double l = Math.round(total * weights[2] * 2.0) / 2.0;
        double b = Math.round(total * weights[3] * 2.0) / 2.0;
        double c = Math.max(0.0, total - h - l - b);
        return switch (slotIdx) {
            case 0 -> h;
            case 1 -> c;
            case 2 -> l;
            default -> b;
        };
    }
}
