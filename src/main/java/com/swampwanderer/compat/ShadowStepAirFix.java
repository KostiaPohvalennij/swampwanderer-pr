package com.swampwanderer.compat;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * While the WOM "Shadow Step" dodge animation is playing:
 * 1) Vertical movement is frozen (no gravity, Y velocity = 0, fallDistance = 0) so mid-air activation never drops.
 * 2) If the player keeps holding Alt (dodge key), Shadow Step extends continuously while draining 5% max mana/sec
 *    until Alt is released or mana runs out.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ShadowStepAirFix {
    private static final String TAG_FROZEN = "swampwanderer_shadow_step_nograv";
    private static final String TAG_HOLD = "swampwanderer_shadow_step_hold";
    private static final String TAG_YROT = "swampwanderer_shadow_step_yrot";
    private static final float MANA_PCT_PER_SEC = 0.05f; // 5% of max mana per second (20 ticks)

    private ShadowStepAirFix() {}

    @SubscribeEvent
    public static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        boolean inShadowStep = isInShadowStep(player);
        var tag = player.getPersistentData();
        boolean frozen = tag.getBoolean(TAG_FROZEN);

        // Continuous dense custom shadow smoke cloak following the player throughout the entire Lich step dash
        int stepSmoke = tag.getInt("swampwanderer_lich_step_smoke_ticks");
        if (stepSmoke > 0) {
            tag.putInt("swampwanderer_lich_step_smoke_ticks", stepSmoke - 1);
            if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
                spawnMovingCloak(sl, sp);
            }
        }

        if (inShadowStep) {
            if (!frozen) {
                tag.putBoolean(TAG_FROZEN, !player.isNoGravity());
                if (!player.isNoGravity()) {
                    player.setNoGravity(true);
                }
            }
            var v = player.getDeltaMovement();
            if (v.y != 0.0) {
                player.setDeltaMovement(v.x, 0.0, v.z);
            }
            player.fallDistance = 0.0f;

            // Dense custom shadow cloak moves WITH the player for the ENTIRE Shadow Step (not just when extending!)
            if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
                spawnMovingCloak(sl, sp);
            }

            // Client-side glide + animation clamp (keeps animation alive without restarting sound!)
            if (player.level().isClientSide()) {
                ClientPart.tickExtend(player);
            }
            // Server-side continuous Shadow Step extension while holding Alt (5% max mana/sec)
            if (player instanceof ServerPlayer sp && tag.getBoolean(TAG_HOLD)) {
                extendShadowStep(sp, tag);
            }
        } else if (frozen) {
            tag.putBoolean(TAG_FROZEN, false);
            tag.putBoolean(TAG_HOLD, false);
            player.setNoGravity(false);
        }
    }

    private static void spawnMovingCloak(ServerLevel sl, ServerPlayer sp) {
        var wisp = SwampWandererMod.BLACK_SMOKE_WISP.get();
        var aura = SwampWandererMod.SHADOW_AURA.get();
        double cx = sp.getX();
        double cy = sp.getY() + 0.9;
        double cz = sp.getZ();
        // Zero-speed dense core right over the player's silhouette + surrounding shroud
        sl.sendParticles(wisp, cx, cy, cz, 14, 0.28, 0.56, 0.28, 0.008);
        sl.sendParticles(aura, cx, cy, cz, 14, 0.30, 0.58, 0.30, 0.006);
    }

    private static final double EXTEND_SPEED = 0.55;

    private static void extendShadowStep(ServerPlayer sp, net.minecraft.nbt.CompoundTag tag) {
        if (!(sp.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)) {
            tag.putBoolean(TAG_HOLD, false);
            return;
        }
        float manaPerTick = (IronsSpellbooksCompat.getMaxMana(sp) * MANA_PCT_PER_SEC) / 20.0f;
        if (!com.swampwanderer.combat.WeaponAbilitySystem.tryConsumeMana(sp, LichKatanaCombat.ABILITY_SHADOW_STEP, manaPerTick)) {
            tag.putBoolean(TAG_HOLD, false);
            return;
        }
        try {
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                sp, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) {
                return;
            }
            // Refresh invulnerability while actively extending Shadow Step
            tag.putLong("swampwanderer_dodge_invuln_until", sp.level().getGameTime() + 6L);

            // Smoothly hold inside the gliding portion of the clip WITHOUT re-triggering begin()/sound or root-motion reset
            var ap = patch.getServerAnimator().animationPlayer;
            var animAcc = ap.getRealAnimation();
            if (animAcc != null && animAcc.get() != null) {
                float total = animAcc.get().getTotalTime();
                float holdAt = total * 0.40f;
                if (ap.getElapsedTime() >= total * 0.46f || ap.isEnd()) {
                    ap.setElapsedTime(holdAt, holdAt);
                }
            }

            if (sp.level() instanceof ServerLevel sl) {
                var wisp = SwampWandererMod.BLACK_SMOKE_WISP.get();
                var aura = SwampWandererMod.SHADOW_AURA.get();
                double cx = sp.getX();
                double cy = sp.getY() + 0.9;
                double cz = sp.getZ();
                // Dense custom shadow cloak shrouding the player every tick during Shadow Step (zero vanilla smoke)
                sl.sendParticles(wisp, cx, cy, cz, 8, 0.32, 0.58, 0.32, 0.015);
                sl.sendParticles(aura, cx, cy, cz, 8, 0.34, 0.60, 0.34, 0.01);
            }
        } catch (Throwable ignored) {}
    }

    private static boolean isInShadowStep(Player player) {
        try {
            if (player.level().isClientSide()) {
                return ClientPart.isInShadowStep(player);
            }
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch.class);
            if (patch == null) {
                return false;
            }
            var player0 = patch.getServerAnimator().animationPlayer;
            return !player0.isEnd() && isShadowStepAnimation(player0.getRealAnimation());
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isShadowStepAnimation(yesman.epicfight.api.asset.AssetAccessor<?> anim) {
        if (anim == null || anim.registryName() == null) {
            return false;
        }
        return anim.registryName().getPath().contains("shadow_step");
    }

    /** Isolated so server-side class loading never touches client-only Epic Fight classes. */
    private static final class ClientPart {
        static boolean isInShadowStep(Player player) {
            if (player != net.minecraft.client.Minecraft.getInstance().player) {
                return false;
            }
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class);
            if (patch == null) {
                return false;
            }
            var ap = patch.getClientAnimator().baseLayer.animationPlayer;
            return !ap.isEnd() && isShadowStepAnimation(ap.getRealAnimation());
        }

        static void tickExtend(Player player) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (player != mc.player || mc.screen != null) {
                return;
            }
            if (!(player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)) {
                return;
            }
            if (!yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.isDown() || mc.options.keyShift.isDown()) {
                return;
            }
            if (IronsSpellbooksCompat.getClientMana() < 1) {
                return;
            }
            var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                player, yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class);
            if (patch == null) {
                return;
            }
            var ap = patch.getClientAnimator().baseLayer.animationPlayer;
            var animAcc = ap.getRealAnimation();
            if (animAcc != null && animAcc.get() != null) {
                float total = animAcc.get().getTotalTime();
                float holdAt = total * 0.40f;
                if (ap.getElapsedTime() >= total * 0.46f) {
                    ap.setElapsedTime(holdAt, holdAt);
                }
            }
            // Steer smoothly in the player's LIVE camera direction with zero Y drop (no rubber-band flip!)
            float liveYaw = player.getYRot();
            double rad = Math.toRadians(liveYaw);
            player.setDeltaMovement(-Math.sin(rad) * EXTEND_SPEED, 0.0, Math.cos(rad) * EXTEND_SPEED);
        }
    }
}
