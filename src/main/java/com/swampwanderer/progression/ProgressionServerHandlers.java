package com.swampwanderer.progression;

import com.swampwanderer.block.LocationBarrierBlock;
import com.swampwanderer.block.LocationBarrierBlockEntity;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.entity.VineFangProjectileEntity;
import com.swampwanderer.event.BossEvents;
import com.swampwanderer.progression.ProgressionNetwork.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionNetwork.DevActionPayload;
import com.swampwanderer.progression.ProgressionNetwork.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.UpgradeSpecNodePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Server-side payload handlers for progression, inventory bag/curios, skills, and specializations.
 */
public final class ProgressionServerHandlers {
    private ProgressionServerHandlers() {}

    public static void handleUpgradePassive(ServerPlayer player, String statId) {
        PassiveStat stat = PassiveStat.byId(statId);
        if (stat == null) {
            return;
        }
        ProgressionConfig config = ProgressionConfigManager.get();
        ProgressionConfig.PassiveRule rule = config.getPassiveRule(stat);
        if (!rule.enabled()) {
            return;
        }
        PlayerProgressionData data = ProgressionEvents.getData(player);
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
        ProgressionNetwork.syncTo(player);
    }

    public static void handleActiveSkillAction(ServerPlayer player, ResourceLocation skillId, byte action) {
        PlayerProgressionData data = ProgressionEvents.getData(player);
        ProgressionConfig config = ProgressionConfigManager.get();
        if (action == ActiveSkillActionPayload.ACTION_UPGRADE_MAGIC) {
            if (IronsSpellbooksCompat.handleAction(player, data, config, skillId, IronsSpellbooksCompat.ACTION_UPGRADE)) {
                ProgressionNetwork.syncTo(player);
            }
            return;
        }
        if (EpicFightSkillBridge.handleAction(player, data, config, skillId, action)) {
            ProgressionNetwork.syncTo(player);
        }
    }

    public static void handleSaveDevConfig(ServerPlayer player, CompoundTag configTag) {
        ProgressionConfigManager.get().fromTag(configTag);
        ProgressionConfigManager.applyAndSyncAll(player.getServer());
    }

    public static void handleDevAction(ServerPlayer player, byte action, int amount) {
        PlayerProgressionData data = ProgressionEvents.getData(player);
        int clamped = Math.max(0, Math.min(1000, amount));
        if (action == DevActionPayload.GRANT_PASSIVE_POINTS
            || action == DevActionPayload.GRANT_ACTIVE_POINTS
            || action == DevActionPayload.GRANT_MAGIC_POINTS) {
            data.addSkillPoints(clamped);
        } else if (action == DevActionPayload.GRANT_RPG_XP) {
            data.addRpgXp(Math.max(0, Math.min(100000, amount)));
        } else if (action == DevActionPayload.RESET_OWN_RANKS) {
            data.resetAllRanks();
            data.setSkillPoints(0);
            data.setRpgLevel(1);
            data.setRpgXp(0);
            ProgressionConfigManager.applyToPlayer(player);
        } else {
            return;
        }
        ProgressionNetwork.syncTo(player);
    }

    public static void handleEquipBuiltInSpell(ServerPlayer player, int slot, ResourceLocation spellId) {
        PlayerProgressionData data = ProgressionEvents.getData(player);
        ProgressionConfig config = ProgressionConfigManager.get();
        int maxSlots = data.getUnlockedSpellSlotCount(config);
        boolean clear = spellId == null || EquipBuiltInSpellPayload.EMPTY_ID.equals(spellId);
        if (clear) {
            if (slot >= 0 && slot < maxSlots) {
                data.setEquippedSpellInSlot(slot, null, maxSlots);
                ProgressionNetwork.syncTo(player);
            }
            return;
        }
        if (!IronsSpellbooksCompat.isSpellLearnedForPlayer(data, config, spellId)) {
            return;
        }
        if (slot < 0) {
            data.equipSpellInFirstFreeSlot(spellId, maxSlots);
        } else if (slot < maxSlots) {
            data.setEquippedSpellInSlot(slot, spellId, maxSlots);
            data.setSelectedSpellSlot(slot);
        }
        ProgressionNetwork.syncTo(player);
    }

