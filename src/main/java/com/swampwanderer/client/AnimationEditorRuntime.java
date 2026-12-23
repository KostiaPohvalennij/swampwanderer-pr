package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Quaternionf;
import yesman.epicfight.api.animation.AnimationManager;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.client.animation.Layer;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.network.common.AbstractAnimatorControl;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Runtime controller for the in-game Dev Animation Editor:
 * - Catalogs all mod weapons & their Epic Fight animations (plus imported JSON clips).
 * - Scrubs & plays any selected animation live on the local player while the editor is open.
 * - Applies saved keyframe weapon & bone overrides BOTH in editor preview AND during real gameplay!
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class AnimationEditorRuntime {
    public record AnimEntry(
        String id,
        String label,
        String weaponId,
        Supplier<AnimationManager.AnimationAccessor<? extends StaticAnimation>> accessor,
        boolean compositeMiddle,
        float fallbackDuration
    ) {}

    public record WeaponCategory(
        String id,
        String label,
        Supplier<ItemStack> previewStack,
        List<AnimEntry> animations
    ) {}

    private static boolean editorOpen = false;
    private static AnimEntry activeEntry = null;
    private static float playheadSec = 0.0f;
    private static boolean playing = false;
    private static boolean looping = true;
    private static float playbackSpeed = 1.0f;
    private static long lastFrameMs = 0L;

    private AnimationEditorRuntime() {}

    public static boolean isEditorOpen() {
        return editorOpen;
    }

    public static AnimEntry getActiveEntry() {
        return activeEntry;
    }

    public static float getPlayheadSec() {
        return playheadSec;
    }

    public static boolean isPlaying() {
        return playing;
    }

    public static boolean isLooping() {
        return looping;
    }

    public static float getPlaybackSpeed() {
        return playbackSpeed;
    }

    public static void setPlaying(boolean p) {
        playing = p;
        lastFrameMs = System.currentTimeMillis();
    }

    public static void setLooping(boolean l) {
        looping = l;
    }

    public static void setPlaybackSpeed(float spd) {
        playbackSpeed = Math.max(0.1f, Math.min(3.0f, spd));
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

    /**
     * Extracts real keyframe timestamps from the Epic Fight AnimationClip so the Blender-style
     * Dope Sheet timeline starts populated with all actual animation points instead of a single dot.
     */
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
                                if (kf != null) {
                                    millis.add(Math.round(kf.time() * 1000.0f));
                                }
                            }
                        }
                        int lastMs = -100;
                        for (int ms : millis) {
                            if (ms - lastMs >= 18) {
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

    public static void stopEditor() {
        editorOpen = false;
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
                        }
                    }
                    anim.baseLayer.resume();
                    anim.resetCompositeMotion();
                    anim.resetLivingAnimations();
                }
            } catch (Throwable ignored) {}
        }
    }

    public static List<WeaponCategory> buildCatalog() {
        List<WeaponCategory> cats = new ArrayList<>();

        // 1. Bloodsand Bastion (Тризубець Славути)
        List<AnimEntry> trident = new ArrayList<>();
        trident.add(new AnimEntry("bloodsand_bastion:aim", "Прицілювання (Aim)", "bloodsand_bastion", () -> Animations.BIPED_JAVELIN_AIM, true, 0.283f));
        trident.add(new AnimEntry("bloodsand_bastion:throw", "Кидок (Throw)", "bloodsand_bastion", () -> Animations.BIPED_JAVELIN_THROW, true, 0.583f));
        trident.add(new AnimEntry("bloodsand_bastion:guard", "Блок / Щит (Guard)", "bloodsand_bastion", () -> Animations.SPEAR_GUARD, true, 0.50f));
        trident.add(new AnimEntry("bloodsand_bastion:hold", "Стійка (Hold)", "bloodsand_bastion", () -> Animations.BIPED_HOLD_SPEAR, false, 0.60f));
        trident.add(new AnimEntry("bloodsand_bastion:auto1", "Удар 1 (Auto 1)", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO1, false, 0.65f));
        trident.add(new AnimEntry("bloodsand_bastion:auto2", "Удар 2 (Auto 2)", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO2, false, 0.65f));
        trident.add(new AnimEntry("bloodsand_bastion:auto3", "Удар 3 (Auto 3)", "bloodsand_bastion", () -> Animations.TRIDENT_AUTO3, false, 0.80f));
        trident.add(new AnimEntry("bloodsand_bastion:dash", "Ривок-удар (Dash)", "bloodsand_bastion", () -> Animations.SPEAR_DASH, false, 0.70f));
        trident.add(new AnimEntry("bloodsand_bastion:airslash", "Удар у стрибку", "bloodsand_bastion", () -> Animations.SPEAR_ONEHAND_AIR_SLASH, false, 0.65f));
        cats.add(new WeaponCategory("bloodsand_bastion", "Тризубець Славути", () -> new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get()), trident));

        // 2. Lich Black Katana + Revolver
        List<AnimEntry> lich = new ArrayList<>();
        lich.add(new AnimEntry("lich_black_katana:idle", "Стійка (Idle)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_IDLE, false, 1.0f));
        lich.add(new AnimEntry("lich_black_katana:walk", "Ходьба (Walk)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_WALK, false, 0.8f));
        lich.add(new AnimEntry("lich_black_katana:run", "Біг (Run)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_RUN, false, 0.7f));
        lich.add(new AnimEntry("lich_black_katana:guard", "Блок (Guard)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_GUARD, true, 0.5f));
        lich.add(new AnimEntry("lich_black_katana:revolver_aim", "Приціл Револьвера", "lich_black_katana", () -> EpicFightCompat.LICH_REVOLVER_AIMING, true, 0.5f));
        lich.add(new AnimEntry("lich_black_katana:auto1", "Удар 1 (Auto 1)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO1, false, 0.6f));
        lich.add(new AnimEntry("lich_black_katana:auto2", "Удар 2 (Auto 2)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO2, false, 0.6f));
        lich.add(new AnimEntry("lich_black_katana:auto3", "Удар 3 (Auto 3)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AUTO3, false, 0.8f));
        lich.add(new AnimEntry("lich_black_katana:dash", "Ривок-удар (Dash)", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_DASH, false, 0.7f));
        lich.add(new AnimEntry("lich_black_katana:airslash", "Удар у стрибку", "lich_black_katana", () -> EpicFightCompat.LICH_KATANA_AIRSLASH, false, 0.7f));
        cats.add(new WeaponCategory("lich_black_katana", "Катана Ліча", () -> new ItemStack(SwampWandererMod.LICH_BLACK_KATANA.get()), lich));

        // 3. Chimera Yamato
        List<AnimEntry> yamato = new ArrayList<>();
        yamato.add(new AnimEntry("chimera_yamato:idle", "Стійка (Idle)", "chimera_yamato", () -> Animations.BIPED_HOLD_UCHIGATANA, false, 0.8f));
        yamato.add(new AnimEntry("chimera_yamato:guard", "Блок (Guard)", "chimera_yamato", () -> Animations.UCHIGATANA_GUARD, true, 0.5f));
        yamato.add(new AnimEntry("chimera_yamato:auto1", "Удар 1 (Auto 1)", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO1, false, 0.6f));
        yamato.add(new AnimEntry("chimera_yamato:auto2", "Удар 2 (Auto 2)", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO2, false, 0.6f));
        yamato.add(new AnimEntry("chimera_yamato:auto3", "Удар 3 (Auto 3)", "chimera_yamato", () -> Animations.UCHIGATANA_AUTO3, false, 0.75f));
        yamato.add(new AnimEntry("chimera_yamato:dash", "Ривок-удар (Dash)", "chimera_yamato", () -> Animations.UCHIGATANA_DASH, false, 0.7f));
        yamato.add(new AnimEntry("chimera_yamato:airslash", "Удар у стрибку", "chimera_yamato", () -> Animations.UCHIGATANA_AIR_SLASH, false, 0.65f));
        cats.add(new WeaponCategory("chimera_yamato", "Ямато Хімери", () -> new ItemStack(SwampWandererMod.CHIMERA_YAMATO.get()), yamato));

        // 4. Twin Bog-Iron Fangs
        List<AnimEntry> fangs = new ArrayList<>();
        fangs.add(new AnimEntry("twin_bog_iron_fangs:idle", "Стійка (Idle)", "twin_bog_iron_fangs", () -> Animations.BIPED_HOLD_DUAL_WEAPON, false, 0.8f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:guard", "Блок (Guard)", "twin_bog_iron_fangs", () -> Animations.SWORD_DUAL_GUARD, true, 0.5f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto1", "Удар 1 (Auto 1)", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO1, false, 0.55f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto2", "Удар 2 (Auto 2)", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO2, false, 0.55f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto3", "Удар 3 (Auto 3)", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO3, false, 0.65f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:auto4", "Удар 4 (Auto 4)", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AUTO4, false, 0.75f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:dash", "Ривок-удар (Dash)", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_DASH, false, 0.65f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:airslash", "Удар у стрибку", "twin_bog_iron_fangs", () -> Animations.DAGGER_DUAL_AIR_SLASH, false, 0.65f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:throw_r", "Кидок правий", "twin_bog_iron_fangs", () -> EpicFightCompat.TWIN_FANGS_THROW_R, true, 0.5f));
        fangs.add(new AnimEntry("twin_bog_iron_fangs:throw_l", "Кидок лівий", "twin_bog_iron_fangs", () -> EpicFightCompat.TWIN_FANGS_THROW_L, true, 0.5f));
        cats.add(new WeaponCategory("twin_bog_iron_fangs", "Болотні Ікла", () -> new ItemStack(SwampWandererMod.TWIN_BOG_IRON_FANGS.get()), fangs));

        // 5. Grab / Punch animations
        List<AnimEntry> grab = new ArrayList<>();
        grab.add(new AnimEntry("grab:hold_right", "Захват (Правий)", "grab", () -> EpicFightCompat.GRAB_HOLD_RIGHT, false, 0.5f));
        grab.add(new AnimEntry("grab:hold_left", "Захват (Лівий)", "grab", () -> EpicFightCompat.GRAB_HOLD_LEFT, false, 0.5f));
        grab.add(new AnimEntry("grab:punch_right", "Удар в захваті (П)", "grab", () -> EpicFightCompat.GRAB_PUNCH_RIGHT, false, 0.6f));
        grab.add(new AnimEntry("grab:punch_left", "Удар в захваті (Л)", "grab", () -> EpicFightCompat.GRAB_PUNCH_LEFT, false, 0.6f));
        cats.add(new WeaponCategory("grab", "Захват / Рукопаш", () -> ItemStack.EMPTY, grab));

        // 6. Imported JSON clips from config/swampwanderer_animations/
        List<AnimEntry> imported = new ArrayList<>();
        for (String file : AnimationEditorConfig.listImportedFiles()) {
            String base = file.endsWith(".json") ? file.substring(0, file.length() - 5) : file;
            imported.add(new AnimEntry("imported:" + base, file, "imported", null, false, 0.60f));
        }
        cats.add(new WeaponCategory("imported", "Імпорт (JSON)", () -> ItemStack.EMPTY, imported));

        return cats;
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

    private static void applyPreviewFrameToPlayer(boolean forceRestart) {
        if (!editorOpen || activeEntry == null || activeEntry.accessor() == null || !ModList.get().isLoaded("epicfight")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        try {
            var patch = EpicFightCapabilities.getEntityPatch(mc.player, LocalPlayerPatch.class);
            if (patch == null) return;
            var acc = activeEntry.accessor().get();
            if (acc == null || acc.get() == null) return;

            var anim = patch.getClientAnimator();
            Layer targetLayer = activeEntry.compositeMiddle()
                ? anim.getCompositeLayer(Layer.Priority.MIDDLE)
                : anim.baseLayer;
            if (targetLayer == null) return;

            var ap = targetLayer.animationPlayer;
            var real = ap.getRealAnimation();
            boolean matching = (real == acc);
            if (!matching && acc.get() instanceof yesman.epicfight.api.animation.types.AimAnimation aimAnim && real != null) {
                var r = real.get();
                matching = (r == aimAnim.lookForward || r == aimAnim.lookUp || r == aimAnim.lookDown || r == aimAnim.lying);
            }
            if (forceRestart || !matching) {
                targetLayer.resume();
                if (activeEntry.compositeMiddle()) {
                    anim.playAnimationAt(acc, 0.0f, AbstractAnimatorControl.Layer.COMPOSITE_LAYER, AbstractAnimatorControl.Priority.MIDDLE);
                } else {
                    anim.playAnimationAt(acc, 0.0f, AbstractAnimatorControl.Layer.BASE_LAYER, AbstractAnimatorControl.Priority.HIGHEST);
                }
            }
            float total = Math.max(0.05f, acc.get().getTotalTime());
            float clamped = Math.max(0.0f, Math.min(total - 0.01f, playheadSec));
            targetLayer.animationPlayer.setElapsedTime(clamped, clamped);
            targetLayer.pause();
        } catch (Throwable ignored) {}
    }

    /**
     * Resolves the currently active keyframe sample for an entity:
     * 1) If the Dev Animation Editor is open for the local player, samples the active track at playheadSec.
     * 2) Otherwise during live gameplay, checks if the entity's playing Epic Fight animation has a saved track!
     */
    public static AnimationEditorConfig.Keyframe sampleLiveForEntity(LivingEntity entity, String weaponId) {
        if (entity == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (editorOpen && activeEntry != null && mc.player != null && entity.getId() == mc.player.getId()) {
            var track = AnimationEditorConfig.get().getTrackIfPresent(activeEntry.id());
            return track != null ? track.sample(playheadSec) : null;
        }
        if (!ModList.get().isLoaded("epicfight")) return null;
        try {
            var patch = EpicFightCapabilities.getEntityPatch(entity, LivingEntityPatch.class);
            if (patch == null) return null;
            var anim = patch.getClientAnimator();
            if (anim == null) return null;

            // Check composite MIDDLE/HIGH first (aim, throw, guard), then baseLayer (auto attacks, idle)
            for (Layer layer : new Layer[]{
                anim.getCompositeLayer(Layer.Priority.HIGH),
                anim.getCompositeLayer(Layer.Priority.MIDDLE),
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
                        return track.sample(ap.getElapsedTime());
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String resolveTrackId(Object realAcc, String weaponId) {
        if (realAcc == null) return null;
        if (realAcc == Animations.BIPED_JAVELIN_AIM || isSubOfAim(realAcc, Animations.BIPED_JAVELIN_AIM)) {
            return "bloodsand_bastion:aim";
        }
        if (realAcc == Animations.BIPED_JAVELIN_THROW || isSubOfRebound(realAcc, Animations.BIPED_JAVELIN_THROW)) {
            return "bloodsand_bastion:throw";
        }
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

    /**
     * Called from all custom weapon renderers to apply live per-animation keyframe weapon transforms.
     */
    public static void applyWeaponOverride(PoseStack poseStack, String weaponId, LivingEntityPatch<?> entitypatch) {
        if (entitypatch == null) return;
        var orig = entitypatch.getOriginal();
        if (!(orig instanceof LivingEntity living)) return;
        AnimationEditorConfig.Keyframe kf = sampleLiveForEntity(living, weaponId);
        if (kf != null && kf.hasWeaponOffset()) {
            kf.applyWeapon(poseStack);
        }
    }

    /**
     * Called from AnimationEditorPoseMixin on ClientAnimator.getPose() to apply live bone overrides.
     */
    public static void applyBoneOverrides(LivingEntityPatch<?> entitypatch, Pose pose) {
        if (entitypatch == null || pose == null) return;
        var orig = entitypatch.getOriginal();
        if (!(orig instanceof LivingEntity living)) return;
        String weaponId = detectWeaponId(living);
        AnimationEditorConfig.Keyframe kf = sampleLiveForEntity(living, weaponId);
        if (kf == null || !kf.hasBoneOffset()) return;

        applyJointRot(pose, "Arm_R", kf.armRX, kf.armRY, kf.armRZ);
        applyJointRot(pose, "Elbow_R", kf.elbowR, 0.0f, 0.0f);
        applyJointRot(pose, "Arm_L", kf.armLX, kf.armLY, kf.armLZ);
        applyJointRot(pose, "Elbow_L", kf.elbowL, 0.0f, 0.0f);
        applyJointRot(pose, "Chest", kf.chestX, kf.chestY, kf.chestZ);
        applyJointRot(pose, "Head", kf.headX, kf.headY, 0.0f);
    }

    private static void applyJointRot(Pose pose, String jointName, float rx, float ry, float rz) {
        if (Math.abs(rx) <= 1e-3f && Math.abs(ry) <= 1e-3f && Math.abs(rz) <= 1e-3f) return;
        Quaternionf q = pose.orElseEmpty(jointName).rotation();
        if (Math.abs(ry) > 1e-3f) q.mul(new Quaternionf().rotateY((float) Math.toRadians(ry)));
        if (Math.abs(rx) > 1e-3f) q.mul(new Quaternionf().rotateX((float) Math.toRadians(rx)));
        if (Math.abs(rz) > 1e-3f) q.mul(new Quaternionf().rotateZ((float) Math.toRadians(rz)));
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
