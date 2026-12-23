package com.swampwanderer.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persistent JSON configuration for the in-game Dev Animation Editor:
 * - Saves per-animation keyframe tracks (weapon XYZ/Rot/Scale + body bone angles) to
 *   config/swampwanderer_anim_editor.json so edits immediately apply live in-game.
 * - Supports importing/exporting individual clip JSON files in config/swampwanderer_animations/.
 */
public final class AnimationEditorConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampAnimEditor");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_anim_editor.json");
    public static final Path IMPORT_DIR = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_animations");

    private static AnimationEditorConfig INSTANCE;

    public static final class Keyframe {
        public float time = 0.0f;

        // Weapon offset in hand (applied on top of WeaponTransformConfig during this animation)
        public float wPosX = 0.0f;
        public float wPosY = 0.0f;
        public float wPosZ = 0.0f;
        public float wRotX = 0.0f;
        public float wRotY = 0.0f;
        public float wRotZ = 0.0f;
        public float wScale = 1.0f;

        // Bone rotation offsets in degrees (applied live to Epic Fight Pose)
        public float armRX = 0.0f;
        public float armRY = 0.0f;
        public float armRZ = 0.0f;
        public float elbowR = 0.0f;

        public float armLX = 0.0f;
        public float armLY = 0.0f;
        public float armLZ = 0.0f;
        public float elbowL = 0.0f;

        public float chestX = 0.0f;
        public float chestY = 0.0f;
        public float chestZ = 0.0f;
        public float headX = 0.0f;
        public float headY = 0.0f;

        public Keyframe() {}

        public Keyframe(float time) {
            this.time = time;
        }

        public Keyframe copy(float newTime) {
            Keyframe k = new Keyframe(newTime);
            k.wPosX = this.wPosX; k.wPosY = this.wPosY; k.wPosZ = this.wPosZ;
            k.wRotX = this.wRotX; k.wRotY = this.wRotY; k.wRotZ = this.wRotZ;
            k.wScale = this.wScale;
            k.armRX = this.armRX; k.armRY = this.armRY; k.armRZ = this.armRZ; k.elbowR = this.elbowR;
            k.armLX = this.armLX; k.armLY = this.armLY; k.armLZ = this.armLZ; k.elbowL = this.elbowL;
            k.chestX = this.chestX; k.chestY = this.chestY; k.chestZ = this.chestZ;
            k.headX = this.headX; k.headY = this.headY;
            return k;
        }

        public boolean hasWeaponOffset() {
            return Math.abs(wPosX) > 1e-4f || Math.abs(wPosY) > 1e-4f || Math.abs(wPosZ) > 1e-4f
                || Math.abs(wRotX) > 1e-3f || Math.abs(wRotY) > 1e-3f || Math.abs(wRotZ) > 1e-3f
                || Math.abs(wScale - 1.0f) > 1e-4f;
        }

        public boolean hasBoneOffset() {
            return Math.abs(armRX) > 1e-3f || Math.abs(armRY) > 1e-3f || Math.abs(armRZ) > 1e-3f || Math.abs(elbowR) > 1e-3f
                || Math.abs(armLX) > 1e-3f || Math.abs(armLY) > 1e-3f || Math.abs(armLZ) > 1e-3f || Math.abs(elbowL) > 1e-3f
                || Math.abs(chestX) > 1e-3f || Math.abs(chestY) > 1e-3f || Math.abs(chestZ) > 1e-3f
                || Math.abs(headX) > 1e-3f || Math.abs(headY) > 1e-3f;
        }

        public void applyWeapon(PoseStack poseStack) {
            if (Math.abs(wPosX) > 1e-4f || Math.abs(wPosY) > 1e-4f || Math.abs(wPosZ) > 1e-4f) {
                poseStack.translate(wPosX, wPosY, wPosZ);
            }
            if (Math.abs(wRotY) > 1e-3f) poseStack.mulPose(Axis.YP.rotationDegrees(wRotY));
            if (Math.abs(wRotX) > 1e-3f) poseStack.mulPose(Axis.XP.rotationDegrees(wRotX));
            if (Math.abs(wRotZ) > 1e-3f) poseStack.mulPose(Axis.ZP.rotationDegrees(wRotZ));
            if (Math.abs(wScale - 1.0f) > 1e-4f) {
                float s = Math.max(0.05f, wScale);
                poseStack.scale(s, s, s);
            }
        }

        public static Keyframe lerp(Keyframe a, Keyframe b, float t) {
            Keyframe k = new Keyframe(Mth.lerp(t, a.time, b.time));
            k.wPosX = Mth.lerp(t, a.wPosX, b.wPosX);
            k.wPosY = Mth.lerp(t, a.wPosY, b.wPosY);
            k.wPosZ = Mth.lerp(t, a.wPosZ, b.wPosZ);
            k.wRotX = Mth.lerp(t, a.wRotX, b.wRotX);
            k.wRotY = Mth.lerp(t, a.wRotY, b.wRotY);
            k.wRotZ = Mth.lerp(t, a.wRotZ, b.wRotZ);
            k.wScale = Mth.lerp(t, a.wScale, b.wScale);
            k.armRX = Mth.lerp(t, a.armRX, b.armRX);
            k.armRY = Mth.lerp(t, a.armRY, b.armRY);
            k.armRZ = Mth.lerp(t, a.armRZ, b.armRZ);
            k.elbowR = Mth.lerp(t, a.elbowR, b.elbowR);
            k.armLX = Mth.lerp(t, a.armLX, b.armLX);
            k.armLY = Mth.lerp(t, a.armLY, b.armLY);
            k.armLZ = Mth.lerp(t, a.armLZ, b.armLZ);
            k.elbowL = Mth.lerp(t, a.elbowL, b.elbowL);
            k.chestX = Mth.lerp(t, a.chestX, b.chestX);
            k.chestY = Mth.lerp(t, a.chestY, b.chestY);
            k.chestZ = Mth.lerp(t, a.chestZ, b.chestZ);
            k.headX = Mth.lerp(t, a.headX, b.headX);
            k.headY = Mth.lerp(t, a.headY, b.headY);
            return k;
        }
    }

    public static final class AnimTrack {
        public float duration = 0.60f;
        public float speed = 1.0f;
        public boolean loop = true;
        public boolean enabled = true;
        public List<Keyframe> keyframes = new ArrayList<>();

        public AnimTrack() {}

        public AnimTrack(float duration) {
            this.duration = Math.max(0.10f, duration);
        }

        public void sortKeyframes() {
            keyframes.sort(Comparator.comparingDouble(k -> k.time));
        }

        public Keyframe sample(float timeSec) {
            if (!enabled || keyframes == null || keyframes.isEmpty()) {
                return null;
            }
            if (keyframes.size() == 1) {
                return keyframes.get(0);
            }
            sortKeyframes();
            if (timeSec <= keyframes.get(0).time) {
                return keyframes.get(0);
            }
            Keyframe last = keyframes.get(keyframes.size() - 1);
            if (timeSec >= last.time) {
                return last;
            }
            for (int i = 0; i < keyframes.size() - 1; i++) {
                Keyframe a = keyframes.get(i);
                Keyframe b = keyframes.get(i + 1);
                if (timeSec >= a.time && timeSec <= b.time) {
                    float span = b.time - a.time;
                    float frac = span > 1e-4f ? (timeSec - a.time) / span : 0.0f;
                    return Keyframe.lerp(a, b, Mth.clamp(frac, 0.0f, 1.0f));
                }
            }
            return last;
        }
    }

    public Map<String, AnimTrack> tracks = new LinkedHashMap<>();

    public AnimTrack getOrCreateTrack(String animId, float defaultDuration) {
        return tracks.computeIfAbsent(animId, k -> new AnimTrack(defaultDuration));
    }

    public AnimTrack getTrackIfPresent(String animId) {
        return tracks.get(animId);
    }

    public static synchronized AnimationEditorConfig get() {
        if (INSTANCE == null) {
            INSTANCE = loadOrCreate();
        }
        return INSTANCE;
    }

    public static synchronized void save() {
        if (INSTANCE == null) {
            INSTANCE = new AnimationEditorConfig();
        }
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(INSTANCE));
        } catch (IOException e) {
            LOGGER.warn("Failed to save animation editor config at {}", CONFIG_PATH, e);
        }
    }

    public static Path exportTrack(String animId, AnimTrack track) throws IOException {
        Files.createDirectories(IMPORT_DIR);
        String safe = animId.replaceAll("[^a-zA-Z0-9._-]", "_");
        Path out = IMPORT_DIR.resolve(safe + ".json");
        Files.writeString(out, GSON.toJson(track));
        return out;
    }

    public static List<String> listImportedFiles() {
        List<String> out = new ArrayList<>();
        try {
            Files.createDirectories(IMPORT_DIR);
            try (var stream = Files.list(IMPORT_DIR)) {
                stream.filter(p -> p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .forEach(p -> out.add(p.getFileName().toString()));
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to list imported animations in {}", IMPORT_DIR, e);
        }
        return out;
    }

    public static AnimTrack loadImportedTrack(String fileName) {
        Path p = IMPORT_DIR.resolve(fileName);
        if (!Files.exists(p)) {
            return new AnimTrack(0.60f);
        }
        try {
            String raw = Files.readString(p);
            AnimTrack parsed = GSON.fromJson(raw, AnimTrack.class);
            if (parsed != null && parsed.keyframes != null && !parsed.keyframes.isEmpty()) {
                parsed.duration = Math.max(0.10f, parsed.duration);
                parsed.sortKeyframes();
                return parsed;
            }
            // Also accept raw Epic Fight / Blockbench animation JSON: extract max timestamp as duration
            var obj = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
            float maxT = 0.60f;
            if (obj.has("animation") && obj.get("animation").isJsonArray()) {
                for (var el : obj.getAsJsonArray("animation")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("time")) {
                        for (var tEl : el.getAsJsonObject().getAsJsonArray("time")) {
                            maxT = Math.max(maxT, tEl.getAsFloat());
                        }
                    }
                }
            }
            AnimTrack imported = new AnimTrack(maxT);
            imported.keyframes.add(new Keyframe(0.0f));
            imported.keyframes.add(new Keyframe(maxT));
            return imported;
        } catch (Exception e) {
            LOGGER.warn("Failed to load imported animation {}", p, e);
            return new AnimTrack(0.60f);
        }
    }

    private static AnimationEditorConfig loadOrCreate() {
        try {
            Files.createDirectories(IMPORT_DIR);
        } catch (IOException ignored) {}
        if (Files.exists(CONFIG_PATH)) {
            try {
                AnimationEditorConfig cfg = GSON.fromJson(Files.readString(CONFIG_PATH), AnimationEditorConfig.class);
                if (cfg != null) {
                    if (cfg.tracks == null) cfg.tracks = new LinkedHashMap<>();
                    return cfg;
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to parse {}, using empty config", CONFIG_PATH, e);
            }
        }
        AnimationEditorConfig cfg = new AnimationEditorConfig();
        INSTANCE = cfg;
        save();
        return cfg;
    }
}