    public static void handleCastBuiltInSpell(ServerPlayer player, int slot) {
        if (BossEvents.isRootStunned(player)) {
            return;
        }
        IronsSpellbooksCompat.castBuiltInSlot(player, slot);
    }

    public static void handleActivateQuen(ServerPlayer player) {
        if (BossEvents.isRootStunned(player)) {
            return;
        }
        ProgressionEvents.activateQuen(player);
    }

    public static void handleCastWeaponAbility(ServerPlayer player) {
        if (BossEvents.isRootStunned(player)) {
            return;
        }
        IronsSpellbooksCompat.castWeaponRootSpell(player);
    }

    public static void handleDetachVineFang(ServerPlayer player) {
        player.stopUsingItem();
        for (VineFangProjectileEntity proj : player.level().getEntitiesOfClass(
            VineFangProjectileEntity.class, player.getBoundingBox().inflate(48.0),
            p -> p.getOwnerId() == player.getId()
        )) {
            proj.discard();
        }
    }

    public static void handleSetDodgeStyle(ServerPlayer player, boolean enderstep) {
        PlayerProgressionData data = ProgressionEvents.getData(player);
        data.setMulticlassEnderstep(enderstep);
        ProgressionNetwork.syncTo(player);
    }

    public static void handleGodOfWarDodge(ServerPlayer player, boolean isDoubleTap, CompoundTag args) {
        if (BossEvents.isRootStunned(player)) {
            return;
        }
        EpicFightSkillBridge.executeGodOfWarDodge(player, isDoubleTap, args);
    }

    public static void handleSetLocationBarrierColor(ServerPlayer player, BlockPos pos, int rgb, boolean connected) {
        if (!LocationBarrierBlock.canConfigure(player)) {
            return;
        }
        if (player.level().isLoaded(pos) && player.blockPosition().distSqr(pos) <= 64.0 * 64.0) {
            if (connected) {
                LocationBarrierBlock.applyColorConnected(player.level(), pos, rgb);
            } else if (player.level().getBlockEntity(pos) instanceof LocationBarrierBlockEntity be) {
                be.setColor(rgb);
            }
        }
    }

    public static void handleSelectSpecialization(ServerPlayer player, String baseId, String subclassId) {
        SpecializationType.BaseClass base = SpecializationType.BaseClass.byId(baseId);
        SpecializationType.Subclass sub = SpecializationType.Subclass.byId(subclassId);
        if (base != null && sub != null && !SpecializationType.isCompatible(base, sub)) {
            return;
        }
        PlayerProgressionData data = ProgressionEvents.getData(player);
        if (sub != null) {
            if (base == null) {
                return;
            }
            if (!data.isSubclassActive(sub) && !SpecializationType.canUnlockSubclass(data.getRpgLevel())) {
                return;
            }
        }
        data.setBaseClass(base);
        if (sub != null) {
            data.toggleSubclass(sub);
        }
        ProgressionEvents.saveAndSync(player);
    }

    public static void handleUpgradeSpecNode(ServerPlayer player, byte target) {
        PlayerProgressionData data = ProgressionEvents.getData(player);
        if (data.getSkillPoints() < 1) {
            return;
        }
        boolean upgraded = false;
        if (target == UpgradeSpecNodePayload.TARGET_BASE) {
            SpecializationType.BaseClass b = data.getBaseClass();
            if (b != null && data.getBaseClassRank(b) < b.maxRank()) {
                data.setBaseClassRank(b, data.getBaseClassRank(b) + 1);
                upgraded = true;
            }
        } else if (target == UpgradeSpecNodePayload.TARGET_SUBCLASS) {
            SpecializationType.Subclass m = data.getActiveMageSubclass();
            if (m != null && data.getSubclassRank(m) < m.maxRank()) {
                data.setSubclassRank(m, data.getSubclassRank(m) + 1);
                upgraded = true;
            }
        } else if (target == UpgradeSpecNodePayload.TARGET_BRIDGE) {
            SpecializationType.Subclass w = data.getActiveWarriorSubclass();
            if (w != null && data.getSubclassRank(w) < w.maxRank()) {
                data.setSubclassRank(w, data.getSubclassRank(w) + 1);
                upgraded = true;
            }
        }
        if (upgraded) {
            data.addSkillPoints(-1);
            ProgressionEvents.saveAndSync(player);
        }
    }

