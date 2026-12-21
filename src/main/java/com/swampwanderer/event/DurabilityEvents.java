package com.swampwanderer.event;

import com.swampwanderer.SwampWandererMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Disables using/attacking/mining with items that reached minimum 1 durability (Elytra-style),
 * until repaired.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class DurabilityEvents {
    private DurabilityEvents() {}

    public static boolean isBrokenAtMinDurability(ItemStack stack) {
        return stack != null
            && !stack.isEmpty()
            && !(stack.getItem() instanceof ElytraItem)
            && stack.isDamageableItem()
            && stack.getMaxDamage() > 1
            && stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    private static void notifyBroken(Player player) {
        if (!player.level().isClientSide) {
            player.displayClientMessage(
                Component.literal("Предмет зношений (1 міцність) — полагодьте його!").withStyle(ChatFormatting.RED),
                true
            );
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        Player player = event.getEntity();
        if (!player.isCreative() && isBrokenAtMinDurability(player.getMainHandItem())) {
            event.setCanceled(true);
            notifyBroken(player);
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!player.isCreative() && isBrokenAtMinDurability(player.getMainHandItem())) {
            event.setCanceled(true);
            notifyBroken(player);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (!player.isCreative() && isBrokenAtMinDurability(event.getItemStack())) {
            event.setCanceled(true);
            notifyBroken(player);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (!player.isCreative() && isBrokenAtMinDurability(event.getItemStack())) {
            event.setCanceled(true);
            notifyBroken(player);
        }
    }
}
