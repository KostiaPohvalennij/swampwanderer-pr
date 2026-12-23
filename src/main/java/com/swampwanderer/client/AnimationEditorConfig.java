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
 * Persistent JSON configuration for the Blender-style Dev Animation Studio:
 * - Full-rig per-bone Position (X/Y/Z) + Rotation (RX/RY/RZ) + Scale on every Epic Fight BIPED joint
 *   plus dedicated Weapon_R / Weapon_L transforms, all smoothly interpolated across keyframes.
 * - Real nested folder support under config/swampwanderer_animations/<folder>/*.json.
 */
public final class AnimationEditorConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("SwampAnimEditor");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final Path CONFIG_PATH = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_anim_editor.json");
    public static final Path IMPORT_DIR = FMLPaths.CONFIGDIR.get().resolve("swampwanderer_animations");

    public static final String WEAPON_R_KEY = "__weapon_r__";
    public static final String WEAPON_L_KEY = "__weapon_l__";

    /** Complete list of Epic Fight original BIPED rig joints + weapon slots. */
    public static final List<String> ALL_EDITABLE_TARGETS = List.of(
        WEAPON_R_KEY,
        WEAPON_L_KEY,
        "Root",
        "Torso",
        "Chest",
        "Head",
        "Shoulder_R",
        "Arm_R",
        "Elbow_R",
        "Hand_R",
        "Tool_R",
        "Shoulder_L",
        "Arm_L",
        "Elbow_L",
        "Hand_L",
        "Tool_L",
        "Thigh_R",
        "Leg_R",
        "Knee_R",
        "Thigh_L",
        "Leg_L",
        "Knee_L"
    );

    public static String targetLabel(String key) {
        return switch (key) {
            case WEAPON_R_KEY -> "Зброя (Права)";
            case WEAPON_L_KEY -> "Зброя (Ліва)";
            case "Root" -> "Корінь (Root)";
            case "Torso" -> "Таз (Torso)";
            case "Chest" -> "Груди (Chest)";
            case "Head" -> "Голова (Head)";
            case "Shoulder_R" -> "Плече П (Shoulder_R)";
            case "Arm_R" -> "Рука П (Arm_R)";
            case "Elbow_R" -> "Лікоть П (Elbow_R)";
            case "Hand_R" -> "Кисть П (Hand_R)";
            case "Tool_R" -> "Слот П (Tool_R)";
            case "Shoulder_L" -> "Плече Л (Shoulder_L)";
            case "Arm_L" -> "Рука Л (Arm_L)";
            case "Elbow_L" -> "Лікоть Л (Elbow_L)";
            case "Hand_L" -> "Кисть Л (Hand_L)";
            case "Tool_L" -> "Слот Л (Tool_L)";
            case "Thigh_R" -> "Стегно П (Thigh_R)";
            case "Leg_R" -> "Гомілка П (Leg_R)";
            case "Knee_R" -> "Коліно П (Knee_R)";
            case "Thigh_L" -> "Стегно Л (Thigh_L)";
            case "Leg_L" -> "Гомілка Л (Leg_L)";
            case "Knee_L" -> "Коліно Л (Knee_L)";
            default -> key;
        };
    }

    private static AnimationEditorConfig INSTANCE;

    public static final class BoneTransform {
        public float posX = 0.0f;
        public float posY = 0.0f;
        public float posZ = 0.0f;
        public float rotX = 0.0f;
        public float rotY = 0.0f;
        public float rotZ = 0.0f;
        public float scale = 1.0f;

        public BoneTransform() {}

        public BoneTransform copy() {
            BoneTransform b = new BoneTransform();
            b.posX = this.posX; b.posY = this.posY; b.posZ = this.posZ;
            b.rotX = this.rotX; b.rotY = this.rotY; b.rotZ = this.rotZ;
            b.scale = this.scale;
            return b;
        }

        public boolean isNonZero() {
            return Math.abs(posX) > 1e-4f || Math.abs(posY) > 1e-4f || Math.abs(posZ) > 1e-4f
                || Math.abs(rotX) > 1e-3f || Math.abs(rotY) > 1e-3f || Math.abs(rotZ) > 1e-3f
                || Math.abs(scale - 1.0f) > 1e-4f;
        }

        public void reset() {
            posX = posY = posZ = 0.0f;
            rotX = rotY = rotZ = 0.0f;
            scale = 1.0f;
        }

        public void applyToPoseStack(PoseStack poseStack) {
            if (Math.abs(posX) > 1e-4f || Math.abs(posY) > 1e-4f || Math.abs(posZ) > 1e-4f) {
                poseStack.translate(posX, posY, posZ);
            }
            if (Math.abs(rotY) > 1e-3f) poseStack.mulPose(Axis.YP.rotationDegrees(rotY));
            if (Math.abs(rotX) > 1e-3f) poseStack.mulPose(Axis.XP.rotationDegrees(rotX));
            if (Math.abs(rotZ) > 1e-3f) poseStack.mulPose(Axis.ZP.rotationDegrees(rotZ));
            if (Math.abs(scale - 1.0f) > 1e-4f) {
                float s = Math.max(0.05f, scale);
                poseStack.scale(s, s, s);
            }
        }

        /**
         * Applies this keyframe transform inside a custom Origin reference frame O via exact conjugation:
         * M_post = M_pre * O * K * O^-1.
         * When K is neutral (0°, 0 pos, scale 1), O * I * O^-1 = I so rotating the Origin never moves the model.
         */
        public void applyToPoseStackWithOrigin(PoseStack poseStack, BoneTransform origin) {
            if (!isNonZero()) return;
            if (origin == null || !origin.isNonZero()) {
                applyToPoseStack(poseStack);
                return;
            }
            boolean hasPos = Math.abs(origin.posX) > 1e-4f || Math.abs(origin.posY) > 1e-4f || Math.abs(origin.posZ) > 1e-4f;
            if (hasPos) poseStack.translate(origin.posX, origin.posY, origin.posZ);
            if (Math.abs(origin.rotY) > 1e-3f) poseStack.mulPose(Axis.YP.rotationDegrees(origin.rotY));
            if (Math.abs(origin.rotX) > 1e-3f) poseStack.mulPose(Axis.XP.rotationDegrees(origin.rotX));
            if (Math.abs(origin.rotZ) > 1e-3f) poseStack.mulPose(Axis.ZP.rotationDegrees(origin.rotZ));

            applyToPoseStack(poseStack);

            if (Math.abs(origin.rotZ) > 1e-3f) poseStack.mulPose(Axis.ZP.rotationDegrees(-origin.rotZ));
            if (Math.abs(origin.rotX) > 1e-3f) poseStack.mulPose(Axis.XP.rotationDegrees(-origin.rotX));
            if (Math.abs(origin.rotY) > 1e-3f) poseStack.mulPose(Axis.YP.rotationDegrees(-origin.rotY));
            if (hasPos) poseStack.translate(-origin.posX, -origin.posY, -origin.posZ);
        }

        /** Post-multiplies this Origin transform (pos + YXZ rotation) onto a JOML Matrix4f. */
        public void applyOriginForwardToMatrix(org.joml.Matrix4f m) {
            if (Math.abs(posX) > 1e-4f || Math.abs(posY) > 1e-4f || Math.abs(posZ) > 1e-4f) {
                m.translate(posX, posY, posZ);
            }
            if (Math.abs(rotY) > 1e-3f) m.rotateY((float) Math.toRadians(rotY));
            if (Math.abs(rotX) > 1e-3f) m.rotateX((float) Math.toRadians(rotX));
            if (Math.abs(rotZ) > 1e-3f) m.rotateZ((float) Math.toRadians(rotZ));
        }

        public static BoneTransform lerp(BoneTransform a, BoneTransform b, float t) {
            BoneTransform out = new BoneTransform();
            float ax = a != null ? a.posX : 0.0f, bx = b != null ? b.posX : 0.0f;
            float ay = a != null ? a.posY : 0.0f, by = b != null ? b.posY : 0.0f;
            float az = a != null ? a.posZ : 0.0f, bz = b != null ? b.posZ : 0.0f;
            float arx = a != null ? a.rotX : 0.0f, brx = b != null ? b.rotX : 0.0f;
            float ary = a != null ? a.rotY : 0.0f, bry = b != null ? b.rotY : 0.0f;
            float arz = a != null ? a.rotZ : 0.0f, brz = b != null ? b.rotZ : 0.0f;
            float as = a != null ? a.scale : 1.0f, bs = b != null ? b.scale : 1.0f;
            out.posX = Mth.lerp(t, ax, bx);
            out.posY = Mth.lerp(t, ay, by);
            out.posZ = Mth.lerp(t, az, bz);
            out.rotX = Mth.lerp(t, arx, brx);
            out.rotY = Mth.lerp(t, ary, bry);
            out.rotZ = Mth.lerp(t, arz, brz);
            out.scale = Mth.lerp(t, as, bs);
            return out;
        }
    }

    public static final class Keyframe {
        public float time = 0.0f;
        public Map<String, BoneTransform> bones = new LinkedHashMap<>();

        // Legacy fields kept only for seamless JSON migration from older config files
        public Float wPosX, wPosY, wPosZ, wRotX, wRotY, wRotZ, wScale;
        public Float armRX, armRY, armRZ, elbowR, armLX, armLY, armLZ, elbowL;
        public Float chestX, chestY, chestZ, headX, headY;

        public Keyframe() {}

        public Keyframe(float time) {
            this.time = time;
        }

        public void migrateLegacyIfNeeded() {
            if (bones == null) bones = new LinkedHashMap<>();
            if (wPosX != null || wRotX != null || wScale != null) {
                BoneTransform w = getOrCreate(WEAPON_R_KEY);
                if (wPosX != null) w.posX = wPosX;
                if (wPosY != null) w.posY = wPosY;
                if (wPosZ != null) w.posZ = wPosZ;
                if (wRotX != null) w.rotX = wRotX;
                if (wRotY != null) w.rotY = wRotY;
                if (wRotZ != null) w.rotZ = wRotZ;
                if (wScale != null) w.scale = wScale;
                wPosX = wPosY = wPosZ = wRotX = wRotY = wRotZ = wScale = null;
            }
            if (armRX != null || armRY != null || armRZ != null) {
                BoneTransform b = getOrCreate("Arm_R");
                if (armRX != null) b.rotX = armRX;
                if (armRY != null) b.rotY = armRY;
                if (armRZ != null) b.rotZ = armRZ;
                armRX = armRY = armRZ = null;
            }
            if (elbowR != null) { getOrCreate("Elbow_R").rotX = elbowR; elbowR = null; }
            if (armLX != null || armLY != null || armLZ != null) {
                BoneTransform b = getOrCreate("Arm_L");
                if (armLX != null) b.rotX = armLX;
                if (armLY != null) b.rotY = armLY;
                if (armLZ != null) b.rotZ = armLZ;
                armLX = armLY = armLZ = null;
            }
            if (elbowL != null) { getOrCreate("Elbow_L").rotX = elbowL; elbowL = null; }
            if (chestX != null || chestY != null || chestZ != null) {
                BoneTransform b = getOrCreate("Chest");
                if (chestX != null) b.rotX = chestX;
                if (chestY != null) b.rotY = chestY;
                if (chestZ != null) b.rotZ = chestZ;
                chestX = chestY = chestZ = null;
            }
            if (headX != null || headY != null) {
                BoneTransform b = getOrCreate("Head");
                if (headX != null) b.rotX = headX;
                if (headY != null) b.rotY = headY;
                headX = headY = null;
            }
            pruneEmpty();
        }

        public void pruneEmpty() {
            if (bones == null) return;
            bones.entrySet().removeIf(e -> e.getValue() == null || !e.getValue().isNonZero());
        }

        public BoneTransform getOrCreate(String target) {
            if (bones == null) bones = new LinkedHashMap<>();
            return bones.computeIfAbsent(target, k -> new BoneTransform());
        }

        public BoneTransform getIfPresent(String target) {
            return bones != null ? bones.get(target) : null;
        }

        public Keyframe copy(float newTime) {
            Keyframe k = new Keyframe(newTime);
            if (this.bones != null) {
                for (var e : this.bones.entrySet()) {
                    if (e.getValue() != null) {
                        k.bones.put(e.getKey(), e.getValue().copy());
                    }
                }
            }
            return k;
        }

        public boolean hasTargetKey(String target) {
            return bones != null && bones.containsKey(target);
        }

        public boolean hasWeaponKey() {
            return hasTargetKey(WEAPON_R_KEY) || hasTargetKey(WEAPON_L_KEY);
        }

        public boolean hasBoneKey() {
            if (bones == null) return false;
            for (var e : bones.entrySet()) {
                if (!WEAPON_R_KEY.equals(e.getKey()) && !WEAPON_L_KEY.equals(e.getKey()) && e.getValue() != null) {
                    return true;
                }
            }
            return false;
        }

        public boolean hasAnyKey() {
            return bones != null && !bones.isEmpty();
        }

        public boolean hasWeaponOffset() {
            BoneTransform r = getIfPresent(WEAPON_R_KEY);
            BoneTransform l = getIfPresent(WEAPON_L_KEY);
            return (r != null && r.isNonZero()) || (l != null && l.isNonZero());
        }

        public boolean hasBoneOffset() {
            if (bones == null) return false;
            for (var e : bones.entrySet()) {
                if (!WEAPON_R_KEY.equals(e.getKey()) && !WEAPON_L_KEY.equals(e.getKey())
                        && e.getValue() != null && e.getValue().isNonZero()) {
                    return true;
                }
            }
            return false;
        }

        public boolean hasTargetOffset(String target) {
            BoneTransform b = getIfPresent(target);
            return b != null && b.isNonZero();
        }

        public static Keyframe lerp(Keyframe a, Keyframe b, float t) {
            Keyframe k = new Keyframe(Mth.lerp(t, a.time, b.time));
            java.util.Set<String> keys = new java.util.LinkedHashSet<>();
            if (a.bones != null) keys.addAll(a.bones.keySet());
            if (b.bones != null) keys.addAll(b.bones.keySet());
            for (String key : keys) {
                BoneTransform bt = BoneTransform.lerp(a.getIfPresent(key), b.getIfPresent(key), t);
                if (bt.isNonZero()) {
                    k.bones.put(key, bt);
                }
            }
            return k;
        }
    }

    public static final class AnimTrack {
        public float duration = 0.60f;
        public float speed = 1.0f;
        public float launchTime = 0.10f; // Time (sec) when thrown projectile leaves hand in synchronized preview
        public boolean loop = true;
        public boolean enabled = true;
        public Map<String, BoneTransform> origins = new LinkedHashMap<>();
        public List<Keyframe> keyframes = new ArrayList<>();

        public AnimTrack() {}

        public AnimTrack(float duration) {
            this.duration = Math.max(0.10f, duration);
        }

        public BoneTransform getOriginIfPresent(String target) {
            return (origins != null && target != null) ? origins.get(target) : null;
        }

        public BoneTransform getOrCreateOrigin(String target) {
            if (origins == null) origins = new LinkedHashMap<>();
            return origins.computeIfAbsent(target, k -> new BoneTransform());
        }

        public boolean hasCustomOrigin(String target) {
            BoneTransform o = getOriginIfPresent(target);
            return o != null && o.isNonZero();
        }

        public void sortKeyframes() {
            if (keyframes == null) keyframes = new ArrayList<>();
            keyframes.sort(Comparator.comparingDouble(k -> k.time));
        }

        public boolean hasAnyEdits() {
            if (origins != null) {
                for (BoneTransform o : origins.values()) {
                    if (o != null && o.isNonZero()) return true;
                }
            }
            if (keyframes == null) return false;
            for (Keyframe k : keyframes) {
                if (k.hasAnyKey()) return true;
            }
            return false;
        }

        public boolean hasTargetKeyAnywhere(String target) {
            if (keyframes == null || target == null) return false;
            for (Keyframe k : keyframes) {
                if (k.hasTargetKey(target)) return true;
            }
            return false;
        }

        /**
         * True per-target channel interpolation (Blender F-Curve style):
         * Each bone / weapon slot independently interpolates strictly between its OWN
         * previous and next keyed frames, ignoring empty guide frames or keys on other bones!
         * Explicit 0° keyframes are preserved so 0° -> 180° transitions work cleanly on any frame range.
         */
        public Keyframe sample(float timeSec) {
            if (!enabled || keyframes == null || keyframes.isEmpty()) {
                return null;
            }
            sortKeyframes();

            java.util.Set<String> targets = new java.util.LinkedHashSet<>();
            for (Keyframe kf : keyframes) {
                if (kf.bones != null) {
                    targets.addAll(kf.bones.keySet());
                }
            }
            Keyframe result = new Keyframe(timeSec);
            if (targets.isEmpty()) {
                return result;
            }

            for (String target : targets) {
                Keyframe prev = null;
                Keyframe next = null;
                for (Keyframe kf : keyframes) {
                    if (kf.bones == null || !kf.bones.containsKey(target)) continue;
                    if (kf.time <= timeSec) {
                        prev = kf;
                    }
                    if (kf.time >= timeSec && next == null) {
                        next = kf;
                    }
                }
                BoneTransform val = null;
                if (prev != null && next != null) {
                    BoneTransform a = prev.bones.get(target);
                    BoneTransform b = next.bones.get(target);
                    if (prev == next || (next.time - prev.time) <= 1e-4f) {
                        val = a != null ? a.copy() : null;
                    } else {
                        float frac = Mth.clamp((timeSec - prev.time) / (next.time - prev.time), 0.0f, 1.0f);
                        val = BoneTransform.lerp(a, b, frac);
                    }
                } else if (prev != null) {
                    BoneTransform a = prev.bones.get(target);
                    val = a != null ? a.copy() : null;
                } else if (next != null) {
                    BoneTransform b = next.bones.get(target);
                    val = b != null ? b.copy() : null;
                }
                if (val != null) {
                    result.bones.put(target, val);
                }
            }
            return result;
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

    public static Path createCustomFolder(String folderName) throws IOException {
        String safe = folderName.trim().replaceAll("[^a-zA-Z0-9а-яА-ЯіІїЇєЄґҐ._ -]", "_");
        if (safe.isEmpty()) safe = "custom";
        Path dir = IMPORT_DIR.resolve(safe);
        Files.createDirectories(dir);
        return dir;
    }

    public static Path exportTrack(String folderName, String clipName, AnimTrack track) throws IOException {
        Path dir = (folderName == null || folderName.isBlank()) ? IMPORT_DIR : IMPORT_DIR.resolve(folderName);
        Files.createDirectories(dir);
        String safe = clipName.replaceAll("[^a-zA-Z0-9а-яА-ЯіІїЇєЄґҐ._-]", "_");
        if (!safe.toLowerCase().endsWith(".json")) safe += ".json";
        Path out = dir.resolve(safe);
        Files.writeString(out, GSON.toJson(track));
        return out;
    }

    public static Path exportTrack(String animId, AnimTrack track) throws IOException {
        return exportTrack("", animId, track);
    }

    public static List<String> listCustomFolders() {
        List<String> out = new ArrayList<>();
        try {
            Files.createDirectories(IMPORT_DIR);
            try (var stream = Files.list(IMPORT_DIR)) {
                stream.filter(Files::isDirectory)
                    .sorted()
                    .forEach(p -> out.add(p.getFileName().toString()));
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to list custom folders in {}", IMPORT_DIR, e);
        }
        return out;
    }

    public static List<String> listJsonFilesIn(Path dir) {
        List<String> out = new ArrayList<>();
        try {
            if (!Files.exists(dir)) return out;
            try (var stream = Files.list(dir)) {
                stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase().endsWith(".json"))
                    .sorted()
                    .forEach(p -> out.add(p.getFileName().toString()));
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to list JSON files in {}", dir, e);
        }
        return out;
    }

    public static AnimTrack loadImportedTrack(Path filePath) {
        if (filePath == null || !Files.exists(filePath)) {
            return new AnimTrack(0.60f);
        }
        try {
            String raw = Files.readString(filePath);
            AnimTrack parsed = GSON.fromJson(raw, AnimTrack.class);
            if (parsed != null && parsed.keyframes != null && !parsed.keyframes.isEmpty()) {
                parsed.duration = Math.max(0.10f, parsed.duration);
                if (parsed.origins == null) parsed.origins = new LinkedHashMap<>();
                for (Keyframe kf : parsed.keyframes) kf.migrateLegacyIfNeeded();
                parsed.sortKeyframes();
                return parsed;
            }
            var obj = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
            float maxT = 0.60f;
            java.util.TreeSet<Integer> millis = new java.util.TreeSet<>();
            if (obj.has("animation") && obj.get("animation").isJsonArray()) {
                for (var el : obj.getAsJsonArray("animation")) {
                    if (el.isJsonObject() && el.getAsJsonObject().has("time")) {
                        for (var tEl : el.getAsJsonObject().getAsJsonArray("time")) {
                            float tf = tEl.getAsFloat();
                            maxT = Math.max(maxT, tf);
                            millis.add(Math.round(tf * 1000.0f));
                        }
                    }
                }
            }
            AnimTrack imported = new AnimTrack(maxT);
            int lastMs = -100;
            for (int ms : millis) {
                if (ms - lastMs >= 30) {
                    imported.keyframes.add(new Keyframe(ms / 1000.0f));
                    lastMs = ms;
                }
            }
            if (imported.keyframes.isEmpty()) {
                imported.keyframes.add(new Keyframe(0.0f));
                imported.keyframes.add(new Keyframe(maxT));
            }
            return imported;
        } catch (Exception e) {
            LOGGER.warn("Failed to load imported animation {}", filePath, e);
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
                    for (AnimTrack tr : cfg.tracks.values()) {
                        if (tr != null) {
                            if (tr.origins == null) tr.origins = new LinkedHashMap<>();
                            if (tr.keyframes != null) {
                                for (Keyframe kf : tr.keyframes) {
                                    kf.migrateLegacyIfNeeded();
                                }
                            }
                        }
                    }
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
