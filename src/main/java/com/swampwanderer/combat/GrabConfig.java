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
 * Live JSON config for Grab & Punch camera framing, hold distance, timers, and animation angles.
 * Saved at config/swampwanderer_grab.json so values can be tuned in-game via the Grab Dev Menu (F9).
 */
public final class GrabConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(GrabConfig.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "swampwanderer_grab.json";
    private static final int CURRENT_VERSION = 4;

    public int configVersion = CURRENT_VERSION;

    // Camera framing
    public float backShift = 2.05f;
    public float sideOffset = 1.65f;
    public float camHeightOffset = 0.55f;
    public float lookYawOffset = 0.0f;
    public float lookPitchOffset = 0.0f;
    public float holdDistance = 0.72f;
    public float midHeight = 1.38f;

    // Gameplay & timers
    public float maxGrabSeconds = 5.0f;
    public float punchWindowSeconds = 1.5f;
    public float punchDamage = 6.0f;

    // Animation tuning (base keyframes authored in epicfight_player_grab_rig.bbmodel, 1.0s = 20 ticks)
    public float holdArmX = -1.57f;
    public float holdArmY = 0.0f;
    public float windupArmX = -1.48f;
    public float windupArmY = -0.45f;
    public float armRoll = 0.0f;
    public float strikeArmX = -1.48f;
    public float strikeArmY = 1.35f;
    public float elbowWindup = -1.45f;
    public float elbowStrike = -0.65f;
    public int punchAnimTicks = 12;

    private static volatile GrabConfig instance;

    private GrabConfig() {}

    public static GrabConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }

    public static GrabConfig load() {
        Path p = path();
        if (Files.exists(p)) {
            try {
                String json = Files.readString(p, StandardCharsets.UTF_8);
                GrabConfig loaded = GSON.fromJson(json, GrabConfig.class);
                if (loaded != null && loaded.configVersion >= CURRENT_VERSION) {
                    instance = loaded;
                    return loaded;
                }
            } catch (Exception e) {
                LOGGER.warn("[GrabConfig] Failed to load grab config from {}, using defaults", p, e);
            }
        }
        GrabConfig cfg = new GrabConfig();
        instance = cfg;
        return cfg;
    }

    public static void save() {
        Path p = path();
        try {
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(get()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[GrabConfig] Failed to save grab config to {}", p, e);
        }
    }

    public static void resetDefaults() {
        instance = new GrabConfig();
        save();
    }

    public int getMaxGrabTicks() {
        return Math.max(20, Math.round(maxGrabSeconds * 20.0f));
    }

    public int getPunchWindowTicks() {
        return Math.max(10, Math.round(punchWindowSeconds * 20.0f));
    }
}
