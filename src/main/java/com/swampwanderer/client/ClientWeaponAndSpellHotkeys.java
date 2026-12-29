package com.swampwanderer.client;

import com.swampwanderer.classes.ClassConfigManager;
import com.swampwanderer.classes.ClassStatCalculator;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.entity.VineFangProjectileEntity;
import com.swampwanderer.item.ChimeraYamatoItem;
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import com.swampwanderer.progression.ProgressionCorePayloads.CastBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionEvents;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Post-tick client hotkey handler for progression/dev screens, VineFang projectile steering,
 * throttled Assassin backstab indicator scan, radial staff/crook/spell wheels, and spell slot keys.
 */
final class ClientWeaponAndSpellHotkeys {
    private static final Map<Integer, Byte> CLIENT_VINE_FANG_HIDDEN_MASK = new HashMap<>();
    private static boolean cachedBackstabIndicator = false;

    private ClientWeaponAndSpellHotkeys() {}

    static byte getClientVineFangHiddenMask(int entityId) {
        return CLIENT_VINE_FANG_HIDDEN_MASK.getOrDefault(entityId, (byte) 0);
    }

    static boolean cachedBackstabIndicator() {
        return cachedBackstabIndicator;
    }

    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        while (InventoryTabsHandler.OPEN_PROGRESSION_KEY.consumeClick()) {
            if (mc.screen instanceof ProgressionScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new ProgressionScreen(Tab.PASSIVE));
            }
        }
        while (InventoryTabsHandler.OPEN_WEAPON_POS_DEV_KEY.consumeClick()) {
            if (mc.screen instanceof WeaponPositionDevScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new WeaponPositionDevScreen());
            }
        }
        while (InventoryTabsHandler.OPEN_DEV_CONFIG_KEY.consumeClick()) {
            if (mc.screen instanceof SwampDevConfigScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new SwampDevConfigScreen());
            }
        }
        if (mc.screen == null) {
            VineFangProjectileEntity.clientSteerZ =
                (mc.options.keyUp.isDown() ? 1.0f : 0.0f) - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
            VineFangProjectileEntity.clientSteerX =
                (mc.options.keyLeft.isDown() ? 1.0f : 0.0f) - (mc.options.keyRight.isDown() ? 1.0f : 0.0f);
        } else {
            VineFangProjectileEntity.clientSteerZ = 0.0f;
            VineFangProjectileEntity.clientSteerX = 0.0f;
        }
        boolean holdingFangs = mc.player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
            || mc.player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem;
        if (holdingFangs || !CLIENT_VINE_FANG_HIDDEN_MASK.isEmpty() || mc.player.tickCount % 10 == 0) {
            CLIENT_VINE_FANG_HIDDEN_MASK.clear();
            for (VineFangProjectileEntity p : mc.level.getEntitiesOfClass(
                    VineFangProjectileEntity.class, mc.player.getBoundingBox().inflate(56.0))) {
                int oid = p.getOwnerId();
                byte bit = (byte) (p.isLeftHand() ? 2 : 1);
                CLIENT_VINE_FANG_HIDDEN_MASK.put(oid, (byte) (CLIENT_VINE_FANG_HIDDEN_MASK.getOrDefault(oid, (byte) 0) | bit));
            }
        }
        if (mc.screen == null && mc.options.keyAttack.isDown()
                && (getClientVineFangHiddenMask(mc.player.getId()) & 3) != 0) {
            mc.player.stopUsingItem();
            PacketDistributor.sendToServer(new ProgressionNetwork.DetachVineFangPayload());
        }
        if (mc.player.tickCount % 4 == 0) {
            boolean showBs = false;
            if (ClassStatCalculator.compute(
                    ProgressionClientState.getClassData(),
                    ClassConfigManager.get()
                ).backstabDamageBonus() > 0.001) {
                LivingEntity backstabTarget = null;
                if (mc.crosshairPickEntity instanceof LivingEntity le && le.isAlive()
                    && mc.player.distanceToSqr(le) <= 25.0) {
                    backstabTarget = le;
                } else {
                    Vec3 look = mc.player.getLookAngle();
                    double bestD2 = 25.0;
                    for (LivingEntity le : mc.level.getEntitiesOfClass(
                            LivingEntity.class, mc.player.getBoundingBox().inflate(5.0),
                            e -> e != mc.player && e.isAlive() && !e.isSpectator())) {
                        double d2 = mc.player.distanceToSqr(le);
                        if (d2 < bestD2) {
                            Vec3 dir = le.position().add(0.0, le.getBbHeight() * 0.5, 0.0)
                                .subtract(mc.player.getEyePosition()).normalize();
                            if (dir.dot(look) > 0.7) {
                                bestD2 = d2;
                                backstabTarget = le;
                            }
                        }
                    }
                }
                showBs = backstabTarget != null && ProgressionEvents.isBehindTarget(mc.player, backstabTarget);
            }
            cachedBackstabIndicator = showBs;
        }

        LichKatanaClientInput.tickLichStanceAndGuard(mc);

        while (InventoryTabsHandler.WEAPON_ABILITY_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && !GrabClientHandler.isLocalPlayerHolding()
                && !BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
                if (mc.player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
                    || mc.player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem) {
                    PacketDistributor.sendToServer(new ProgressionNetwork.CastWeaponAbilityPayload());
                } else if (InventoryTabsHandler.isHoldingHiveCrook(mc)) {
                    mc.setScreen(new HiveCrookRadialScreen(InventoryTabsHandler.getSpellsById()));
                } else {
                    ItemStack genericStaff = InventoryTabsHandler.getHeldGenericIronsStaff(mc);
                    if (!genericStaff.isEmpty()) {
                        mc.setScreen(new StaffRadialScreen(InventoryTabsHandler.getSpellsById(), genericStaff));
                    }
                }
            }
        }
        boolean holdingKatanaOrYamato = mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem
            || mc.player.getMainHandItem().getItem() instanceof ChimeraYamatoItem;
        if (InventoryTabsHandler.isHoldingHiveCrook(mc) && !holdingKatanaOrYamato) {
            while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {
                if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                    && !GrabClientHandler.isLocalPlayerHolding()
                    && !BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
                    PacketDistributor.sendToServer(new ProgressionNetwork.CastHiveCrookSpellPayload(
                        InventoryTabsHandler.getSelectedHiveCrookSpell()
                    ));
                }
            }
        } else if (!holdingKatanaOrYamato) {
            ItemStack genericStaff = InventoryTabsHandler.getHeldGenericIronsStaff(mc);
            if (!genericStaff.isEmpty()) {
                while (InventoryTabsHandler.BACKSTAB_STRIKE_KEY.consumeClick()) {
                    if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                        && !GrabClientHandler.isLocalPlayerHolding()
                        && !BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
                        int sel = IronsSpellbooksCompat.getStaffSelectedSlot(genericStaff);
                        PacketDistributor.sendToServer(new ProgressionNetwork.StaffWheelActionPayload(
                            IronsSpellbooksCompat.STAFF_ACTION_CAST, sel, ""
                        ));
                    }
                }
            }
        }
        while (InventoryTabsHandler.CYCLE_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && ProgressionClientState.getUnlockedSpellSlotCount() > 0) {
                mc.setScreen(new SpellRadialScreen(InventoryTabsHandler.getSpellsById()));
            }
        }
        while (InventoryTabsHandler.CAST_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()) {
                int slot = ProgressionClientState.getSelectedSpellSlot();
                if (ProgressionClientState.getEquippedSpellInSlot(slot) != null) {
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(slot));
                }
            }
        }
        for (int i = 0; i < InventoryTabsHandler.SPELL_SLOT_KEYS.length; i++) {
            KeyMapping km = InventoryTabsHandler.SPELL_SLOT_KEYS[i];
            while (km.consumeClick()) {
                if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                    && i < ProgressionClientState.getUnlockedSpellSlotCount()
                    && ProgressionClientState.getEquippedSpellInSlot(i) != null) {
                    ProgressionClientState.setSelectedSpellSlotLocal(i);
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(i));
                }
            }
        }
    }
}
