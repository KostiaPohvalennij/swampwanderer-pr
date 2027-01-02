package com.swampwanderer.progression;

import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Facade & registrar for SwampWanderer network payloads.
 * Payloads live in ProgressionCorePayloads / ProgressionCombatHudPayloads;
 * server handler logic lives in ProgressionServerHandlers.
 */
public final class ProgressionNetwork implements ProgressionCorePayloads, ProgressionCombatHudPayloads {
    private ProgressionNetwork() {}

    public static void clearPlayerRateLimits(UUID playerId) {
        ProgressionServerHandlers.clearPlayerRateLimits(playerId);
    }

    public static void clearAllRateLimits() {
        ProgressionServerHandlers.clearAllRateLimits();
    }

    public static void sendCritFeedback(ServerPlayer player, boolean backstab, float multiplier) {
        if (player != null) {
            com.swampwanderer.combat.DummyDamageMeter.recordPlayerCrit(player);
            PacketDistributor.sendToPlayer(player, new CritFeedbackPayload(backstab, multiplier));
        }
    }

    public static void sendCombatFeel(ServerPlayer player, byte kind, float shake, int hitstopTicks) {
        if (player != null) {
            PacketDistributor.sendToPlayer(player, new CombatFeelPayload(kind, shake, hitstopTicks));
        }
    }

    public static boolean canUseDevMenu(Player player) {
        if (player == null) {
            return false;
        }
        if (player.hasPermissions(2)) {
            return true;
        }
        if (player.level().isClientSide) {
            return player.isCreative();
        }
        return player.getServer() != null
            && player.getServer().isSingleplayerOwner(player.getGameProfile())
            && player.isCreative();
    }

