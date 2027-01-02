package com.swampwanderer.progression;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.block.LocationBarrierBlock;
import com.swampwanderer.block.LocationBarrierBlockEntity;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.progression.ProgressionCombatHudPayloads.SwitchClassSlotPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.ActiveSkillActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.DevActionPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionCorePayloads.ExtraBagActionPayload;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Server-side payload handlers extracted from ProgressionNetwork.
 * Zero client imports — safe on dedicated server.
 */
final class ProgressionServerHandlers {
    private static final Map<UUID, Long> LAST_DETACH_FANG_TICK = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SWITCH_CLASS_TICK = new ConcurrentHashMap<>();

    private ProgressionServerHandlers() {}

    static void clearPlayerRateLimits(UUID playerId) {
        if (playerId != null) {
            LAST_DETACH_FANG_TICK.remove(playerId);
            LAST_SWITCH_CLASS_TICK.remove(playerId);
        }
    }

    static void clearAllRateLimits() {
        LAST_DETACH_FANG_TICK.clear();
        LAST_SWITCH_CLASS_TICK.clear();
    }

    static boolean isDownedBlocked(ServerPlayer player) {
        return com.swampwanderer.combat.CoopDownedSystem.isDowned(player.getUUID());
    }

    static boolean canActInCombat(ServerPlayer sp) {
        return sp != null
            && sp.isAlive()
            && !sp.isSpectator()
            && !isDownedBlocked(sp)
            && !com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(sp)
            && !com.swampwanderer.combat.GrabCombatSystem.isGrabbed(sp);
    }

    static boolean canModifyInventory(ServerPlayer player) {
        return player != null
            && player.isAlive()
            && !player.isSpectator()
            && player.containerMenu == player.inventoryMenu
            && !isDownedBlocked(player)
            && !com.swampwanderer.combat.BloodsandBastionCombat.isPlayerControlsLocked(player);
    }

    static void handleDetachVineFang(ServerPlayer serverPlayer) {
        long now = serverPlayer.level().getGameTime();
        Long last = LAST_DETACH_FANG_TICK.get(serverPlayer.getUUID());
        if (last != null && now - last < 5L) {
            return;
        }
        LAST_DETACH_FANG_TICK.put(serverPlayer.getUUID(), now);
        serverPlayer.stopUsingItem();
        for (com.swampwanderer.entity.VineFangProjectileEntity p : serverPlayer.level().getEntitiesOfClass(
                com.swampwanderer.entity.VineFangProjectileEntity.class, serverPlayer.getBoundingBox().inflate(48.0),
                proj -> proj.getOwnerId() == serverPlayer.getId())) {
            p.discard();
        }
    }

    static void handleSetDodgeStyle(ServerPlayer serverPlayer, boolean enderstep) {
        PlayerProgressionData data = serverPlayer.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        var center = data.getClassData().getCenterClass();
        if (center != null && center.isMulticlass()) {
            data.setMulticlassEnderstep(enderstep);
            ProgressionNetwork.syncTo(serverPlayer);
        }
    }

    static void handleRevolverStance(ServerPlayer serverPlayer, boolean activeFlag) {
        boolean active = activeFlag
            && canActInCombat(serverPlayer)
            && serverPlayer.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem;
        serverPlayer.getPersistentData().putBoolean("swampwanderer_revolver_stance", active);
        if (active) {
            com.swampwanderer.compat.LichKatanaCombat.interruptKatanaAttack(serverPlayer);
        }
    }

    static void handleRevolverShoot(ServerPlayer serverPlayer, boolean charged, float rawYaw, float rawPitch) {
        float yaw = Float.isFinite(rawYaw) ? rawYaw : serverPlayer.getYRot();
        float pitch = Mth.clamp(Float.isFinite(rawPitch) ? rawPitch : serverPlayer.getXRot(), -90.0f, 90.0f);
        com.swampwanderer.compat.LichKatanaCombat.handleRevolverShoot(serverPlayer, charged, yaw, pitch);
    }

