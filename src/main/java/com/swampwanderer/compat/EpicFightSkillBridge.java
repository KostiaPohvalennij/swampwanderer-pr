package com.swampwanderer.compat;

import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionConfig;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

/**
 * Optional Epic Fight integration facade isolating skill discovery, always-active enforcement,
 * slot equipping, combat hooks, and God-of-War / Lich Katana dodge routing.
 * Keeps zero top-level {@code yesman.epicfight.*} imports so the mod loads safely without it.
 */
public final class EpicFightSkillBridge {
    public record ActiveSkillView(
        ResourceLocation id,
        String categoryKey,
        Component categoryName,
        Component displayName,
        Component description,
        int accentColor,
        ResourceLocation texture,
        ResourceLocation priorSkillId
    ) {}

    private EpicFightSkillBridge() {}

    public static boolean isLoaded() {
        return ModList.get().isLoaded("epicfight");
    }

    public static void registerCombatHooks() {
        if (!isLoaded()) {
            return;
        }
        EfCombatHooks.registerHooks();
    }

    public static List<ActiveSkillView> listActiveSkills() {
        if (!isLoaded()) {
            return List.of();
        }
        return EfActiveSkills.listActiveSkills();
    }

    public static void applyConfigToPlayer(ServerPlayer player, ProgressionConfig config) {
        if (!isLoaded()) {
            return;
        }
        EfActiveSkills.applyConfigToPlayer(player, config);
    }

    public static Set<ResourceLocation> getServerLearnedActiveIds(ServerPlayer player) {
        if (!isLoaded()) {
            return Set.of();
        }
        return EfActiveSkills.getLearnedActiveIds(player);
    }

    public static Set<ResourceLocation> getServerEquippedActiveIds(ServerPlayer player) {
        if (!isLoaded()) {
            return Set.of();
        }
        return EfActiveSkills.getEquippedActiveIds(player);
    }

    public static boolean handleAction(
        ServerPlayer player,
        PlayerProgressionData data,
        ProgressionConfig config,
        ResourceLocation skillId,
        byte action
    ) {
        if (!isLoaded()) {
            return false;
        }
        return EfActiveSkills.handleAction(player, data, config, skillId, action);
    }

    public static void tickCoexistingSkills(ServerPlayer player) {
        if (!isLoaded()) {
            return;
        }
        EfActiveSkills.tickCoexistingSkills(player);
    }

    public static void clearPlayerAuxContainers(UUID playerId) {
        if (!isLoaded() || playerId == null) {
            return;
        }
        EfActiveSkills.clearPlayerAux(playerId);
    }

    public static void clearAllRuntimeState() {
        if (isLoaded()) {
            EfDodgeAndStep.clearAllState();
        }
    }

    public static List<ResourceLocation> getDodgeSoundIds() {
        if (!isLoaded()) {
            return List.of();
        }
        return EfCombatHooks.getDodgeSoundIds();
    }

    public static void executeGodOfWarDodge(ServerPlayer player, boolean isDoubleTap, CompoundTag args) {
        if (!isLoaded() || player == null) {
            return;
        }
        EfDodgeAndStep.executeGodOfWarDodge(player, isDoubleTap, args);
    }

    public static void playGuardBreak(ServerPlayer player) {
        if (!isLoaded() || player == null) {
            return;
        }
        EfCombatHooks.playGuardBreak(player);
    }

    public static boolean isHoldingGuard(ServerPlayer player) {
        return isLoaded() && player != null && EfCombatHooks.isHoldingGuard(player);
    }

    public static void addStamina(ServerPlayer player, float amount) {
        if (isLoaded() && player != null && amount > 0.0f) {
            EfCombatHooks.addStamina(player, amount);
        }
    }

    public static void restoreFullStamina(ServerPlayer player) {
        if (isLoaded() && player != null) {
            EfCombatHooks.restoreFullStamina(player);
        }
    }

    public static boolean consumeStamina(ServerPlayer player, float amount) {
        if (!isLoaded() || player == null || amount <= 0.0f) {
            return true;
        }
        return EfCombatHooks.consumeStamina(player, amount);
    }

    public static void applyNeutralizeStun(LivingEntity target, float seconds) {
        if (isLoaded() && target != null) {
            EfCombatHooks.applyNeutralizeStun(target, seconds);
        }
    }

    public static void applyShortStun(LivingEntity target, float seconds) {
        if (isLoaded() && target != null) {
            EfCombatHooks.applyShortStun(target, seconds);
        }
    }

    public static void applyLongStun(LivingEntity target, float seconds) {
        if (isLoaded() && target != null) {
            EfCombatHooks.applyLongStun(target, seconds);
        }
    }

    public static boolean isStunned(LivingEntity target) {
        return isLoaded() && target != null && EfCombatHooks.isStunned(target);
    }

    public static void playHeavySwingAnimation(ServerPlayer player) {
        if (isLoaded() && player != null) {
            EfCombatHooks.playHeavySwing(player);
        }
    }

    public static void onLichKatanaPerfectParry(ServerPlayer player) {
        if (isLoaded() && player != null) {
            LichKatanaCombat.onPerfectParry(player);
        }
    }
}
