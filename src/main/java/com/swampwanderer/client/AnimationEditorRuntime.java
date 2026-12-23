package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightCompat;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.JointTransform;
import yesman.epicfight.api.animation.LivingMotions;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.client.animation.Layer;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Runtime controller for the Blender-style Dev Animation Studio:
 * - Organizes animations into collapsible folders (all mod weapons + nested user folders on disk).
 * - Drives Epic Fight's original BIPED rig live inside the 3D Viewport AND during real gameplay.
 * - Applies full-rig bone translations + rotations & per-hand weapon overrides.
 * - Synchronizes trident launch + slime tether animation simultaneously with the character throw rig!
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class AnimationEditorRuntime {
    public record AnimEntry(
        String id,
        String label,
        String weaponId,
        Supplier<AnimationManager.AnimationAccessor<? extends StaticAnimation>> accessor,
        boolean compositeMiddle,
        float fallbackDuration,
        Path importedPath
    ) {}

    public record FolderNode(
        String id,
        String label,
        String weaponId,
        boolean customFolder,
        Path folderPath,
        Supplier<ItemStack> mainHandPreview,
        Supplier<ItemStack> offHandPreview,
        List<AnimEntry> animations
    ) {}

    public record CapturedWeaponRender(
        InteractionHand hand,
        ItemStack stack,
        ItemDisplayContext displayContext,
        Matrix4f screenPoseMatrix
    ) {}

    private static final Map<InteractionHand, CapturedWeaponRender> capturedViewportWeapons = new EnumMap<>(InteractionHand.class);
    private static final Map<InteractionHand, Matrix4f> capturedWeaponPreMatrices = new EnumMap<>(InteractionHand.class);

    public static void clearCapturedViewportWeapons() {
        capturedViewportWeapons.clear();
        capturedWeaponPreMatrices.clear();
    }

    public static void captureWeaponPreOverride(InteractionHand hand, PoseStack poseStack) {
        if (renderingViewport && poseStack != null) {
            capturedWeaponPreMatrices.put(hand, new Matrix4f(poseStack.last().pose()));
        }
    }

    public static Matrix4f getCapturedWeaponPreOverride(InteractionHand hand) {
        return capturedWeaponPreMatrices.get(hand);
    }

    public static void captureViewportWeapon(InteractionHand hand, ItemStack stack, ItemDisplayContext ctx, PoseStack poseStack) {
        if (renderingViewport && stack != null && !stack.isEmpty() && poseStack != null) {
            capturedViewportWeapons.put(hand, new CapturedWeaponRender(hand, stack.copy(), ctx, new Matrix4f(poseStack.last().pose())));
        }
    }

    public static CapturedWeaponRender getCapturedViewportWeapon(InteractionHand hand) {
        return capturedViewportWeapons.get(hand);
    }

    private static boolean editorOpen = false;
    private static boolean renderingViewport = false;
    private static AnimEntry activeEntry = null;
    private static float playheadSec = 0.0f;
    private static boolean playing = false;
    private static boolean looping = true;
    private static float playbackSpeed = 1.0f;
    private static long lastFrameMs = 0L;

    private AnimationEditorRuntime() {}

    public static boolean isEditorOpen() { return editorOpen; }
    public static boolean isRenderingViewport() { return renderingViewport; }
    public static void setRenderingViewport(boolean v) { renderingViewport = v; }
    public static AnimEntry getActiveEntry() { return activeEntry; }
    public static float getPlayheadSec() { return playheadSec; }
    public static boolean isPlaying() { return playing; }
    public static boolean isLooping() { return looping; }
    public static float getPlaybackSpeed() { return playbackSpeed; }

    public static void setPlaying(boolean p) {
        playing = p;
        lastFrameMs = System.currentTimeMillis();
    }

    public static void setLooping(boolean l) { looping = l; }

    public static void setPlaybackSpeed(float spd) {
        playbackSpeed = Math.max(0.1f, Math.min(3.0f, spd));
    }

    /** True when previewing Bloodsand Bastion aim or throw in the 3D Viewport so prongs point forward. */
    public static boolean isPreviewTridentAimOrThrow() {
        if (!editorOpen || activeEntry == null) return false;
        String id = activeEntry.id();
        return "bloodsand_bastion:aim".equals(id) || "bloodsand_bastion:throw".equals(id);
    }

    /** True when previewing Bloodsand Bastion throw PAST launchTime so the trident flies out of the hand! */
    public static boolean isPreviewTridentLaunched() {
        if (!editorOpen || activeEntry == null || !"bloodsand_bastion:throw".equals(activeEntry.id())) {
            return false;
        }
        return playheadSec >= getTridentLaunchTime();
    }

    public static float getTridentLaunchTime() {
        if (activeEntry != null) {
            var tr = AnimationEditorConfig.get().getTrackIfPresent(activeEntry.id());
            if (tr != null && tr.launchTime >= 0.0f) {
                return tr.launchTime;
            }
        }
        return 0.10f;
    }

    public static float getActiveDuration() {
        if (activeEntry == null) return 0.60f;
        var track = AnimationEditorConfig.get().getTrackIfPresent(activeEntry.id());
        if (track != null && track.duration > 0.05f) {
            return track.duration;
        }
        float efDur = queryEpicFightDuration(activeEntry);
        return efDur > 0.05f ? efDur : activeEntry.fallbackDuration();
    }

    public static float queryEpicFightDuration(AnimEntry entry) {
        if (entry == null || entry.accessor() == null || !ModList.get().isLoaded("epicfight")) {
            return entry != null ? entry.fallbackDuration() : 0.60f;
        }
        try {
            var acc = entry.accessor().get();
            if (acc != null && acc.get() != null) {
                float t = acc.get().getTotalTime();
                if (t > 0.05f) return t;
            }
        } catch (Throwable ignored) {}
        return entry.fallbackDuration();
    }

    public static List<Float> extractSourceKeyframeTimes(AnimEntry entry) {
        List<Float> times = new ArrayList<>();
        if (entry != null && entry.accessor() != null && ModList.get().isLoaded("epicfight")) {
            try {
                var acc = entry.accessor().get();
                if (acc != null && acc.get() != null) {
                    var clip = acc.get().getAnimationClip();
                    if (clip != null && clip.getJointTransforms() != null) {
                        java.util.TreeSet<Integer> millis = new java.util.TreeSet<>();
                        for (var sheet : clip.getJointTransforms().values()) {
                            if (sheet == null || sheet.getKeyframes() == null) continue;
                            for (var kf : sheet.getKeyframes()) {
                                if (kf != null) millis.add(Math.round(kf.time() * 1000.0f));
                            }
                        }
                        int lastMs = -100;
                        for (int ms : millis) {
                            if (ms - lastMs >= 25) {
                                times.add(ms / 1000.0f);
                                lastMs = ms;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (times.size() < 2) {
            float dur = queryEpicFightDuration(entry);
            times.clear();
            times.add(0.0f);
            times.add(dur * 0.5f);
            times.add(dur);
        }
        return times;
    }

    public static void startEditor(AnimEntry entry) {
        editorOpen = true;
        selectAnimation(entry);
    }

    public static void selectAnimation(AnimEntry entry) {
        activeEntry = entry;
        playheadSec = 0.0f;
        playing = false;
        lastFrameMs = System.currentTimeMillis();
        applyPreviewFrameToPlayer(true);
    }

    public static void scrubTo(float timeSec) {
        float dur = getActiveDuration();
        playheadSec = Math.max(0.0f, Math.min(dur, timeSec));
        applyPreviewFrameToPlayer(false);
    }

    public static void resetCurrentTrack() {
        if (activeEntry != null) {
            AnimationEditorConfig.get().tracks.remove(activeEntry.id());
            AnimationEditorConfig.save();
            selectAnimation(activeEntry);
        }
    }

    public static void resetAllTracks() {
        AnimationEditorConfig.get().tracks.clear();
        AnimationEditorConfig.save();
        if (activeEntry != null) {
            selectAnimation(activeEntry);
        }
    }

    public static void stopEditor() {
        editorOpen = false;
        renderingViewport = false;
        playing = false;
        activeEntry = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && ModList.get().isLoaded("epicfight")) {
            try {
                var patch = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
                if (patch != null) {
                    var anim = patch.getClientAnimator();
                    for (Layer.Priority pr : Layer.Priority.values()) {
                        Layer layer = anim.getCompositeLayer(pr);
                        if (layer != null) {
                            layer.resume();
                            layer.disableLayer();
                        }
                    }
                    anim.baseLayer.resume();
                    anim.resetCompositeMotion();
                    anim.resetMotion(true);
                    var idleAcc = anim.getLivingMotion(LivingMotions.IDLE);
                    if (idleAcc != null) {
                        anim.baseLayer.playAnimationInstantly(idleAcc, patch);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    public static List<FolderNode> buildFolderCatalog() {
        List<FolderNode> folders = new ArrayList<>();

        // 1. Bloodsand Bastion (Тризубець Славути)
        List<AnimEntry> trident = new ArrayList<>();
        trident.add(new AnimEntry("bloodsand_bastion:aim", "Прицілювання (Aim)", "bloodsand_bastion", () -> Animations.BIPED_JAVELIN_AIM, true, 0.283f, null));
        trident.add(new AnimEntry("bloodsand_bastion:throw", "Кидок (Throw)", "bloodsand_bastion", () -> Animations.BIPED_JAVELIN_THROW, true, 0.583f, null));
        trident.add(new AnimEntry("bloodsand_bastion:guard", "Блок / Щит", "bloodsand_bastion", () -> Animations.SPEAR_GUARD, true, 0.50f, null));
        trident.add(new AnimEntry("bloodsand_bastion:hold", "Стійка (Hold)", "bloodsand_bastion", () -> Animations.BIPED_HOLD_SPEAR, false, 0.60f, null));
        trident.add(new AnimEntry("bloodsand_bastion:auto1", "Удар 1", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO1, false, 0.65f, null));
        trident.add(new AnimEntry("bloodsand_bastion:auto2", "Удар 2", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO2, false, 0.65f, null));
        trident.add(new AnimEntry("bloodsand_bastion:auto3", "Удар 3", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO3, false, 0.80f, null));
        trident.add(new AnimEntry("bloodsand_bastion:dash", "Ривок-удар", "bloodsand_bastion", () -> Animations.SPEAR_DASH, false, 0.70f, null));
        trident.add(new AnimEntry("bloodsand_bastion:airslash", "Удар у стрибку", "bloodsand_bastion", () -> Animations.SPEAR_ONEHAND_AIR_SLASH, false, 0.65f, null));
        folders.add(new FolderNode("bloodsand_bastion", "Тризубець Славути", "bloodsand_bastion", false, null,
            () -> new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get()), () -> ItemStack.EMPTY, trident));

        // 2. Lich Black Katana + Revolver
        List<AnimEntry> lich = new ArrayList<>();
        lich.add(new AnimEntry("lich_black_katana:idle", "Стійка (Idle)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_IDLE, false, 1.0f, null));
        lich.add(new AnimEntry("lich_black_katana:walk", "Ходьба (Walk)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_WALK, false, 0.8f, null));
        lich.add(new AnimEntry("lich_black_katana:run", "Біг (Run)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_RUN, false, 0.7f, null));
        lich.add(new AnimEntry("lich_black_katana:guard", "Блок (Guard)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_GUARD, true, 0.5f, null));
        lich.add(new AnimEntry("lich_black_katana:revolver_aim", "Приціл Револьвера", "lich_black_katana", () -> EpicFightCompat.LICH_REVOLVER_AIMING, true, 0.5f, null));
        lich.add(new AnimEntry("lich_black_katana:auto1", "Удар 1", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO1, false, 0.6f, null));
        lich.add(new AnimEntry("lich_black_katana:auto2", "Удар 2", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO2, false, 0.6f, null));
        lich.add(new AnimEntry("lich_black_katana:auto3", "Удар 3", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO3, false, 0.8f, null));
        lich.add(new AnimEntry("lich_black_katana:dash", "Ривок-удар", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_DASH, false, 0.7f, null));
        lich.add(new AnimEntry("lich_black_katana:airslash", "Удар у стрибку", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AIRSLASH, false, 0.7f, null));
        folders.add(new FolderNode("lich_black_katana", "Катана Ліча", "lich_black_katana", false, null,
            () -> new ItemStack(SwampWandererMod.LICH_BLACK_KATANA.get()), () -> ItemStack.EMPTY, lich));

        // 3. Chimera Yamato
        List<AnimEntry> yamato = new ArrayList<>();
        yamato.add(new AnimEntry("chimera_yamato:idle", "Стійка (Idle)", "chimera_yamato", () -> Animations.BIPED_HOLD_UCHIGATANA, false, 0.8f, null));
        yamato.add(new AnimEntry("chimera_yamato:guard", "Блок (Guard)", "chimera_yamato", () -> Animations.UCHIGATANA_GUARD, true, 0.5f, null));
        yamato.add(new AnimEntry("chimera_yamato:auto1", "Удар 1", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO1, false, 0.6f, null));
        yamato.add(new AnimEntry("chimera_yamato:auto2", "Удар 2", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO2, false, 0.6f, null));
        yamato.add(new AnimEntry("chimera_yamato:auto3", "Удар 3", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO3, false, 0.75f, null));
        yamato.add(new AnimEntry("chimera_yamato:dash", "Ривок-удар", "chimera_yamato", () -> Animations.UCHIGATANA_DASH, false, 0.7f, null));
        yamato.add(new AnimEntry("chimera_yamato:airslash", "Удар у стрибку", "chimera_yamato", () -> Animations.UCHIGATANA_AIR_SLASH, false, 0.65f, null));
        folders.add(new FolderNode("chimera_yamato", "Ямато Хімери", "chimera_yamato", false, null,
            () -> new ItemStack(SwampWandererMod.CHIMERA_YAMATO.get()), () -> ItemStack.EMPTY, yamato));

        // 4. Twin Bog-Iron Fangs
        List<AnimEntry> fangs = new ArrayList<>();
        fangs.add(new AnimEntry("twin_bog_iron_fangs:idle", "Стійка (Idle)", "twin_bog_iron_fangs", () -> Animations.BIPED_HOLD_DUAL_WEAPON, false, 0.8f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:guard", "Блок (Guard)", "twin_bog_iron_fangs", () -> Animations.SWORD_DUAL_GUARD, true, 0.5f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto1", "Удар 1", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO1, false, 0.55f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto2", "Удар 2", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO2, false, 0.55f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto3", "Удар 3", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO3, false, 0.65f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto4", "Удар 4", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO4, false, 0.75f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:dash", "Ривок-удар", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_DASH, false, 0.65f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:airslash", "Удар у стрибку", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AIR_SLASH, false, 0.65f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:throw_r", "Кидок правий", "twin_bog_iron_fangs", () -> EpicFightCompat.TWIN_FANGS_THROW_R, true, 0.5f, null));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:throw_l", "Кидок лівий", "twin_bog_iron_fangs", () -> EpicFightCompat.TWIN_FANGS_THROW_L, true, 0.5f, null));
        folders.add(new FolderNode("twin_bog_iron_fangs", "Болотні Ікла", "twin_bog_iron_fangs", false, null,
            () -> new ItemStack(SwampWandererMod.TWIN_BOG_IRON_FANGS.get()), () -> ItemStack.EMPTY, fangs));

        // 5. Grab / Hand-to-hand
        List<AnimEntry> grab = new ArrayList<>();
        grab.add(new AnimEntry("grab:hold_right", "Захват (П)", "grab", () -> EpicFightCompat.GRAB_HOLD_RIGHT, false, 0.5f, null));
        grab.add(new AnimEntry("grab:hold_left", "Захват (Л)", "grab", () -> EpicFightCompat.GRAB_HOLD_LEFT, false, 0.5f, null));
        grab.add(new AnimEntry("grab:punch_right", "Удар (П)", "grab", () -> EpicFightCompat.GRAB_PUNCH_RIGHT, false, 0.6f, null));
        grab.add(new AnimEntry("grab:punch_left", "Удар (Л)", "grab", () -> EpicFightCompat.GRAB_PUNCH_LEFT, false, 0.6f, null));
        folders.add(new FolderNode("grab", "Захват / Рукопаш", "grab", false, null,
            () -> ItemStack.EMPTY, () -> ItemStack.EMPTY, grab));

        // 6. Custom user folders inside config/swampwanderer_animations/<folder>/
        for (String sub : AnimationEditorConfig.listCustomFolders()) {
            Path dir = AnimationEditorConfig.IMPORT_DIR.resolve(sub);
            List<AnimEntry> list = new ArrayList<>();
            for (String f : AnimationEditorConfig.listJsonFilesIn(dir)) {
                String base = f.endsWith(".json") ? f.substring(0, f.length() - 5) : f;
                list.add(new AnimEntry("custom:" + sub + "/" + base, base, "bloodsand_bastion",
                    () -> Animations.BIPED_IDLE, false, 0.60f, dir.resolve(f)));
            }
            folders.add(new FolderNode("custom:" + sub, sub, "bloodsand_bastion", true, dir,
                () -> new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get()), () -> ItemStack.EMPTY, list));
        }

        // 7. Root imported JSONs in config/swampwanderer_animations/*.json
        List<AnimEntry> rootImported = new ArrayList<>();
        for (String f : AnimationEditorConfig.listJsonFilesIn(AnimationEditorConfig.IMPORT_DIR)) {
            String base = f.endsWith(".json") ? f.substring(0, f.length() - 5) : f;
            rootImported.add(new AnimEntry("imported:" + base, base, "bloodsand_bastion",
                () -> Animations.BIPED_IDLE, false, 0.60f, AnimationEditorConfig.IMPORT_DIR.resolve(f)));
        }
        folders.add(new FolderNode("imported", "Імпорт (JSON)", "bloodsand_bastion", true, AnimationEditorConfig.IMPORT_DIR,
            () -> new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get()), () -> ItemStack.EMPTY, rootImported));

        return folders;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!editorOpen || activeEntry == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.screen instanceof AnimationEditorScreen)) {
            stopEditor();
            return;
        }
        long now = System.currentTimeMillis();
        if (playing) {
            float dt = Math.min(0.10f, Math.max(0.0f, (now - lastFrameMs) / 1000.0f));
            float dur = getActiveDuration();
            playheadSec += dt * playbackSpeed;
            if (playheadSec >= dur) {
                if (looping) {
                    playheadSec = 0.0f;
                } else {
                    playheadSec = dur;
                    playing = false;
                }
            }
        }
        lastFrameMs = now;
        applyPreviewFrameToPlayer(false);
    }

    /** Immediately disables every composite layer and resets baseLayer to paused BIPED_IDLE so old animations never bleed through. */
    private static void clearAllLayers(LocalPlayerPatch patch) {
        var anim = patch.getClientAnimator();
        for (Layer.Priority pr : Layer.Priority.values()) {
            Layer l = anim.getCompositeLayer(pr);
            if (l != null) {
                l.resume();
                l.disableLayer();
            }
        }
        anim.resetCompositeMotion();
        anim.baseLayer.resume();
        anim.baseLayer.playAnimationInstantly(Animations.BIPED_IDLE, patch);
        anim.baseLayer.animationPlayer.setElapsedTime(0.0f, 0.0f);
        anim.baseLayer.pause();
    }

    public static void applyPreviewFrameToPlayer(boolean forceRestart) {
        if (!editorOpen || activeEntry == null || !ModList.get().isLoaded("epicfight")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        try {
            var patch = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
            if (patch == null) return;
            var acc = activeEntry.accessor() != null ? activeEntry.accessor().get() : Animations.BIPED_IDLE;
            if (acc == null || acc.get() == null) return;

            var anim = patch.getClientAnimator();
            if (forceRestart) {
                clearAllLayers(patch);
            }

            if (activeEntry.compositeMiddle()) {
                // Keep baseLayer cleanly paused at idle so no previous base-layer attack bleeds through the lower body
                for (Layer.Priority pr : Layer.Priority.values()) {
                    if (pr == Layer.Priority.MIDDLE) continue;
                    Layer other = anim.getCompositeLayer(pr);
                    if (other != null && !other.isOff()) {
                        other.resume();
                        other.disableLayer();
                    }
                }
                if (anim.baseLayer.animationPlayer.getRealAnimation() != Animations.BIPED_IDLE) {
                    anim.baseLayer.resume();
                    anim.baseLayer.playAnimationInstantly(Animations.BIPED_IDLE, patch);
                }
                anim.baseLayer.animationPlayer.setElapsedTime(0.0f, 0.0f);
                anim.baseLayer.pause();

                Layer midLayer = anim.getCompositeLayer(Layer.Priority.MIDDLE);
                if (midLayer == null) return;
                var ap = midLayer.animationPlayer;
                var real = ap.getRealAnimation();
                boolean matching = !midLayer.isOff() && (real == acc);
                if (!matching && !midLayer.isOff() && acc.get() instanceof yesman.epicfight.api.animation.types.AimAnimation aimAnim && real != null) {
                    var r = real.get();
                    matching = (r == aimAnim.lookForward || r == aimAnim.lookUp || r == aimAnim.lookDown || r == aimAnim.lying);
                }
                if (!matching && !midLayer.isOff() && acc.get() instanceof yesman.epicfight.api.animation.types.ReboundAnimation rebAnim && real != null) {
                    var r = real.get();
                    matching = (r == rebAnim.lookForward || r == rebAnim.lookUp || r == rebAnim.lookDown || r == rebAnim.lying);
                }
                if (forceRestart || !matching) {
                    midLayer.resume();
                    midLayer.playAnimationInstantly(acc, patch);
                }
                float total = Math.max(0.05f, acc.get().getTotalTime());
                float clamped = Math.max(0.0f, Math.min(total - 0.01f, playheadSec));
                midLayer.animationPlayer.setElapsedTime(clamped, clamped);
                midLayer.pause();
            } else {
                // Disable ALL composite layers so nothing lingers on top of a base-layer animation
                for (Layer.Priority pr : Layer.Priority.values()) {
                    Layer l = anim.getCompositeLayer(pr);
                    if (l != null && !l.isOff()) {
                        l.resume();
                        l.disableLayer();
                    }
                }
                var ap = anim.baseLayer.animationPlayer;
                var real = ap.getRealAnimation();
                if (forceRestart || real != acc) {
                    anim.baseLayer.resume();
                    anim.baseLayer.playAnimationInstantly(acc, patch);
                }
                float total = Math.max(0.05f, acc.get().getTotalTime());
                float clamped = Math.max(0.0f, Math.min(total - 0.01f, playheadSec));
                anim.baseLayer.animationPlayer.setElapsedTime(clamped, clamped);
                anim.baseLayer.pause();
            }
        } catch (Throwable ignored) {}
    }

    public record LiveSample(AnimationEditorConfig.Keyframe keyframe, AnimationEditorConfig.AnimTrack track) {}

    public static AnimationEditorConfig.Keyframe sampleLiveForEntity(LivingEntity entity, String weaponId) {
        LiveSample sample = sampleLiveWithTrack(entity, weaponId);
        return sample != null ? sample.keyframe() : null;
    }

    public static LiveSample sampleLiveWithTrack(LivingEntity entity, String weaponId) {
        if (entity == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (editorOpen && activeEntry != null && mc.player != null && entity.getId() == mc.player.getId()) {
            var track = AnimationEditorConfig.get().getTrackIfPresent(activeEntry.id());
            return track != null ? new LiveSample(track.sample(playheadSec), track) : null;
        }
        if (!ModList.get().isLoaded("epicfight")) return null;
        try {
            var patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
            if (patch == null) return null;
            var anim = patch.getClientAnimator();
            if (anim == null) return null;

            for (Layer layer : new Layer[]{
                anim.getCompositeLayer(Layer.Priority.HIGHEST),
                anim.getCompositeLayer(Layer.Priority.HIGH),
                anim.getCompositeLayer(Layer.Priority.MIDDLE),
                anim.getCompositeLayer(Layer.Priority.LOW),
                anim.getCompositeLayer(Layer.Priority.LOWEST),
                anim.baseLayer
            }) {
                if (layer == null || layer.isOff()) continue;
                var ap = layer.animationPlayer;
                var real = ap.getRealAnimation();
                if (real == null) continue;
                String matchedId = resolveTrackId(real, weaponId);
                if (matchedId != null) {
                    var track = AnimationEditorConfig.get().getTrackIfPresent(matchedId);
                    if (track != null && track.enabled && !track.keyframes.isEmpty()) {
                        float sampleT = ap.getElapsedTime();
                        if ("bloodsand_bastion:aim".equals(matchedId)
                                && BloodsandBastionClientHandler.isPlayerHoldingAim(entity.getId())
                                && sampleT >= Math.max(0.10f, track.duration - 0.025f)) {
                            sampleT = track.duration;
                        }
                        return new LiveSample(track.sample(sampleT), track);
                    }
                }
            }
            if ("bloodsand_bastion".equals(weaponId) && BloodsandBastionClientHandler.isPlayerHoldingAim(entity.getId())) {
                var track = AnimationEditorConfig.get().getTrackIfPresent("bloodsand_bastion:aim");
                if (track != null && track.enabled && !track.keyframes.isEmpty()) {
                    return new LiveSample(track.sample(BloodsandBastionClientHandler.getAimElapsedSec()), track);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** Samples the saved weapon override for the flying Bloodsand Bastion trident so in-game matches the 3D Viewport. */
    public static AnimationEditorConfig.BoneTransform sampleThrownTridentOverride(int ownerEntityId, float flightTimeSec) {
        var track = AnimationEditorConfig.get().getTrackIfPresent("bloodsand_bastion:throw");
        if (track == null || !track.enabled || track.keyframes.isEmpty()) {
            return null;
        }
        float sampleT = Math.min(track.duration, Math.max(0.0f, track.launchTime + flightTimeSec));
        var kf = track.sample(sampleT);
        return kf != null ? kf.getIfPresent(AnimationEditorConfig.WEAPON_R_KEY) : null;
    }

    /** Applies the saved weapon override AND its custom Origin frame for the flying Bloodsand Bastion trident. */
    public static void applyThrownTridentOverride(PoseStack poseStack, int ownerEntityId, float flightTimeSec) {
        var track = AnimationEditorConfig.get().getTrackIfPresent("bloodsand_bastion:throw");
        if (track == null || !track.enabled || track.keyframes.isEmpty()) {
            return;
        }
        float sampleT = Math.min(track.duration, Math.max(0.0f, track.launchTime + flightTimeSec));
        var kf = track.sample(sampleT);
        var bt = kf != null ? kf.getIfPresent(AnimationEditorConfig.WEAPON_R_KEY) : null;
        if (bt != null && bt.isNonZero()) {
            bt.applyToPoseStackWithOrigin(poseStack, track.getOriginIfPresent(AnimationEditorConfig.WEAPON_R_KEY));
        }
    }

    private static String resolveTrackId(Object realAcc, String weaponId) {
        if (realAcc == null) return null;
        if (realAcc == Animations.BIPED_JAVELIN_AIM || isSubOfAim(realAcc, Animations.BIPED_JAVELIN_AIM)) return "bloodsand_bastion:aim";
        if (realAcc == Animations.BIPED_JAVELIN_THROW || isSubOfRebound(realAcc, Animations.BIPED_JAVELIN_THROW)) return "bloodsand_bastion:throw";
        if (realAcc == Animations.SPEAR_GUARD) return "bloodsand_bastion:guard";
        if (realAcc == Animations.BIPED_HOLD_SPEAR) return "bloodsand_bastion:hold";
        if (realAcc == Animations.TRIDENT_AUTO1) return "bloodsand_bastion:auto1";
        if (realAcc == Animations.TRIDENT_AUTO2) return "bloodsand_bastion:auto2";
        if (realAcc == Animations.TRIDENT_AUTO3) return "bloodsand_bastion:auto3";
        if (realAcc == Animations.SPEAR_DASH) return "bloodsand_bastion:dash";
        if (realAcc == Animations.SPEAR_ONEHAND_AIR_SLASH) return "bloodsand_bastion:airslash";

        if (realAcc == EpicFightCompat.LICH_KATANA_IDLE) return "lich_black_katana:idle";
        if (realAcc == EpicFightCompat.LICH_KATANA_WALK) return "lich_black_katana:walk";
        if (realAcc == EpicFightCompat.LICH_KATANA_RUN) return "lich_black_katana:run";
        if (realAcc == EpicFightCompat.LICH_KATANA_GUARD) return "lich_black_katana:guard";
        if (realAcc == EpicFightCompat.LICH_REVOLVER_AIMING) return "lich_black_katana:revolver_aim";
        if (realAcc == EpicFightCompat.LICH_KATANA_AUTO1) return "lich_black_katana:auto1";
        if (realAcc == EpicFightCompat.LICH_KATANA_AUTO2) return "lich_black_katana:auto2";
        if (realAcc == EpicFightCompat.LICH_KATANA_AUTO3) return "lich_black_katana:auto3";
        if (realAcc == EpicFightCompat.LICH_KATANA_DASH) return "lich_black_katana:dash";
        if (realAcc == EpicFightCompat.LICH_KATANA_AIRSLASH) return "lich_black_katana:airslash";

        if ("chimera_yamato".equals(weaponId)) {
            if (realAcc == Animations.BIPED_HOLD_UCHIGATANA) return "chimera_yamato:idle";
            if (realAcc == Animations.UCHIGATANA_GUARD) return "chimera_yamato:guard";
            if (realAcc == Animations.UCHIGATANA_AUTO1) return "chimera_yamato:auto1";
            if (realAcc == Animations.UCHIGATANA_AUTO2) return "chimera_yamato:auto2";
            if (realAcc == Animations.UCHIGATANA_AUTO3) return "chimera_yamato:auto3";
            if (realAcc == Animations.UCHIGATANA_DASH) return "chimera_yamato:dash";
            if (realAcc == Animations.UCHIGATANA_AIR_SLASH) return "chimera_yamato:airslash";
        }
        if ("twin_bog_iron_fangs".equals(weaponId)) {
            if (realAcc == Animations.BIPED_HOLD_DUAL_WEAPON) return "twin_bog_iron_fangs:idle";
            if (realAcc == Animations.SWORD_DUAL_GUARD) return "twin_bog_iron_fangs:guard";
            if (realAcc == Animations.DAGGER_DUAL_AUTO1) return "twin_bog_iron_fangs:auto1";
            if (realAcc == Animations.DAGGER_DUAL_AUTO2) return "twin_bog_iron_fangs:auto2";
            if (realAcc == Animations.DAGGER_DUAL_AUTO3) return "twin_bog_iron_fangs:auto3";
            if (realAcc == Animations.DAGGER_DUAL_AUTO4) return "twin_bog_iron_fangs:auto4";
            if (realAcc == Animations.DAGGER_DUAL_DASH) return "twin_bog_iron_fangs:dash";
            if (realAcc == Animations.DAGGER_DUAL_AIR_SLASH) return "twin_bog_iron_fangs:airslash";
            if (realAcc == EpicFightCompat.TWIN_FANGS_THROW_R) return "twin_bog_iron_fangs:throw_r";
            if (realAcc == EpicFightCompat.TWIN_FANGS_THROW_L) return "twin_bog_iron_fangs:throw_l";
        }
        if (realAcc == EpicFightCompat.GRAB_HOLD_RIGHT) return "grab:hold_right";
        if (realAcc == EpicFightCompat.GRAB_HOLD_LEFT) return "grab:hold_left";
        if (realAcc == EpicFightCompat.GRAB_PUNCH_RIGHT) return "grab:punch_right";
        if (realAcc == EpicFightCompat.GRAB_PUNCH_LEFT) return "grab:punch_left";
        return null;
    }

    private static boolean isSubOfAim(Object realAcc, AnimationManager.AnimationAccessor<yesman.epicfight.api.animation.types.AimAnimation> aimAcc) {
        if (aimAcc == null || aimAcc.get() == null || !(realAcc instanceof yesman.epicfight.api.asset.AssetAccessor<?> aa)) return false;
        Object g = aa.get();
        var aim = aimAcc.get();
        return g == aim.lookForward || g == aim.lookUp || g == aim.lookDown || g == aim.lying;
    }

    private static boolean isSubOfRebound(Object realAcc, AnimationManager.AnimationAccessor<yesman.epicfight.api.animation.types.ReboundAnimation> rebAcc) {
        if (rebAcc == null || rebAcc.get() == null || !(realAcc instanceof yesman.epicfight.api.asset.AssetAccessor<?> aa)) return false;
        Object g = aa.get();
        var reb = rebAcc.get();
        return g == reb.lookForward || g == reb.lookUp || g == reb.lookDown || g == reb.lying;
    }

    public static void applyWeaponOverride(PoseStack poseStack, String weaponId, LivingEntityPatch<?> entitypatch) {
        applyWeaponOverride(poseStack, weaponId, InteractionHand.MAIN_HAND, entitypatch);
    }

    public static void applyWeaponOverride(PoseStack poseStack, String weaponId, InteractionHand hand, LivingEntityPatch<?> entitypatch) {
        if (entitypatch == null) return;
        captureWeaponPreOverride(hand, poseStack);
        var orig = entitypatch.getOriginal();
        if (!(orig instanceof LivingEntity living)) return;
        LiveSample sample = sampleLiveWithTrack(living, weaponId);
        if (sample == null || sample.keyframe() == null) return;
        String key = (hand == InteractionHand.MAIN_HAND) ? AnimationEditorConfig.WEAPON_R_KEY : AnimationEditorConfig.WEAPON_L_KEY;
        AnimationEditorConfig.BoneTransform bt = sample.keyframe().getIfPresent(key);
        if (bt != null && bt.isNonZero()) {
            AnimationEditorConfig.BoneTransform origin = sample.track() != null ? sample.track().getOriginIfPresent(key) : null;
            bt.applyToPoseStackWithOrigin(poseStack, origin);
        }
    }

    /**
     * Applies ALL keyframed bone translations & rotations to Epic Fight's live Pose
     * (supporting per-target custom Origin conjugation O * K * O^-1).
     */
    public static void applyBoneOverrides(LivingEntityPatch<?> entitypatch, Pose pose) {
        if (entitypatch == null || pose == null) return;
        var orig = entitypatch.getOriginal();
        if (!(orig instanceof LivingEntity living)) return;
        String weaponId = detectWeaponId(living);
        LiveSample sample = sampleLiveWithTrack(living, weaponId);
        if (sample == null || sample.keyframe() == null || sample.keyframe().bones == null || sample.keyframe().bones.isEmpty()) return;

        for (var e : sample.keyframe().bones.entrySet()) {
            String jointName = e.getKey();
            if (AnimationEditorConfig.WEAPON_R_KEY.equals(jointName) || AnimationEditorConfig.WEAPON_L_KEY.equals(jointName)) {
                continue;
            }
            AnimationEditorConfig.BoneTransform bt = e.getValue();
            if (bt == null || !bt.isNonZero()) continue;
            // CRITICAL: pose.orElseEmpty() returns a transient JointTransform that is NOT inserted into the map!
            JointTransform jt = pose.get(jointName);
            if (jt == null) {
                jt = JointTransform.empty();
                pose.putJointData(jointName, jt);
            }
            AnimationEditorConfig.BoneTransform origin = sample.track() != null ? sample.track().getOriginIfPresent(jointName) : null;
            if (origin != null && origin.isNonZero()) {
                Quaternionf qO = new Quaternionf()
                    .rotateY((float) Math.toRadians(origin.rotY))
                    .rotateX((float) Math.toRadians(origin.rotX))
                    .rotateZ((float) Math.toRadians(origin.rotZ));
                Quaternionf qK = new Quaternionf()
                    .rotateY((float) Math.toRadians(bt.rotY))
                    .rotateX((float) Math.toRadians(bt.rotX))
                    .rotateZ((float) Math.toRadians(bt.rotZ));
                Quaternionf qConj = new Quaternionf(qO).mul(qK).mul(new Quaternionf(qO).conjugate());

                float s = (Math.abs(bt.scale - 1.0f) > 1e-4f) ? Math.max(0.05f, bt.scale) : 1.0f;
                Vector3f oPos = new Vector3f(origin.posX, origin.posY, origin.posZ);
                Vector3f tMove = qO.transform(new Vector3f(bt.posX, bt.posY, bt.posZ));
                Vector3f tPivot = new Vector3f(oPos).sub(qConj.transform(new Vector3f(oPos)).mul(s));
                Vector3f tLocal = tMove.add(tPivot);
                if (tLocal.lengthSquared() > 1e-8f) {
                    jt.rotation().transform(tLocal);
                    jt.translation().add(tLocal.x, tLocal.y, tLocal.z);
                }
                jt.rotation().mul(qConj);
                if (Math.abs(s - 1.0f) > 1e-4f) {
                    jt.scale().scale(s);
                }
            } else {
                if (Math.abs(bt.posX) > 1e-4f || Math.abs(bt.posY) > 1e-4f || Math.abs(bt.posZ) > 1e-4f) {
                    jt.translation().add(bt.posX, bt.posY, bt.posZ);
                }
                Quaternionf q = jt.rotation();
                if (Math.abs(bt.rotY) > 1e-3f) q.mul(new Quaternionf().rotateY((float) Math.toRadians(bt.rotY)));
                if (Math.abs(bt.rotX) > 1e-3f) q.mul(new Quaternionf().rotateX((float) Math.toRadians(bt.rotX)));
                if (Math.abs(bt.rotZ) > 1e-3f) q.mul(new Quaternionf().rotateZ((float) Math.toRadians(bt.rotZ)));
                if (Math.abs(bt.scale - 1.0f) > 1e-4f) {
                    float s = Math.max(0.05f, bt.scale);
                    jt.scale().scale(s);
                }
            }
        }
    }

    private static String detectWeaponId(LivingEntity living) {
        var item = living.getMainHandItem().getItem();
        if (item == SwampWandererMod.BLOODSAND_BASTION.get()) return "bloodsand_bastion";
        if (item == SwampWandererMod.LICH_BLACK_KATANA.get()) return "lich_black_katana";
        if (item == SwampWandererMod.CHIMERA_YAMATO.get()) return "chimera_yamato";
        if (item == SwampWandererMod.TWIN_BOG_IRON_FANGS.get()) return "twin_bog_iron_fangs";
        if (item == SwampWandererMod.LICH_WALKER_REVOLVER.get()) return "lich_walker_revolver";
        return "";
    }
}
