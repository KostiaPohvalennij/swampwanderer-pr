package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightSkillBridge;
import io.netty.buffer.ByteBuf;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Network payload definitions, registration, permission checks, and server->client sync.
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
        public static final byte ACTION_UPGRADE_MAGIC = 3;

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
        public static final byte GRANT_MAGIC_POINTS = 3;
        public static final byte GRANT_RPG_XP = 4;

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

    public record EquipBuiltInSpellPayload(int slot, ResourceLocation spellId) implements CustomPacketPayload {
        public static final ResourceLocation EMPTY_ID = ResourceLocation.withDefaultNamespace("empty");
        public static final Type<EquipBuiltInSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "equip_builtin_spell"));

        public static final StreamCodec<ByteBuf, EquipBuiltInSpellPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            EquipBuiltInSpellPayload::slot,
            ResourceLocation.STREAM_CODEC,
            EquipBuiltInSpellPayload::spellId,
            EquipBuiltInSpellPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CastBuiltInSpellPayload(int slot) implements CustomPacketPayload {
        public static final Type<CastBuiltInSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "cast_builtin_spell"));

        public static final StreamCodec<ByteBuf, CastBuiltInSpellPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            CastBuiltInSpellPayload::slot,
            CastBuiltInSpellPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ActivateQuenPayload() implements CustomPacketPayload {
        public static final Type<ActivateQuenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "activate_quen"));

        public static final StreamCodec<ByteBuf, ActivateQuenPayload> STREAM_CODEC =
            StreamCodec.unit(new ActivateQuenPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CastWeaponAbilityPayload() implements CustomPacketPayload {
        public static final Type<CastWeaponAbilityPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "cast_weapon_ability"));

        public static final StreamCodec<ByteBuf, CastWeaponAbilityPayload> STREAM_CODEC =
            StreamCodec.unit(new CastWeaponAbilityPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record DetachVineFangPayload() implements CustomPacketPayload {
        public static final Type<DetachVineFangPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "detach_vine_fang"));

        public static final StreamCodec<ByteBuf, DetachVineFangPayload> STREAM_CODEC =
            StreamCodec.unit(new DetachVineFangPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetDodgeStylePayload(boolean enderstep) implements CustomPacketPayload {
        public static final Type<SetDodgeStylePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "set_dodge_style"));

        public static final StreamCodec<ByteBuf, SetDodgeStylePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            SetDodgeStylePayload::enderstep,
            SetDodgeStylePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record ExtraBagClickPayload(int extraSlot, int button, boolean shiftDown) implements CustomPacketPayload {
        public static final Type<ExtraBagClickPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "extra_bag_click"));

        public static final StreamCodec<ByteBuf, ExtraBagClickPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            ExtraBagClickPayload::extraSlot,
            ByteBufCodecs.VAR_INT,
            ExtraBagClickPayload::button,
            ByteBufCodecs.BOOL,
            ExtraBagClickPayload::shiftDown,
            ExtraBagClickPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record CurioSwapPayload(String slotIdentifier, int index, int button) implements CustomPacketPayload {
        public static final Type<CurioSwapPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "curio_swap"));

        public static final StreamCodec<ByteBuf, CurioSwapPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            CurioSwapPayload::slotIdentifier,
            ByteBufCodecs.VAR_INT,
            CurioSwapPayload::index,
            ByteBufCodecs.VAR_INT,
            CurioSwapPayload::button,
            CurioSwapPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record GodOfWarDodgePayload(boolean isDoubleTap, CompoundTag args) implements CustomPacketPayload {
        public static final Type<GodOfWarDodgePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "gow_dodge"));

        public static final StreamCodec<ByteBuf, GodOfWarDodgePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            GodOfWarDodgePayload::isDoubleTap,
            ByteBufCodecs.COMPOUND_TAG,
            GodOfWarDodgePayload::args,
            GodOfWarDodgePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record UpgradeSpecNodePayload(byte target) implements CustomPacketPayload {
        public static final byte TARGET_BASE = 0;
        public static final byte TARGET_SUBCLASS = 1;
        public static final byte TARGET_BRIDGE = 2;

        public static final Type<UpgradeSpecNodePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "upgrade_spec_node"));

        public static final StreamCodec<ByteBuf, UpgradeSpecNodePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE,
            UpgradeSpecNodePayload::target,
            UpgradeSpecNodePayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SelectSpecializationPayload(String baseId, String subclassId) implements CustomPacketPayload {
        public static final Type<SelectSpecializationPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "select_specialization"));

        public static final StreamCodec<ByteBuf, SelectSpecializationPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            SelectSpecializationPayload::baseId,
            ByteBufCodecs.STRING_UTF8,
            SelectSpecializationPayload::subclassId,
            SelectSpecializationPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetLocationBarrierColorPayload(BlockPos pos, int rgb, boolean connected) implements CustomPacketPayload {
        public static final Type<SetLocationBarrierColorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "set_location_barrier_color"));

        public static final StreamCodec<ByteBuf, SetLocationBarrierColorPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SetLocationBarrierColorPayload::pos,
            ByteBufCodecs.INT,
            SetLocationBarrierColorPayload::rgb,
            ByteBufCodecs.BOOL,
            SetLocationBarrierColorPayload::connected,
            SetLocationBarrierColorPayload::new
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
            (payload, ctx) -> {
                if (FMLEnvironment.dist.isClient()) {
                    com.swampwanderer.client.ProgressionClientPayloadHandler.handleSync(payload, ctx);
                }
            }
        );
        registrar.playToServer(
            UpgradePassivePayload.TYPE,
            UpgradePassivePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleUpgradePassive(serverPlayer, payload.statId());
                }
            })
        );
        registrar.playToServer(
            ActiveSkillActionPayload.TYPE,
            ActiveSkillActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleActiveSkillAction(serverPlayer, payload.skillId(), payload.action());
                }
            })
        );
        registrar.playToServer(
            SaveDevConfigPayload.TYPE,
            SaveDevConfigPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer && canUseDevMenu(serverPlayer)) {
                    ProgressionServerHandlers.handleSaveDevConfig(serverPlayer, payload.configTag());
                }
            })
        );
        registrar.playToServer(
            DevActionPayload.TYPE,
            DevActionPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer && canUseDevMenu(serverPlayer)) {
                    ProgressionServerHandlers.handleDevAction(serverPlayer, payload.action(), payload.amount());
                }
            })
        );
        registrar.playToServer(
            EquipBuiltInSpellPayload.TYPE,
            EquipBuiltInSpellPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleEquipBuiltInSpell(serverPlayer, payload.slot(), payload.spellId());
                }
            })
        );
        registrar.playToServer(
            CastBuiltInSpellPayload.TYPE,
            CastBuiltInSpellPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleCastBuiltInSpell(serverPlayer, payload.slot());
                }
            })
        );
        registrar.playToServer(
            ActivateQuenPayload.TYPE,
            ActivateQuenPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleActivateQuen(serverPlayer);
                }
            })
        );
        registrar.playToServer(
            CastWeaponAbilityPayload.TYPE,
            CastWeaponAbilityPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleCastWeaponAbility(serverPlayer);
                }
            })
        );
        registrar.playToServer(
            DetachVineFangPayload.TYPE,
            DetachVineFangPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleDetachVineFang(serverPlayer);
                }
            })
        );
        registrar.playToServer(
            SetDodgeStylePayload.TYPE,
            SetDodgeStylePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleSetDodgeStyle(serverPlayer, payload.enderstep());
                }
            })
        );
        registrar.playToServer(
            ExtraBagClickPayload.TYPE,
            ExtraBagClickPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleExtraBagClick(serverPlayer, payload.extraSlot(), payload.button(), payload.shiftDown());
                }
            })
        );
        registrar.playToServer(
            CurioSwapPayload.TYPE,
            CurioSwapPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleCurioSwap(serverPlayer, payload.slotIdentifier(), payload.index(), payload.button());
                }
            })
        );
        registrar.playToServer(
            GodOfWarDodgePayload.TYPE,
            GodOfWarDodgePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleGodOfWarDodge(serverPlayer, payload.isDoubleTap(), payload.args());
                }
            })
        );
        registrar.playToServer(
            SetLocationBarrierColorPayload.TYPE,
            SetLocationBarrierColorPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleSetLocationBarrierColor(serverPlayer, payload.pos(), payload.rgb(), payload.connected());
                }
            })
        );
        registrar.playToServer(
            SelectSpecializationPayload.TYPE,
            SelectSpecializationPayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleSelectSpecialization(serverPlayer, payload.baseId(), payload.subclassId());
                }
            })
        );
        registrar.playToServer(
            UpgradeSpecNodePayload.TYPE,
            UpgradeSpecNodePayload.STREAM_CODEC,
            (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer serverPlayer) {
                    ProgressionServerHandlers.handleUpgradeSpecNode(serverPlayer, payload.target());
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
        CompoundTag dataTag = data.writeSyncTag(learned, equipped, player.registryAccess());
        CompoundTag configTag = ProgressionConfigManager.get().toTag();
        PacketDistributor.sendToPlayer(player, new SyncPayload(dataTag, configTag));
    }
}
