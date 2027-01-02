package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Core progression, bag, curio, dodge, and Lich Katana network payloads.
 * Implemented by ProgressionNetwork so all existing ProgressionNetwork.*Payload references keep working.
 */
public interface ProgressionCorePayloads {
    record CritFeedbackPayload(boolean backstab, float multiplier) implements CustomPacketPayload {
        public static final Type<CritFeedbackPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "crit_feedback"));
        public static final StreamCodec<ByteBuf, CritFeedbackPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, CritFeedbackPayload::backstab,
            ByteBufCodecs.FLOAT, CritFeedbackPayload::multiplier,
            CritFeedbackPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record SyncPayload(CompoundTag dataTag, CompoundTag configTag, String classConfigJson) implements CustomPacketPayload {
        public static final Type<SyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "sync_progression"));
        public static final StreamCodec<ByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, SyncPayload::dataTag,
            ByteBufCodecs.COMPOUND_TAG, SyncPayload::configTag,
            ByteBufCodecs.STRING_UTF8, SyncPayload::classConfigJson,
            SyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record UpgradePassivePayload(String statId, boolean maxOut) implements CustomPacketPayload {
        public static final Type<UpgradePassivePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "upgrade_passive"));
        public static final StreamCodec<ByteBuf, UpgradePassivePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UpgradePassivePayload::statId,
            ByteBufCodecs.BOOL, UpgradePassivePayload::maxOut,
            UpgradePassivePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ActiveSkillActionPayload(ResourceLocation skillId, byte action) implements CustomPacketPayload {
        public static final byte ACTION_UPGRADE = 0;
        public static final byte ACTION_EQUIP = 1;
        public static final byte ACTION_UNEQUIP = 2;
        public static final byte ACTION_UPGRADE_MAGIC = 3;
        public static final Type<ActiveSkillActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "active_skill_action"));
        public static final StreamCodec<ByteBuf, ActiveSkillActionPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, ActiveSkillActionPayload::skillId,
            ByteBufCodecs.BYTE, ActiveSkillActionPayload::action,
            ActiveSkillActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record SaveDevConfigPayload(CompoundTag configTag) implements CustomPacketPayload {
        public static final Type<SaveDevConfigPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "save_dev_config"));
        public static final StreamCodec<ByteBuf, SaveDevConfigPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, SaveDevConfigPayload::configTag,
            SaveDevConfigPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record DevActionPayload(byte action, int amount) implements CustomPacketPayload {
        public static final byte GRANT_PASSIVE_POINTS = 0;
        public static final byte GRANT_ACTIVE_POINTS = 1;
        public static final byte RESET_OWN_RANKS = 2;
        public static final byte GRANT_MAGIC_POINTS = 3;
        public static final byte GRANT_RPG_XP = 4;
        public static final Type<DevActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "dev_action"));
        public static final StreamCodec<ByteBuf, DevActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, DevActionPayload::action,
            ByteBufCodecs.VAR_INT, DevActionPayload::amount,
            DevActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record EquipBuiltInSpellPayload(int slot, ResourceLocation spellId) implements CustomPacketPayload {
        public static final ResourceLocation EMPTY_ID = ResourceLocation.withDefaultNamespace("empty");
        public static final Type<EquipBuiltInSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "equip_builtin_spell"));
        public static final StreamCodec<ByteBuf, EquipBuiltInSpellPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EquipBuiltInSpellPayload::slot,
            ResourceLocation.STREAM_CODEC, EquipBuiltInSpellPayload::spellId,
            EquipBuiltInSpellPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record CastBuiltInSpellPayload(int slot) implements CustomPacketPayload {
        public static final Type<CastBuiltInSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "cast_builtin_spell"));
        public static final StreamCodec<ByteBuf, CastBuiltInSpellPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CastBuiltInSpellPayload::slot,
            CastBuiltInSpellPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ActivateQuenPayload() implements CustomPacketPayload {
        public static final Type<ActivateQuenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "activate_quen"));
        public static final StreamCodec<ByteBuf, ActivateQuenPayload> STREAM_CODEC =
            StreamCodec.unit(new ActivateQuenPayload());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ActivateMageQuenPayload() implements CustomPacketPayload {
        public static final Type<ActivateMageQuenPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "activate_mage_quen"));
        public static final StreamCodec<ByteBuf, ActivateMageQuenPayload> STREAM_CODEC =
            StreamCodec.unit(new ActivateMageQuenPayload());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record CastWeaponAbilityPayload() implements CustomPacketPayload {
        public static final Type<CastWeaponAbilityPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "cast_weapon_ability"));
        public static final StreamCodec<ByteBuf, CastWeaponAbilityPayload> STREAM_CODEC =
            StreamCodec.unit(new CastWeaponAbilityPayload());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record CastHiveCrookSpellPayload(int spellIndex) implements CustomPacketPayload {
        public static final Type<CastHiveCrookSpellPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "cast_hive_crook_spell"));
        public static final StreamCodec<ByteBuf, CastHiveCrookSpellPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CastHiveCrookSpellPayload::spellIndex,
            CastHiveCrookSpellPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record DetachVineFangPayload() implements CustomPacketPayload {
        public static final Type<DetachVineFangPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "detach_vine_fang"));
        public static final StreamCodec<ByteBuf, DetachVineFangPayload> STREAM_CODEC =
            StreamCodec.unit(new DetachVineFangPayload());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record SetDodgeStylePayload(boolean enderstep) implements CustomPacketPayload {
        public static final Type<SetDodgeStylePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "set_dodge_style"));
        public static final StreamCodec<ByteBuf, SetDodgeStylePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, SetDodgeStylePayload::enderstep,
            SetDodgeStylePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ExtraBagClickPayload(int extraSlot, int button, boolean shiftDown) implements CustomPacketPayload {
        public static final Type<ExtraBagClickPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "extra_bag_click"));
        public static final StreamCodec<ByteBuf, ExtraBagClickPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ExtraBagClickPayload::extraSlot,
            ByteBufCodecs.VAR_INT, ExtraBagClickPayload::button,
            ByteBufCodecs.BOOL, ExtraBagClickPayload::shiftDown,
            ExtraBagClickPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ExtraBagActionPayload(int extraSlot, int action, int param) implements CustomPacketPayload {
        public static final int ACTION_DROP_ONE = 0;
        public static final int ACTION_DROP_STACK = 1;
        public static final int ACTION_SWAP_HOTBAR = 2;
        public static final int ACTION_SWAP_OFFHAND = 3;
        public static final int ACTION_DEPOSIT_VANILLA = 4;
        public static final Type<ExtraBagActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "extra_bag_action"));
        public static final StreamCodec<ByteBuf, ExtraBagActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ExtraBagActionPayload::extraSlot,
            ByteBufCodecs.VAR_INT, ExtraBagActionPayload::action,
            ByteBufCodecs.VAR_INT, ExtraBagActionPayload::param,
            ExtraBagActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record CurioSwapPayload(String slotIdentifier, int index, int button) implements CustomPacketPayload {
        public static final Type<CurioSwapPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "curio_swap"));
        public static final StreamCodec<ByteBuf, CurioSwapPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CurioSwapPayload::slotIdentifier,
            ByteBufCodecs.VAR_INT, CurioSwapPayload::index,
            ByteBufCodecs.VAR_INT, CurioSwapPayload::button,
            CurioSwapPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record GodOfWarDodgePayload(boolean isDoubleTap, CompoundTag args) implements CustomPacketPayload {
        public static final Type<GodOfWarDodgePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "gow_dodge"));
        public static final StreamCodec<ByteBuf, GodOfWarDodgePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, GodOfWarDodgePayload::isDoubleTap,
            ByteBufCodecs.COMPOUND_TAG, GodOfWarDodgePayload::args,
            GodOfWarDodgePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record RevolverStancePayload(boolean active) implements CustomPacketPayload {
        public static final Type<RevolverStancePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "revolver_stance"));
        public static final StreamCodec<ByteBuf, RevolverStancePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RevolverStancePayload::active,
            RevolverStancePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record LichStepVfxPayload(int entityId, double startX, double startY, double startZ, double endX, double endY, double endZ) implements CustomPacketPayload {
        public static final Type<LichStepVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_step_vfx"));
        public static final StreamCodec<ByteBuf, LichStepVfxPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public LichStepVfxPayload decode(ByteBuf buf) {
                return new LichStepVfxPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, LichStepVfxPayload val) {
                ByteBufCodecs.VAR_INT.encode(buf, val.entityId());
                ByteBufCodecs.DOUBLE.encode(buf, val.startX());
                ByteBufCodecs.DOUBLE.encode(buf, val.startY());
                ByteBufCodecs.DOUBLE.encode(buf, val.startZ());
                ByteBufCodecs.DOUBLE.encode(buf, val.endX());
                ByteBufCodecs.DOUBLE.encode(buf, val.endY());
                ByteBufCodecs.DOUBLE.encode(buf, val.endZ());
            }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record RevolverShootPayload(boolean charged, float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<RevolverShootPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "revolver_shoot"));
        public static final StreamCodec<ByteBuf, RevolverShootPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, RevolverShootPayload::charged,
            ByteBufCodecs.FLOAT, RevolverShootPayload::yaw,
            ByteBufCodecs.FLOAT, RevolverShootPayload::pitch,
            RevolverShootPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record KatanaBackstabPayload(float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<KatanaBackstabPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "katana_backstab"));
        public static final StreamCodec<ByteBuf, KatanaBackstabPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, KatanaBackstabPayload::yaw,
            ByteBufCodecs.FLOAT, KatanaBackstabPayload::pitch,
            KatanaBackstabPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record RevolverAmmoSyncPayload(int ammo, float reloadProgress) implements CustomPacketPayload {
        public static final Type<RevolverAmmoSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "revolver_ammo_sync"));
        public static final StreamCodec<ByteBuf, RevolverAmmoSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RevolverAmmoSyncPayload::ammo,
            ByteBufCodecs.FLOAT, RevolverAmmoSyncPayload::reloadProgress,
            RevolverAmmoSyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record RevolverShotVfxPayload(boolean charged, double startX, double startY, double startZ, double endX, double endY, double endZ) implements CustomPacketPayload {
        public static final Type<RevolverShotVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "revolver_shot_vfx"));
        public static final StreamCodec<ByteBuf, RevolverShotVfxPayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public RevolverShotVfxPayload decode(ByteBuf buf) {
                return new RevolverShotVfxPayload(
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf),
                    ByteBufCodecs.DOUBLE.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, RevolverShotVfxPayload val) {
                ByteBufCodecs.BOOL.encode(buf, val.charged());
                ByteBufCodecs.DOUBLE.encode(buf, val.startX());
                ByteBufCodecs.DOUBLE.encode(buf, val.startY());
                ByteBufCodecs.DOUBLE.encode(buf, val.startZ());
                ByteBufCodecs.DOUBLE.encode(buf, val.endX());
                ByteBufCodecs.DOUBLE.encode(buf, val.endY());
                ByteBufCodecs.DOUBLE.encode(buf, val.endZ());
            }
        };
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BlackHoleRiftVfxPayload(boolean isEnd, double x, double y, double z, int durationTicks) implements CustomPacketPayload {
        public static final Type<BlackHoleRiftVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "black_hole_rift_vfx"));
        public static final StreamCodec<ByteBuf, BlackHoleRiftVfxPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BlackHoleRiftVfxPayload::isEnd,
            ByteBufCodecs.DOUBLE, BlackHoleRiftVfxPayload::x,
            ByteBufCodecs.DOUBLE, BlackHoleRiftVfxPayload::y,
            ByteBufCodecs.DOUBLE, BlackHoleRiftVfxPayload::z,
            ByteBufCodecs.VAR_INT, BlackHoleRiftVfxPayload::durationTicks,
            BlackHoleRiftVfxPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BackstabStatePayload(int cooldownTicks, int maxCooldownTicks, boolean locked) implements CustomPacketPayload {
        public static final Type<BackstabStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "backstab_state"));
        public static final StreamCodec<ByteBuf, BackstabStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BackstabStatePayload::cooldownTicks,
            ByteBufCodecs.VAR_INT, BackstabStatePayload::maxCooldownTicks,
            ByteBufCodecs.BOOL, BackstabStatePayload::locked,
            BackstabStatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record QuenGuardStatePayload(boolean blocking) implements CustomPacketPayload {
        public static final Type<QuenGuardStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "quen_guard_state"));
        public static final StreamCodec<ByteBuf, QuenGuardStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, QuenGuardStatePayload::blocking,
            QuenGuardStatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
