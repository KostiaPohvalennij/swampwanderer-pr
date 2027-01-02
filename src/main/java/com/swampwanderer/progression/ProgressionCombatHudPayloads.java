package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Combat, HUD, class, boss-weapon, and barrier network payloads.
 * Implemented by ProgressionNetwork so all existing ProgressionNetwork.*Payload references keep working.
 */
public interface ProgressionCombatHudPayloads {
    record DownedStatePayload(int entityId, byte phase, int ticksLeft, float reviveProgress) implements CustomPacketPayload {
        public static final Type<DownedStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "downed_state"));
        public static final StreamCodec<ByteBuf, DownedStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DownedStatePayload::entityId,
            ByteBufCodecs.BYTE, DownedStatePayload::phase,
            ByteBufCodecs.VAR_INT, DownedStatePayload::ticksLeft,
            ByteBufCodecs.FLOAT, DownedStatePayload::reviveProgress,
            DownedStatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ReviveHoldPayload(int targetEntityId, boolean holding) implements CustomPacketPayload {
        public static final Type<ReviveHoldPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "revive_hold"));
        public static final StreamCodec<ByteBuf, ReviveHoldPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ReviveHoldPayload::targetEntityId,
            ByteBufCodecs.BOOL, ReviveHoldPayload::holding,
            ReviveHoldPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record PartySyncPayload(CompoundTag data) implements CustomPacketPayload {
        public static final Type<PartySyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "party_sync"));
        public static final StreamCodec<ByteBuf, PartySyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, PartySyncPayload::data,
            PartySyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ProcHudSyncPayload(CompoundTag data) implements CustomPacketPayload {
        public static final Type<ProcHudSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "proc_hud_sync"));
        public static final StreamCodec<ByteBuf, ProcHudSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.COMPOUND_TAG, ProcHudSyncPayload::data,
            ProcHudSyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record DamageNumberPayload(double x, double y, double z, float amount, byte category, boolean crit) implements CustomPacketPayload {
        public static final Type<DamageNumberPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "damage_number"));
        public static final StreamCodec<ByteBuf, DamageNumberPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, DamageNumberPayload::x,
            ByteBufCodecs.DOUBLE, DamageNumberPayload::y,
            ByteBufCodecs.DOUBLE, DamageNumberPayload::z,
            ByteBufCodecs.FLOAT, DamageNumberPayload::amount,
            ByteBufCodecs.BYTE, DamageNumberPayload::category,
            ByteBufCodecs.BOOL, DamageNumberPayload::crit,
            DamageNumberPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record StaffWheelActionPayload(byte action, int slot, String spellId) implements CustomPacketPayload {
        public static final Type<StaffWheelActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "staff_wheel_action"));
        public static final StreamCodec<ByteBuf, StaffWheelActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, StaffWheelActionPayload::action,
            ByteBufCodecs.VAR_INT, StaffWheelActionPayload::slot,
            ByteBufCodecs.STRING_UTF8, StaffWheelActionPayload::spellId,
            StaffWheelActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record CombatFeelPayload(byte kind, float shake, int hitstopTicks) implements CustomPacketPayload {
        public static final Type<CombatFeelPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "combat_feel"));
        public static final StreamCodec<ByteBuf, CombatFeelPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, CombatFeelPayload::kind,
            ByteBufCodecs.FLOAT, CombatFeelPayload::shake,
            ByteBufCodecs.VAR_INT, CombatFeelPayload::hitstopTicks,
            CombatFeelPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record PostureSyncPayload(int entityId, float posture, float maxPosture, boolean staggered, boolean guardBroken) implements CustomPacketPayload {
        public static final Type<PostureSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "posture_sync"));
        public static final StreamCodec<ByteBuf, PostureSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, PostureSyncPayload::entityId,
            ByteBufCodecs.FLOAT, PostureSyncPayload::posture,
            ByteBufCodecs.FLOAT, PostureSyncPayload::maxPosture,
            ByteBufCodecs.BOOL, PostureSyncPayload::staggered,
            ByteBufCodecs.BOOL, PostureSyncPayload::guardBroken,
            PostureSyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BerserkHeavyPayload(boolean charging) implements CustomPacketPayload {
        public static final Type<BerserkHeavyPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "berserk_heavy"));
        public static final StreamCodec<ByteBuf, BerserkHeavyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BerserkHeavyPayload::charging,
            BerserkHeavyPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record FaithSyncPayload(float faith, float maxFaith) implements CustomPacketPayload {
        public static final Type<FaithSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "faith_sync"));
        public static final StreamCodec<ByteBuf, FaithSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, FaithSyncPayload::faith,
            ByteBufCodecs.FLOAT, FaithSyncPayload::maxFaith,
            FaithSyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record DpsMeterControlPayload(byte action) implements CustomPacketPayload {
        public static final Type<DpsMeterControlPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "dps_meter_control"));
        public static final StreamCodec<ByteBuf, DpsMeterControlPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, DpsMeterControlPayload::action,
            DpsMeterControlPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Dev-only progression control:
     * 0=RESET_ALL, 1=MAX_LEVEL, 2=MAX_ALL_TREES, 3=MAX_TREE, 4=RESET_TREE
     */
    record DevProgressionPayload(byte action, String targetId) implements CustomPacketPayload {
        public static final Type<DevProgressionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "dev_progression"));
        public static final StreamCodec<ByteBuf, DevProgressionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, DevProgressionPayload::action,
            ByteBufCodecs.STRING_UTF8, DevProgressionPayload::targetId,
            DevProgressionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BerserkChargeStatePayload(boolean charging, float progress, int cooldownTicks) implements CustomPacketPayload {
        public static final Type<BerserkChargeStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "berserk_charge_state"));
        public static final StreamCodec<ByteBuf, BerserkChargeStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, BerserkChargeStatePayload::charging,
            ByteBufCodecs.FLOAT, BerserkChargeStatePayload::progress,
            ByteBufCodecs.VAR_INT, BerserkChargeStatePayload::cooldownTicks,
            BerserkChargeStatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record DummyStatsPayload(
        boolean active,
        float lastHit,
        boolean lastHitCrit,
        float totalDamage,
        float durationSec,
        float totalDps,
        float dps5s,
        float maxHit,
        boolean maxHitCrit,
        float normalDamage,
        float spellDamage,
        float weaponAbilityDamage,
        float otherDamage
    ) implements CustomPacketPayload {
        public static final Type<DummyStatsPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "dummy_stats"));

        public static final StreamCodec<ByteBuf, DummyStatsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBoolean(p.active());
                buf.writeFloat(p.lastHit());
                buf.writeBoolean(p.lastHitCrit());
                buf.writeFloat(p.totalDamage());
                buf.writeFloat(p.durationSec());
                buf.writeFloat(p.totalDps());
                buf.writeFloat(p.dps5s());
                buf.writeFloat(p.maxHit());
                buf.writeBoolean(p.maxHitCrit());
                buf.writeFloat(p.normalDamage());
                buf.writeFloat(p.spellDamage());
                buf.writeFloat(p.weaponAbilityDamage());
                buf.writeFloat(p.otherDamage());
            },
            buf -> new DummyStatsPayload(
                buf.readBoolean(),
                buf.readFloat(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat()
            )
        );

        public static DummyStatsPayload inactive() {
            return new DummyStatsPayload(false, 0.0f, false, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, false, 0.0f, 0.0f, 0.0f, 0.0f);
        }

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BloodsandThrownPayload(int entityId, boolean thrown) implements CustomPacketPayload {
        public static final Type<BloodsandThrownPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_thrown"));
        public static final StreamCodec<ByteBuf, BloodsandThrownPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BloodsandThrownPayload::entityId,
            ByteBufCodecs.BOOL, BloodsandThrownPayload::thrown,
            BloodsandThrownPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record BloodsandActionPayload(byte action) implements CustomPacketPayload {
        public static final Type<BloodsandActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "bloodsand_action"));
        public static final StreamCodec<ByteBuf, BloodsandActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, BloodsandActionPayload::action,
            BloodsandActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ElectroshockVfxPayload(int entityId, int durationTicks) implements CustomPacketPayload {
        public static final Type<ElectroshockVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "electroshock_vfx"));
        public static final StreamCodec<ByteBuf, ElectroshockVfxPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ElectroshockVfxPayload::entityId,
            ByteBufCodecs.VAR_INT, ElectroshockVfxPayload::durationTicks,
            ElectroshockVfxPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record YamatoActionPayload(byte action) implements CustomPacketPayload {
        public static final Type<YamatoActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "yamato_action"));
        public static final StreamCodec<ByteBuf, YamatoActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, YamatoActionPayload::action,
            YamatoActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record YamatoStatePayload(int charges, float progress, boolean charging) implements CustomPacketPayload {
        public static final Type<YamatoStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "yamato_state"));
        public static final StreamCodec<ByteBuf, YamatoStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, YamatoStatePayload::charges,
            ByteBufCodecs.FLOAT, YamatoStatePayload::progress,
            ByteBufCodecs.BOOL, YamatoStatePayload::charging,
            YamatoStatePayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record GrabActionPayload(byte action) implements CustomPacketPayload {
        public static final Type<GrabActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "grab_action"));
        public static final StreamCodec<ByteBuf, GrabActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, GrabActionPayload::action,
            GrabActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record GrabStatePayload(
        int holderId,
        int targetId,
        boolean active,
        int totalTicksLeft,
        int windowTicksLeft,
        boolean punched,
        boolean strikeRightHand
    ) implements CustomPacketPayload {
        public static final Type<GrabStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "grab_state"));

        public static final StreamCodec<ByteBuf, GrabStatePayload> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public GrabStatePayload decode(ByteBuf buf) {
                return new GrabStatePayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf)
                );
            }

            @Override
            public void encode(ByteBuf buf, GrabStatePayload p) {
                ByteBufCodecs.VAR_INT.encode(buf, p.holderId());
                ByteBufCodecs.VAR_INT.encode(buf, p.targetId());
                ByteBufCodecs.BOOL.encode(buf, p.active());
                ByteBufCodecs.VAR_INT.encode(buf, p.totalTicksLeft());
                ByteBufCodecs.VAR_INT.encode(buf, p.windowTicksLeft());
                ByteBufCodecs.BOOL.encode(buf, p.punched());
                ByteBufCodecs.BOOL.encode(buf, p.strikeRightHand());
            }
        };

        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record UpgradeClassPerkPayload(String perkId, boolean maxOut) implements CustomPacketPayload {
        public static final Type<UpgradeClassPerkPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "upgrade_class_perk"));
        public static final StreamCodec<ByteBuf, UpgradeClassPerkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UpgradeClassPerkPayload::perkId,
            ByteBufCodecs.BOOL, UpgradeClassPerkPayload::maxOut,
            UpgradeClassPerkPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record ActivateClassSkillPayload(byte slot) implements CustomPacketPayload {
        public static final Type<ActivateClassSkillPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "activate_class_skill"));
        public static final StreamCodec<ByteBuf, ActivateClassSkillPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, ActivateClassSkillPayload::slot,
            ActivateClassSkillPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record SwitchClassSlotPayload(byte slotType, String targetId) implements CustomPacketPayload {
        public static final byte SLOT_CENTER = 0;
        public static final byte SLOT_WARRIOR = 1;
        public static final byte SLOT_MAGE = 2;
        public static final Type<SwitchClassSlotPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "switch_class_slot"));
        public static final StreamCodec<ByteBuf, SwitchClassSlotPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, SwitchClassSlotPayload::slotType,
            ByteBufCodecs.STRING_UTF8, SwitchClassSlotPayload::targetId,
            SwitchClassSlotPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record SetLocationBarrierColorPayload(BlockPos pos, int rgb, boolean connected) implements CustomPacketPayload {
        public static final Type<SetLocationBarrierColorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "set_location_barrier_color"));
        public static final StreamCodec<ByteBuf, SetLocationBarrierColorPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SetLocationBarrierColorPayload::pos,
            ByteBufCodecs.INT, SetLocationBarrierColorPayload::rgb,
            ByteBufCodecs.BOOL, SetLocationBarrierColorPayload::connected,
            SetLocationBarrierColorPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record LichVampirismActionPayload(byte action, int tier) implements CustomPacketPayload {
        public static final Type<LichVampirismActionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_vampirism_action"));
        public static final StreamCodec<ByteBuf, LichVampirismActionPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, LichVampirismActionPayload::action,
            ByteBufCodecs.VAR_INT, LichVampirismActionPayload::tier,
            LichVampirismActionPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    record LichVampirismSyncPayload(boolean armed, boolean swinging, int tier) implements CustomPacketPayload {
        public static final Type<LichVampirismSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "lich_vampirism_sync"));
        public static final StreamCodec<ByteBuf, LichVampirismSyncPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, LichVampirismSyncPayload::armed,
            ByteBufCodecs.BOOL, LichVampirismSyncPayload::swinging,
            ByteBufCodecs.VAR_INT, LichVampirismSyncPayload::tier,
            LichVampirismSyncPayload::new
        );
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
