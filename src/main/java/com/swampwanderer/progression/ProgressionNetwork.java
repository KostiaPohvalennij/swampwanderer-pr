package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.ProgressionClientState;
import com.swampwanderer.compat.EpicFightSkillBridge;
import io.netty.buffer.ByteBuf;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Network payloads and handlers for syncing progression state, category points, and Dev Menu rules.
 */
public final class ProgressionNetwork {
    private ProgressionNetwork() {}

    public record SyncPayload(CompoundTag dataTag, CompoundTag configTag) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "sync_progression"));

        public static final StreamCodec<ByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG,
            SyncPayload::dataTag,
            ByteBufCodecs.COMPOUND_TAG,
            SyncPayload::configTag,
            SyncPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record UpgradePassivePayload(String statId) implements CustomPacketPayload {
        public static final Type<UpgradePassivePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "upgrade_passive"));

        public static final StreamCodec<ByteBuf, UpgradePassivePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            UpgradePassivePayload::statId,
            UpgradePassivePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ActiveSkillActionPayload(ResourceLocation skillId, byte action) implements CustomPacketPayload {
        public static final byte ACTION_UPGRADE = 0;
        public static final byte ACTION_EQUIP = 1;
        public static final byte ACTION_UNEQUIP = 2;

        public static final Type<ActiveSkillActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "active_skill_action"));

        public static final StreamCodec<ByteBuf, ActiveSkillActionPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC,
            ActiveSkillActionPayload::skillId,
            ByteBufCodecs.BYTE,
            ActiveSkillActionPayload::action,
            ActiveSkillActionPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SaveDevConfigPayload(CompoundTag configTag) implements CustomPacketPayload {
        public static final Type<SaveDevConfigPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "save_dev_config"));

        public static final StreamCodec<ByteBuf, SaveDevConfigPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG,
            SaveDevConfigPayload::configTag,
            SaveDevConfigPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DevActionPayload(byte action, int amount) implements CustomPacketPayload {
        public static final byte GRANT_PASSIVE_POINTS = 0;
        public static final byte GRANT_ACTIVE_POINTS = 1;
        public static final byte RESET_OWN_RANKS = 2;

        public static final Type<DevActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "dev_action"));

        public static final StreamCodec<ByteBuf, DevActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE,
            DevActionPayload::action,
            ByteBufCodecs.VAR_INT,
            DevActionPayload::amount,
            DevActionPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToClient(
            SyncPayload.TYPE,
            SyncPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> ProgressionClientState.applySync(payload.dataTag(), payload.configTag()))
        );
        registrar.playToServer(
            UpgradePassivePayload.TYPE,
            UpgradePassivePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    handleUpgradePassive(serverPlayer, payload.statId());
                }
            })
        );
        registrar.playToServer(
            ActiveSkillActionPayload.TYPE,
            ActiveSkillActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    handleActiveSkillAction(serverPlayer, payload.skillId(), payload.action());
                }
            })
        );
        registrar.playToServer(
            SaveDevConfigPayload.TYPE,
            SaveDevConfigPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer && canUseDevMenu(serverPlayer)) {
                    ProgressionConfigManager.get().fromTag(payload.configTag());
                    ProgressionConfigManager.applyAndSyncAll(serverPlayer.getServer());
                }
            })
        );
        registrar.playToServer(
            DevActionPayload.TYPE,
            DevActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer && canUseDevMenu(serverPlayer)) {
                    handleDevAction(serverPlayer, payload.action(), payload.amount());
                }
            })
        );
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
        return player.getServer() != null && player.getServer().isSingleplayer() && player.isCreative();
    }

    public static void syncTo(ServerPlayer player) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        Set<ResourceLocation> learned = EpicFightSkillBridge.getServerLearnedActiveIds(player);
        Set<ResourceLocation> equipped = EpicFightSkillBridge.getServerEquippedActiveIds(player);
        CompoundTag dataTag = data.writeSyncTag(learned, equipped);
        CompoundTag configTag = ProgressionConfigManager.get().toTag();
        PacketDistributor.sendToPlayer(player, new SyncPayload(dataTag, configTag));
    }

    private static void handleUpgradePassive(ServerPlayer player, String statId) {
        PassiveStat stat = PassiveStat.byId(statId);
        if (stat == null) {
            return;
        }
        ProgressionConfig config = ProgressionConfigManager.get();
        ProgressionConfig.PassiveRule rule = config.getPassiveRule(stat);
        if (!rule.enabled()) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        int currentRank = Math.min(data.getPassiveRank(stat), rule.maxLevel());
        if (currentRank >= rule.maxLevel()) {
            return;
        }
        int cost = rule.pointCost();
        if (data.getPassivePoints() < cost) {
            return;
        }
        data.addPassivePoints(-cost);
        data.setPassiveRank(stat, currentRank + 1);
        data.applyAttributes(player, config);
        syncTo(player);
    }

    private static void handleActiveSkillAction(ServerPlayer player, ResourceLocation skillId, byte action) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        ProgressionConfig config = ProgressionConfigManager.get();
        if (EpicFightSkillBridge.handleAction(player, data, config, skillId, action)) {
            syncTo(player);
        }
    }

    private static void handleDevAction(ServerPlayer player, byte action, int amount) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        int clamped = Math.max(0, Math.min(1000, amount));
        if (action == DevActionPayload.GRANT_PASSIVE_POINTS) {
            data.addPassivePoints(clamped);
        } else if (action == DevActionPayload.GRANT_ACTIVE_POINTS) {
            data.addActivePoints(clamped);
        } else if (action == DevActionPayload.RESET_OWN_RANKS) {
            data.resetAllRanks();
            data.setPassivePoints(0);
            data.setActivePoints(0);
            ProgressionConfigManager.applyToPlayer(player);
        } else {
            return;
        }
        syncTo(player);
    }
}
