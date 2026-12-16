package com.swampwanderer.reforge;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

public class ReforgeSlotExpanderItem extends Item {
    public ReforgeSlotExpanderItem() {
        super(new Properties().stacksTo(16).rarity(Rarity.RARE));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Збільшує кількість слотів перековки на +1").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Не займає слот перековки (макс. 3 слоти)").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Застосовується на Ковальському столі").withStyle(ChatFormatting.YELLOW));
    }
}