    public static void handleExtraBagClick(ServerPlayer player, int extraSlot, int button, boolean shiftDown) {
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) {
            return;
        }
        if (extraSlot < 0 || extraSlot >= PlayerProgressionData.EXTRA_BAG_SIZE) {
            return;
        }
        PlayerProgressionData data = ProgressionEvents.getData(player);
        int unlocked = data.getUnlockedExtraBagSlots(ProgressionConfigManager.get());
        ItemStack carried = player.containerMenu.getCarried();
        ItemStack slotStack = data.getExtraBagStack(extraSlot).copy();
        if (extraSlot >= unlocked && carried.isEmpty() && slotStack.isEmpty()) {
            return;
        }
        if (extraSlot >= unlocked && !carried.isEmpty()) {
            return;
        }

        if (shiftDown) {
            if (!slotStack.isEmpty()) {
                player.getInventory().add(slotStack);
                data.setExtraBagStack(extraSlot, slotStack);
            }
        } else if (carried.isEmpty() && !slotStack.isEmpty()) {
            if (button == 1) {
                int take = (slotStack.getCount() + 1) / 2;
                ItemStack taken = slotStack.split(take);
                player.containerMenu.setCarried(taken);
                data.setExtraBagStack(extraSlot, slotStack);
            } else {
                player.containerMenu.setCarried(slotStack);
                data.setExtraBagStack(extraSlot, ItemStack.EMPTY);
            }
        } else if (!carried.isEmpty()) {
            if (slotStack.isEmpty()) {
                if (button == 1) {
                    ItemStack one = carried.split(1);
                    data.setExtraBagStack(extraSlot, one);
                    player.containerMenu.setCarried(carried);
                } else {
                    data.setExtraBagStack(extraSlot, carried.copy());
                    player.containerMenu.setCarried(ItemStack.EMPTY);
                }
            } else if (ItemStack.isSameItemSameComponents(slotStack, carried)) {
                int space = slotStack.getMaxStackSize() - slotStack.getCount();
                int move = button == 1 ? Math.min(1, space) : Math.min(carried.getCount(), space);
                if (move > 0) {
                    slotStack.grow(move);
                    carried.shrink(move);
                    data.setExtraBagStack(extraSlot, slotStack);
                    player.containerMenu.setCarried(carried);
                }
            } else if (button == 0) {
                data.setExtraBagStack(extraSlot, carried.copy());
                player.containerMenu.setCarried(slotStack);
            }
        }
        player.containerMenu.broadcastChanges();
        ProgressionNetwork.syncTo(player);
    }

    public static void handleCurioSwap(ServerPlayer player, String slotIdentifier, int index, int button) {
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) {
            return;
        }
        if (slotIdentifier == null || slotIdentifier.isEmpty() || index < 0) {
            return;
        }
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            ICurioStacksHandler stacksHandler = handler.getCurios().get(slotIdentifier);
            if (stacksHandler == null) {
                return;
            }
            IDynamicStackHandler stacks = stacksHandler.getStacks();
            if (index >= stacks.getSlots()) {
                return;
            }
            ItemStack curioStack = stacks.getStackInSlot(index).copy();
            ItemStack carried = player.containerMenu.getCarried();
            SlotContext ctx = new SlotContext(slotIdentifier, player, index, false, true);
            if (!curioStack.isEmpty()) {
                boolean canUnequip = CuriosApi.getCurio(curioStack).map(c -> c.canUnequip(ctx)).orElse(true);
                if (!canUnequip) {
                    return;
                }
            }
            if (carried.isEmpty() && !curioStack.isEmpty()) {
                stacks.setStackInSlot(index, ItemStack.EMPTY);
                player.containerMenu.setCarried(curioStack);
            } else if (!carried.isEmpty()) {
                boolean canEquip = CuriosApi.getCurio(carried).map(c -> c.canEquip(ctx)).orElse(true);
                if (!CuriosApi.isStackValid(ctx, carried) || !canEquip) {
                    return;
                }
                if (curioStack.isEmpty()) {
                    ItemStack one = carried.split(1);
                    stacks.setStackInSlot(index, one);
                    player.containerMenu.setCarried(carried);
                } else if (carried.getCount() == 1 && button == 0) {
                    stacks.setStackInSlot(index, carried.copy());
                    player.containerMenu.setCarried(curioStack);
                }
            }
            player.containerMenu.broadcastChanges();
        });
    }
}
