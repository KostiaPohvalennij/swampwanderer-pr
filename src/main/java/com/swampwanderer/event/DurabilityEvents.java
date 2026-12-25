package com.swampwanderer.event;

import com.swampwanderer.SwampWandererMod;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Applies a -50% penalty to positive stats on worn items that reached minimum 1 durability
 * (Elytra-style unbreakable), instead of hard-blocking combat, and notifies the player periodically.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID)
public final class DurabilityEvents {
    public static final double WORN_STAT_MULT = 0.5;
    private static final long WARN_COOLDOWN_TICKS = 60L;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Map<UUID, Long> LAST_WARN_TICK = new ConcurrentHashMap<>();

    private DurabilityEvents() {}

    public static boolean isBrokenAtMinDurability(ItemStack stack) {
        return stack != null
            && !stack.isEmpty()
            && !(stack.getItem() instanceof ElytraItem)
            && stack.isDamageableItem()
            && stack.getMaxDamage() > 1
            && stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    private static void notifyWorn(Player player) {
        if (player.level().isClientSide || player.isCreative()) {
            return;
        }
        long now = player.level().getGameTime();
        Long last = LAST_WARN_TICK.get(player.getUUID());
        if (last != null && now - last < WARN_COOLDOWN_TICKS) {
            return;
        }
        LAST_WARN_TICK.put(player.getUUID(), now);
        player.displayClientMessage(
            Component.translatable("message.swampwanderer.worn_warning").withStyle(ChatFormatting.RED),
            true
        );
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onItemAttributeModifiers(ItemAttributeModifierEvent event) {
        if (!isBrokenAtMinDurability(event.getItemStack())) {
            return;
        }
        List<ItemAttributeModifiers.Entry> snapshot = new ArrayList<>(event.getModifiers());
        for (ItemAttributeModifiers.Entry entry : snapshot) {
            AttributeModifier mod = entry.modifier();
            if (mod.amount() > 0.0) {
                event.replaceModifier(
                    entry.attribute(),
                    new AttributeModifier(mod.id(), mod.amount() * WORN_STAT_MULT, mod.operation()),
                    entry.slot()
                );
            }
        }
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (isBrokenAtMinDurability(event.getItemStack())) {
            event.getToolTip().add(
                Component.translatable("tooltip.swampwanderer.worn_penalty").withStyle(ChatFormatting.RED)
            );
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!player.isCreative() && isBrokenAtMinDurability(player.getMainHandItem())) {
            notifyWorn(player);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || player.isCreative()) {
            return;
        }
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (isBrokenAtMinDurability(player.getItemBySlot(slot))) {
                notifyWorn(player);
                break;
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_WARN_TICK.remove(event.getEntity().getUUID());
    }
}