    static void handleQuenGuardState(ServerPlayer serverPlayer, boolean blockingFlag) {
        boolean blocking = blockingFlag
            && canActInCombat(serverPlayer)
            && serverPlayer.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem;
        serverPlayer.getPersistentData().putBoolean("swampwanderer_quen_guard_held", blocking);
        if (blocking) {
            com.swampwanderer.compat.LichKatanaCombat.interruptKatanaAttack(serverPlayer);
        } else if (serverPlayer.hasEffect(SwampWandererMod.QUEN_SHIELD)) {
            ProgressionEvents.deactivateQuen(serverPlayer, false);
        }
    }

    static void handleSetLocationBarrierColor(ServerPlayer serverPlayer, BlockPos pos, int rgb, boolean connected) {
        if (!LocationBarrierBlock.canConfigure(serverPlayer)) {
            return;
        }
        if (serverPlayer.level().isLoaded(pos) && serverPlayer.blockPosition().distSqr(pos) <= 64.0 * 64.0) {
            if (connected) {
                LocationBarrierBlock.applyColorConnected(serverPlayer.level(), pos, rgb);
            } else if (serverPlayer.level().getBlockEntity(pos) instanceof LocationBarrierBlockEntity be) {
                be.setColor(rgb);
            }
        }
    }

    static void handleUpgradeClassPerk(ServerPlayer serverPlayer, String perkId, boolean maxOut) {
        com.swampwanderer.classes.ClassPerk perk = com.swampwanderer.classes.ClassPerk.byId(perkId);
        if (perk == null || !perk.isImplementedInCurrentStage()) {
            return;
        }
        PlayerProgressionData data = serverPlayer.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        com.swampwanderer.classes.ClassConfig cfg = com.swampwanderer.classes.ClassConfigManager.get();
        if (data.getRpgLevel() < perk.requiredLevel()) {
            return;
        }
        int curRank = data.getClassData().getPerkRank(perk.id());
        if (curRank >= perk.maxRank()) {
            return;
        }
        com.swampwanderer.classes.ClassPerk prereq = perk.prerequisitePerk();
        if (prereq != null && data.getClassData().getPerkRank(prereq.id()) < 1) {
            return;
        }
        int cost = perk.pointCost(cfg);
        if (data.getSkillPoints() < cost) {
            return;
        }
        int upgraded = 0;
        do {
            data.addSkillPoints(-cost);
            curRank++;
            upgraded++;
        } while (maxOut && curRank < perk.maxRank() && data.getSkillPoints() >= cost);
        if (upgraded > 0) {
            data.getClassData().setPerkRank(perk.id(), curRank);
            ProgressionConfigManager.applyToPlayer(serverPlayer);
            ProgressionNetwork.syncTo(serverPlayer);
        }
    }

