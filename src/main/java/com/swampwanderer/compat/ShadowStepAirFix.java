package com.swampwanderer.compat;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * While the WOM "Shadow Step" dodge animation is playing, the vertical component of the player's
 * movement is frozen: gravity is suspended and Y velocity is zeroed, so activating it in mid-air
 * keeps the player at the same height instead of falling. Gravity is restored as soon as the
 * animation ends (and only if this fix was the one who disabled it).
 *
 * Runs on both logical sides: the client owns the local player's movement, the server mirrors it
 * so the anti-fly / position checks stay consistent.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class ShadowStepAirFix {
    private static final String TAG_FROZEN = "swampwanderer_shadow_step_nograv";

    private ShadowStepAirFix() {}

    @SubscribeEvent
    public static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        boolean inShadowStep = isInShadowStep(player);
        var tag = player.getPersistentData();
        boolean frozen = tag.getBoolean(TAG_FROZEN);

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
        } else if (frozen) {
            tag.putBoolean(TAG_FROZEN, false);
            player.setNoGravity(false);
        }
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
    }
}
