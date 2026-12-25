package com.swampwanderer.compat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Config-driven passive buff catalyst definitions for Iron's Spellbooks SpellBooks (#0B).
 * Loaded from config/swampwanderer_grimoires.json.
 * Zero client imports — safe on dedicated server.
 */
public final class GrimoireBuffConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampWandererGrimoires");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_grimoires.json");
    private static volatile GrimoireBuffConfig INSTANCE;

    public static final class GrimoireEntry {
        public String roleKey = "";
        public String schoolKey = "";
        public int damagePct = 0;
        public int bonusLevel = 0;
        public int cooldownPct = 0;
        public int manaPct = 0;

        public GrimoireEntry() {}

        public GrimoireEntry(String roleKey, String schoolKey, int damagePct, int bonusLevel, int cooldownPct, int manaPct) {
            this.roleKey = roleKey;
            this.schoolKey = schoolKey;
            this.damagePct = damagePct;
            this.bonusLevel = bonusLevel;
            this.cooldownPct = cooldownPct;
            this.manaPct = manaPct;
        }
    }

    public GrimoireEntry defaultBuff = new GrimoireEntry("attack", "", 10, 0, 0, 10);
    public Map<String, GrimoireEntry> books = createDefaults();

    private static Map<String, GrimoireEntry> createDefaults() {
        Map<String, GrimoireEntry> map = new LinkedHashMap<>();
        map.put("blaze_spell_book", new GrimoireEntry("attack", "fire", 20, 1, 0, 15));
        map.put("ice_spell_book", new GrimoireEntry("control", "ice", 15, 1, 20, 0));
        map.put("cursed_doll_spell_book", new GrimoireEntry("attack", "blood", 18, 1, 0, 15));
        map.put("druidic_spell_book", new GrimoireEntry("control", "nature", 0, 1, 20, 15));
        map.put("evoker_spell_book", new GrimoireEntry("summon", "evocation", 15, 1, 0, 20));
        map.put("illusioner_spell_book", new GrimoireEntry("control", "evocation", 0, 1, 20, 15));
        map.put("necronomicon_spell_book", new GrimoireEntry("summon", "blood", 20, 1, 0, 20));
        map.put("rotten_spell_book", new GrimoireEntry("summon", "nature", 15, 1, 0, 15));
        map.put("villager_spell_book", new GrimoireEntry("defense", "holy", 20, 1, 20, 15));
        map.put("unchained_book", new GrimoireEntry("utility", "eldritch", 15, 1, 25, 20));
        map.put("dragonskin_spell_book", new GrimoireEntry("attack", "ender", 22, 1, 15, 15));
        map.put("legendary_spell_book", new GrimoireEntry("attack", "", 18, 1, 10, 15));
        map.put("netherite_spell_book", new GrimoireEntry("attack", "", 15, 1, 0, 15));
        map.put("diamond_spell_book", new GrimoireEntry("defense", "", 0, 1, 18, 15));
        map.put("gold_spell_book", new GrimoireEntry("control", "", 0, 0, 15, 15));
        map.put("iron_spell_book", new GrimoireEntry("defense", "", 0, 0, 15, 10));
        map.put("copper_spell_book", new GrimoireEntry("utility", "", 0, 0, 10, 10));
        map.put("wimpy_spell_book", new GrimoireEntry("utility", "", 0, 0, 10, 10));
        map.put("chained_book", new GrimoireEntry("control", "eldritch", 10, 1, 15, 10));
        map.put("ruined_book", new GrimoireEntry("utility", "eldritch", 0, 0, 10, 15));
        map.put("chronicle", new GrimoireEntry("utility", "ender", 0, 1, 15, 15));
        return map;
    }

    public static GrimoireBuffConfig get() {
        GrimoireBuffConfig inst = INSTANCE;
        if (inst == null) {
            synchronized (GrimoireBuffConfig.class) {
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
        synchronized (GrimoireBuffConfig.class) {
            INSTANCE = loadInternal();
        }
    }

    public GrimoireEntry getForBookPath(String path) {
        if (books != null && path != null) {
            GrimoireEntry e = books.get(path);
            if (e != null) {
                return e;
            }
        }
        return defaultBuff != null ? defaultBuff : new GrimoireEntry("attack", "", 10, 0, 0, 10);
    }

    private static GrimoireBuffConfig loadInternal() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH, StandardCharsets.UTF_8);
                GrimoireBuffConfig loaded = GSON.fromJson(json, GrimoireBuffConfig.class);
                if (loaded != null && loaded.books != null) {
                    if (loaded.defaultBuff == null) {
                        loaded.defaultBuff = new GrimoireEntry("attack", "", 10, 0, 0, 10);
                    }
                    return loaded;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("[GrimoireBuffConfig] Failed to load {}, using defaults", CONFIG_PATH, e);
        }
        GrimoireBuffConfig def = new GrimoireBuffConfig();
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(def), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[GrimoireBuffConfig] Failed to save default config to {}", CONFIG_PATH, e);
        }
        return def;
    }
}