    static void handleSwitchClassSlot(ServerPlayer serverPlayer, byte slot, String targetId) {
        long now = serverPlayer.level().getGameTime();
        Long last = LAST_SWITCH_CLASS_TICK.get(serverPlayer.getUUID());
        if (last != null && now - last < 10L) {
            return;
        }
        LAST_SWITCH_CLASS_TICK.put(serverPlayer.getUUID(), now);
        PlayerProgressionData data = serverPlayer.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        com.swampwanderer.classes.PlayerClassData cd = data.getClassData();
        int rpgLevel = data.getRpgLevel();
        String id = targetId == null ? "" : targetId.trim();
        if (id.length() > 64) {
            return;
        }

        if (slot == SwitchClassSlotPayload.SLOT_CENTER) {
            if (id.isEmpty()) {
                com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                    serverPlayer, () -> cd.setCenterClass(null)
                );
                return;
            }
            com.swampwanderer.classes.ClassType next = com.swampwanderer.classes.ClassType.byId(id);
            if (next == null || rpgLevel < next.requiredLevel()) {
                return;
            }
            com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                serverPlayer, () -> cd.setCenterClass(next)
            );
        } else if (slot == SwitchClassSlotPayload.SLOT_WARRIOR) {
            if (id.isEmpty()) {
                com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                    serverPlayer, () -> cd.setWarriorSubclass(null)
                );
                return;
            }
            com.swampwanderer.classes.SubclassType sub = com.swampwanderer.classes.SubclassType.byId(id);
            if (sub == null || !sub.isWarriorGroup() || rpgLevel < sub.requiredLevel() || cd.isWarriorSlotLocked()) {
                return;
            }
            com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                serverPlayer, () -> cd.setWarriorSubclass(sub)
            );
        } else if (slot == SwitchClassSlotPayload.SLOT_MAGE) {
            if (id.isEmpty()) {
                com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                    serverPlayer, () -> cd.setMageSubclass(null)
                );
                return;
            }
            com.swampwanderer.classes.SubclassType sub = com.swampwanderer.classes.SubclassType.byId(id);
            if (sub == null || !sub.isMageGroup() || rpgLevel < sub.requiredLevel() || cd.isMageSlotLocked()) {
                return;
            }
            com.swampwanderer.classes.ClassAttributeApplier.switchClassWithAntiAbuse(
                serverPlayer, () -> cd.setMageSubclass(sub)
            );
        }
    }

    static void handleUpgradePassive(ServerPlayer player, String statId, boolean maxOut) {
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
        do {
            data.addPassivePoints(-cost);
            currentRank++;
        } while (maxOut && currentRank < rule.maxLevel() && data.getPassivePoints() >= cost);
        data.setPassiveRank(stat, currentRank);
        data.applyAttributes(player, config);
        if (stat == PassiveStat.SPELL_SLOTS) {
            IronsSpellbooksCompat.applySlotGroupSynergyBonuses(player, config);
        }
        ProgressionNetwork.syncTo(player);
    }

    static void handleEquipBuiltInSpell(ServerPlayer player, int slot, ResourceLocation spellId) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        ProgressionConfig config = ProgressionConfigManager.get();
        int maxSlots = data.getUnlockedSpellSlotCount(config);
        boolean clear = spellId == null || EquipBuiltInSpellPayload.EMPTY_ID.equals(spellId);
        if (clear) {
            if (slot >= 0 && slot < maxSlots) {
                data.setEquippedSpellInSlot(slot, null, maxSlots);
                IronsSpellbooksCompat.applySlotGroupSynergyBonuses(player, config);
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
        IronsSpellbooksCompat.applySlotGroupSynergyBonuses(player, config);
        ProgressionNetwork.syncTo(player);
    }

    static void handleActiveSkillAction(ServerPlayer player, ResourceLocation skillId, byte action) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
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

    static void handleDevAction(ServerPlayer player, byte action, int amount) {
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        int clamped = Math.max(0, Math.min(1000, amount));
        if (action == DevActionPayload.GRANT_PASSIVE_POINTS
            || action == DevActionPayload.GRANT_ACTIVE_POINTS
            || action == DevActionPayload.GRANT_MAGIC_POINTS) {
            data.addSkillPoints(clamped);
        } else if (action == DevActionPayload.GRANT_RPG_XP) {
            data.addRpgXp(Math.max(0, Math.min(100000, amount)));
        } else if (action == DevActionPayload.RESET_OWN_RANKS) {
            data.resetAllRanks();
            data.getClassData().clearAll();
            data.setSkillPoints(0);
            data.setRpgLevel(1);
            data.setRpgXp(0);
            ProgressionConfigManager.applyToPlayer(player);
        } else {
            return;
        }
        ProgressionNetwork.syncTo(player);
    }

    static void handleExtraBagClick(ServerPlayer player, int extraSlot, int button, boolean shiftDown) {
        if (!canModifyInventory(player)) {
            return;
        }
        if (extraSlot < 0 || extraSlot >= PlayerProgressionData.EXTRA_BAG_SIZE) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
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

    static void handleExtraBagAction(ServerPlayer player, int extraSlot, int action, int param) {
        if (!canModifyInventory(player)) {
            return;
        }
        PlayerProgressionData data = player.getData(ProgressionAttachments.PLAYER_PROGRESSION);
        int unlocked = data.getUnlockedExtraBagSlots(ProgressionConfigManager.get());
        if (action == ExtraBagActionPayload.ACTION_DEPOSIT_VANILLA) {
            if (extraSlot >= 0 && extraSlot < 36 && unlocked > 0) {
                ItemStack src = player.getInventory().items.get(extraSlot);
                if (!src.isEmpty()) {
                    for (int i = 0; i < unlocked && !src.isEmpty(); i++) {
                        ItemStack dst = data.getExtraBagStack(i);
                        if (!dst.isEmpty() && ItemStack.isSameItemSameComponents(dst, src) && dst.getCount() < dst.getMaxStackSize()) {
                            int move = Math.min(src.getCount(), dst.getMaxStackSize() - dst.getCount());
                            dst.grow(move);
                            src.shrink(move);
                            data.setExtraBagStack(i, dst);
                        }
                    }
                    for (int i = 0; i < unlocked && !src.isEmpty(); i++) {
                        ItemStack dst = data.getExtraBagStack(i);
                        if (dst.isEmpty()) {
                            data.setExtraBagStack(i, src.copy());
                            src = ItemStack.EMPTY;
                            player.getInventory().items.set(extraSlot, ItemStack.EMPTY);
                        }
                    }
                    if (src.isEmpty()) {
                        player.getInventory().items.set(extraSlot, ItemStack.EMPTY);
                    }
                    player.getInventory().setChanged();
                }
            }
            player.containerMenu.broadcastChanges();
            ProgressionNetwork.syncTo(player);
            return;
        }
        if (extraSlot < 0 || extraSlot >= PlayerProgressionData.EXTRA_BAG_SIZE || extraSlot >= unlocked) {
            return;
        }
        ItemStack slotStack = data.getExtraBagStack(extraSlot).copy();
        if (action == ExtraBagActionPayload.ACTION_DROP_ONE) {
            if (!slotStack.isEmpty()) {
                ItemStack dropped = slotStack.split(1);
                data.setExtraBagStack(extraSlot, slotStack);
                player.drop(dropped, false, true);
            }
        } else if (action == ExtraBagActionPayload.ACTION_DROP_STACK) {
            if (!slotStack.isEmpty()) {
                data.setExtraBagStack(extraSlot, ItemStack.EMPTY);
                player.drop(slotStack, false, true);
            }
        } else if (action == ExtraBagActionPayload.ACTION_SWAP_HOTBAR) {
            if (param >= 0 && param < 9) {
                ItemStack hotbarStack = player.getInventory().items.get(param).copy();
                player.getInventory().items.set(param, slotStack);
                data.setExtraBagStack(extraSlot, hotbarStack);
                player.getInventory().setChanged();
            }
        } else if (action == ExtraBagActionPayload.ACTION_SWAP_OFFHAND) {
            ItemStack offhand = player.getOffhandItem().copy();
            player.setItemSlot(EquipmentSlot.OFFHAND, slotStack);
            data.setExtraBagStack(extraSlot, offhand);
            player.getInventory().setChanged();
        }
        player.containerMenu.broadcastChanges();
        ProgressionNetwork.syncTo(player);
    }

    static void handleCurioSwap(ServerPlayer player, String slotIdentifier, int index, int button) {
        if (!canModifyInventory(player)) {
            return;
        }
        if (slotIdentifier == null || slotIdentifier.isEmpty() || slotIdentifier.length() > 64 || index < 0) {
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