    public static void syncTo(ServerPlayer player) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        Set<ResourceLocation> learned = EpicFightSkillBridge.getServerLearnedActiveIds(player);
        Set<ResourceLocation> equipped = EpicFightSkillBridge.getServerEquippedActiveIds(player);
        CompoundTag dataTag = data.writeSyncTag(learned, equipped, player.registryAccess());
        CompoundTag configTag = ProgressionConfigManager.get().toTag();
        String classConfigJson = com.swampwanderer.classes.ClassConfigManager.get().toJson();
        PacketDistributor.sendToPlayer(player, new SyncPayload(dataTag, configTag, classConfigJson));
        com.swampwanderer.classes.MonkFaithSystem.syncToClient(player);
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToClient(
            SyncPayload.TYPE, SyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    com.swampwanderer.client.ProgressionClientPayloadHandler.handleSync(payload, ctx);
                }
            }
        );
        registrar.playToClient(
            LichStepVfxPayload.TYPE, LichStepVfxPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichShadowVfxRenderer.addStepTrail(
                        payload.entityId(),
                        payload.startX(), payload.startY(), payload.startZ(),
                        payload.endX(), payload.endY(), payload.endZ()
                    ));
                }
            }
        );
        registrar.playToClient(
            RevolverAmmoSyncPayload.TYPE, RevolverAmmoSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichShadowVfxRenderer.setClientAmmo(payload.ammo(), payload.reloadProgress()));
                }
            }
        );
        registrar.playToClient(
            RevolverShotVfxPayload.TYPE, RevolverShotVfxPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichShadowVfxRenderer.addShotBeam(
                        payload.charged(),
                        payload.startX(), payload.startY(), payload.startZ(),
                        payload.endX(), payload.endY(), payload.endZ()
                    ));
                }
            }
        );
        registrar.playToClient(
            BlackHoleRiftVfxPayload.TYPE, BlackHoleRiftVfxPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichShadowVfxRenderer.addBlackHoleRift(
                        payload.isEnd(),
                        payload.x(), payload.y(), payload.z(),
                        payload.durationTicks()
                    ));
                }
            }
        );
        registrar.playToClient(
            BackstabStatePayload.TYPE, BackstabStatePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichShadowVfxRenderer.setBackstabState(
                        payload.cooldownTicks(), payload.maxCooldownTicks(), payload.locked()
                    ));
                }
            }
        );
        registrar.playToClient(
            CritFeedbackPayload.TYPE, CritFeedbackPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    com.swampwanderer.client.ProgressionClientPayloadHandler.handleCritFeedback(payload, ctx);
                }
            }
        );
        registrar.playToServer(
            UpgradePassivePayload.TYPE, UpgradePassivePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    ProgressionServerHandlers.handleUpgradePassive(sp, payload.statId(), payload.maxOut());
                }
            })
        );
        registrar.playToServer(
            ActiveSkillActionPayload.TYPE, ActiveSkillActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    ProgressionServerHandlers.handleActiveSkillAction(sp, payload.skillId(), payload.action());
                }
            })
        );
        registrar.playToServer(
            SaveDevConfigPayload.TYPE, SaveDevConfigPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && canUseDevMenu(sp) && payload.configTag() != null) {
                    ProgressionConfigManager.get().fromTag(payload.configTag());
                    ProgressionConfigManager.applyAndSyncAll(sp.getServer());
                }
            })
        );
        registrar.playToServer(
            DevActionPayload.TYPE, DevActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && canUseDevMenu(sp)) {
                    ProgressionServerHandlers.handleDevAction(sp, payload.action(), payload.amount());
                }
            })
        );
        registrar.playToServer(
            EquipBuiltInSpellPayload.TYPE, EquipBuiltInSpellPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    ProgressionServerHandlers.handleEquipBuiltInSpell(sp, payload.slot(), payload.spellId());
                }
            })
        );
        registrar.playToServer(
            CastBuiltInSpellPayload.TYPE, CastBuiltInSpellPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    PlayerProgressionData pData = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION);
                    int maxSlots = pData.getUnlockedSpellSlotCount(ProgressionConfigManager.get());
                    if (payload.slot() >= 0 && payload.slot() < maxSlots) {
                        pData.setSelectedSpellSlot(payload.slot());
                    }
                    IronsSpellbooksCompat.castBuiltInSlot(sp, payload.slot());
                }
            })
        );
        registrar.playToServer(
            ActivateQuenPayload.TYPE, ActivateQuenPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    ProgressionEvents.activateQuen(sp);
                }
            })
        );
        registrar.playToServer(
            ActivateMageQuenPayload.TYPE, ActivateMageQuenPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    com.swampwanderer.combat.MageQuenSystem.activate(sp);
                }
            })
        );
        registrar.playToServer(
            CastWeaponAbilityPayload.TYPE, CastWeaponAbilityPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    IronsSpellbooksCompat.castWeaponRootSpell(sp);
                }
            })
        );
        registrar.playToServer(
            CastHiveCrookSpellPayload.TYPE, CastHiveCrookSpellPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    IronsSpellbooksCompat.castHiveCrookSpell(sp, payload.spellIndex());
                }
            })
        );
        registrar.playToServer(
            DetachVineFangPayload.TYPE, DetachVineFangPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    ProgressionServerHandlers.handleDetachVineFang(sp);
                }
            })
        );
        registrar.playToServer(
            SetDodgeStylePayload.TYPE, SetDodgeStylePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    ProgressionServerHandlers.handleSetDodgeStyle(sp, payload.enderstep());
                }
            })
        );
        registrar.playToServer(
            ExtraBagClickPayload.TYPE, ExtraBagClickPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleExtraBagClick(sp, payload.extraSlot(), payload.button(), payload.shiftDown());
                }
            })
        );
        registrar.playToServer(
            ExtraBagActionPayload.TYPE, ExtraBagActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleExtraBagAction(sp, payload.extraSlot(), payload.action(), payload.param());
                }
            })
        );
        registrar.playToServer(
            CurioSwapPayload.TYPE, CurioSwapPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleCurioSwap(sp, payload.slotIdentifier(), payload.index(), payload.button());
                }
            })
        );
        registrar.playToServer(
            GodOfWarDodgePayload.TYPE, GodOfWarDodgePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    EpicFightSkillBridge.executeGodOfWarDodge(sp, payload.isDoubleTap(), payload.args());
                }
            })
        );
        registrar.playToServer(
            RevolverStancePayload.TYPE, RevolverStancePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleRevolverStance(sp, payload.active());
                }
            })
        );
        registrar.playToServer(
            RevolverShootPayload.TYPE, RevolverShootPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    ProgressionServerHandlers.handleRevolverShoot(sp, payload.charged(), payload.yaw(), payload.pitch());
                }
            })
        );
        registrar.playToServer(
            KatanaBackstabPayload.TYPE, KatanaBackstabPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    com.swampwanderer.compat.LichKatanaCombat.handleBackstabStrike(sp, payload.yaw(), payload.pitch());
                }
            })
        );
        registrar.playToServer(
            QuenGuardStatePayload.TYPE, QuenGuardStatePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleQuenGuardState(sp, payload.blocking());
                }
            })
        );
        registrar.playToServer(
            SetLocationBarrierColorPayload.TYPE, SetLocationBarrierColorPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) {
                    ProgressionServerHandlers.handleSetLocationBarrierColor(sp, payload.pos(), payload.rgb(), payload.connected());
                }
            })
        );
        registrar.playToServer(
            UpgradeClassPerkPayload.TYPE, UpgradeClassPerkPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    ProgressionServerHandlers.handleUpgradeClassPerk(sp, payload.perkId(), payload.maxOut());
                }
            })
        );
        registrar.playToServer(
            ActivateClassSkillPayload.TYPE, ActivateClassSkillPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    com.swampwanderer.classes.ClassActiveSkillsHandler.handleActivate(sp, payload.slot());
                }
            })
        );
        registrar.playToServer(
            SwitchClassSlotPayload.TYPE, SwitchClassSlotPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    ProgressionServerHandlers.handleSwitchClassSlot(sp, payload.slotType(), payload.targetId());
                }
            })
        );
        registrar.playToServer(
            GrabActionPayload.TYPE, GrabActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp
                        && (payload.action() == com.swampwanderer.combat.GrabCombatSystem.ACTION_RELEASE
                            || ProgressionServerHandlers.canActInCombat(sp))) {
                    com.swampwanderer.combat.GrabCombatSystem.handleAction(sp, payload.action());
                }
            })
        );
        registrar.playToClient(
            GrabStatePayload.TYPE, GrabStatePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.GrabClientHandler.handleStatePacket(
                        payload.holderId(), payload.targetId(), payload.active(),
                        payload.totalTicksLeft(), payload.windowTicksLeft(),
                        payload.punched(), payload.strikeRightHand()
                    ));
                }
            }
        );
        registrar.playToServer(
            YamatoActionPayload.TYPE, YamatoActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && ProgressionServerHandlers.canActInCombat(sp)) {
                    com.swampwanderer.combat.ChimeraYamatoCombat.handleAction(sp, payload.action());
                }
            })
        );
        registrar.playToClient(
            YamatoStatePayload.TYPE, YamatoStatePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.ChimeraYamatoClientHandler.handleStatePacket(
                        payload.charges(), payload.progress(), payload.charging()
                    ));
                }
            }
        );
        registrar.playToClient(
            ElectroshockVfxPayload.TYPE, ElectroshockVfxPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.ChimeraYamatoClientHandler.handleElectroshockPacket(
                        payload.entityId(), payload.durationTicks()
                    ));
                }
            }
        );
        registrar.playToServer(
            BloodsandActionPayload.TYPE, BloodsandActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp
                        && sp.isAlive()
                        && !sp.isSpectator()
                        && !ProgressionServerHandlers.isDownedBlocked(sp)
                        && !com.swampwanderer.combat.GrabCombatSystem.isGrabbed(sp)) {
                    com.swampwanderer.combat.BloodsandBastionCombat.handleAction(sp, payload.action());
                }
            })
        );
        registrar.playToClient(
            BloodsandThrownPayload.TYPE, BloodsandThrownPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.BloodsandBastionClientHandler.handleThrownPacket(
                        payload.entityId(), payload.thrown()
                    ));
                }
            }
        );
        registrar.playToClient(
            DummyStatsPayload.TYPE, DummyStatsPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.DummyDamageHudOverlay.handleStatsPacket(payload));
                }
            }
        );
        registrar.playToClient(
            CombatFeelPayload.TYPE, CombatFeelPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.CombatFeelClientHandler.handleCombatFeelPacket(payload));
                }
            }
        );
        registrar.playToClient(
            PostureSyncPayload.TYPE, PostureSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.CombatFeelClientHandler.handlePosturePacket(payload));
                }
            }
        );
        registrar.playToServer(
            BerserkHeavyPayload.TYPE, BerserkHeavyPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp
                        && (!payload.charging() || ProgressionServerHandlers.canActInCombat(sp))) {
                    com.swampwanderer.combat.BerserkHeavyAttackSystem.handleChargeInput(sp, payload.charging());
                }
            })
        );
        registrar.playToClient(
            BerserkChargeStatePayload.TYPE, BerserkChargeStatePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.CombatFeelClientHandler.handleBerserkChargePacket(payload));
                }
            }
        );
        registrar.playToServer(
            StaffWheelActionPayload.TYPE, StaffWheelActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    if (payload.spellId() != null && payload.spellId().length() > 128) {
                        return;
                    }
                    IronsSpellbooksCompat.handleStaffWheelAction(sp, payload.action(), payload.slot(), payload.spellId());
                }
            })
        );
        registrar.playToClient(
            DownedStatePayload.TYPE, DownedStatePayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.SwampHudOverlay.handleDownedState(payload));
                }
            }
        );
        registrar.playToServer(
            ReviveHoldPayload.TYPE, ReviveHoldPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp
                        && (!payload.holding() || ProgressionServerHandlers.canActInCombat(sp))) {
                    com.swampwanderer.combat.CoopDownedSystem.handleReviveHoldInput(sp, payload.targetEntityId(), payload.holding());
                }
            })
        );
        registrar.playToClient(
            PartySyncPayload.TYPE, PartySyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.SwampHudOverlay.handlePartySync(payload.data()));
                }
            }
        );
        registrar.playToClient(
            ProcHudSyncPayload.TYPE, ProcHudSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.SwampHudOverlay.handleProcSync(payload.data()));
                }
            }
        );
        registrar.playToServer(
            LichVampirismActionPayload.TYPE, LichVampirismActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && !ProgressionServerHandlers.isDownedBlocked(sp)) {
                    com.swampwanderer.combat.LichVampirismSystem.handleAction(sp, payload.action(), payload.tier());
                }
            })
        );
        registrar.playToClient(
            LichVampirismSyncPayload.TYPE, LichVampirismSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.LichVampirismClientHandler.handleSyncPacket(
                        payload.armed(), payload.swinging(), payload.tier()
                    ));
                }
            }
        );
        registrar.playToClient(
            DamageNumberPayload.TYPE, DamageNumberPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.FloatingDamageRenderer.handleDamageNumber(payload));
                }
            }
        );
        registrar.playToClient(
            FaithSyncPayload.TYPE, FaithSyncPayload.STREAM_CODEC,
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    ctx.enqueueWork(() -> com.swampwanderer.client.ProgressionClientState.handleFaithSync(payload.faith(), payload.maxFaith()));
                }
            }
        );
        registrar.playToServer(
            DpsMeterControlPayload.TYPE, DpsMeterControlPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) {
                    if (payload.action() == 2) {
                        com.swampwanderer.combat.DummyDamageMeter.manualReset(sp);
                    } else {
                        com.swampwanderer.combat.DummyDamageMeter.setDevDpsEnabled(sp, payload.action() == 1);
                    }
                }
            })
        );
        registrar.playToServer(
            DevProgressionPayload.TYPE, DevProgressionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && !sp.isSpectator() && canUseDevMenu(sp)) {
                    handleDevProgression(sp, payload.action(), payload.targetId());
                }
            })
        );
    }

    private static void handleDevProgression(ServerPlayer sp, byte action, String targetId) {
        PlayerProgressionData data = sp.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        com.swampwanderer.classes.PlayerClassData cd = data.getClassData();
        com.swampwanderer.classes.ClassConfig classCfg = com.swampwanderer.classes.ClassConfigManager.get();
        ProgressionConfig progCfg = ProgressionConfigManager.get();
        int maxLv = Math.max(1, classCfg.maxRpgLevel);
        String id = targetId == null ? "" : targetId.trim().toLowerCase(java.util.Locale.ROOT);

        switch (action) {
            case 0 -> { // RESET_ALL
                data.setRpgLevel(1);
                data.setRpgXp(0);
                data.setSkillPoints(0);
                for (PassiveStat stat : PassiveStat.values()) {
                    data.setPassiveRank(stat, 0);
                }
                for (com.swampwanderer.classes.ClassPerk perk : com.swampwanderer.classes.ClassPerk.values()) {
                    cd.setPerkRank(perk.id(), 0);
                }
                cd.setCenterClass(null);
                cd.setWarriorSubclass(null);
                cd.setMageSubclass(null);
                cd.setFaith(0.0f);
            }
            case 1 -> { // MAX_LEVEL
                data.setRpgLevel(maxLv);
                data.setRpgXp(0);
                int minPts = maxLv * Math.max(0, classCfg.skillPointsPerLevel);
                if (data.getSkillPoints() < minPts) {
                    data.setSkillPoints(minPts);
                }
            }
            case 2 -> { // MAX_ALL_TREES
                data.setRpgLevel(maxLv);
                data.setRpgXp(0);
                for (PassiveStat stat : PassiveStat.values()) {
                    data.setPassiveRank(stat, progCfg.getPassiveRule(stat).maxLevel());
                }
                for (com.swampwanderer.classes.ClassPerk perk : com.swampwanderer.classes.ClassPerk.values()) {
                    cd.setPerkRank(perk.id(), perk.maxRank());
                }
            }
            case 3 -> { // MAX_TREE
                if ("passives".equals(id)) {
                    for (PassiveStat stat : PassiveStat.values()) {
                        data.setPassiveRank(stat, progCfg.getPassiveRule(stat).maxLevel());
                    }
                } else {
                    for (com.swampwanderer.classes.ClassPerk perk : com.swampwanderer.classes.ClassPerk.values()) {
                        if (perk.treeId().equals(id)) {
                            cd.setPerkRank(perk.id(), perk.maxRank());
                        }
                    }
                }
            }
            case 4 -> { // RESET_TREE
                if ("passives".equals(id)) {
                    for (PassiveStat stat : PassiveStat.values()) {
                        data.setPassiveRank(stat, 0);
                    }
                } else {
                    for (com.swampwanderer.classes.ClassPerk perk : com.swampwanderer.classes.ClassPerk.values()) {
                        if (perk.treeId().equals(id)) {
                            cd.setPerkRank(perk.id(), 0);
                        }
                    }
                }
            }
            case 5 -> { // SET_LEVEL (+ grant matching skill points)
                int target;
                try {
                    target = Integer.parseInt(id);
                } catch (NumberFormatException ignored) {
                    return;
                }
                target = Math.max(1, Math.min(maxLv, target));
                data.setRpgLevel(target);
                data.setRpgXp(0);
                data.setSkillPoints(target * Math.max(0, classCfg.skillPointsPerLevel));
            }
            default -> {
                return;
            }
        }
        ProgressionConfigManager.applyToPlayer(sp);
        com.swampwanderer.classes.MonkFaithSystem.syncDynamicMaxFaithModifiers(sp);
        syncTo(sp);
    }
}
