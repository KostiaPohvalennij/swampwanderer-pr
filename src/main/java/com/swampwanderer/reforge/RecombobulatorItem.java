package com.swampwanderer.reforge;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

public class RecombobulatorItem extends Item {
    public RecombobulatorItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.EPIC));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Підвищує рідкість спорядження на +1 щабель").withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("Лише 1 раз на предмет (Mythic — тільки з Legendary)").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Використовуйте на Ковальському столі або Ковадлі").withStyle(ChatFormatting.YELLOW));
    }
}
