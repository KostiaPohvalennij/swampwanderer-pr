package com.swampwanderer.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

/**
 * Custom RPG experience essence dropped by mobs that levels up the player's separate progression level.
 */
public class SoulXpShardItem extends Item {
    public static final String TAG_XP = "RpgXpAmount";

    public SoulXpShardItem() {
        super(new Item.Properties().stacksTo(64).rarity(Rarity.UNCOMMON));
    }

    public static void setXpAmount(ItemStack stack, int xp) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_XP, Math.max(1, xp));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int getXpAmount(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if (tag.contains(TAG_XP)) {
                return Math.max(1, tag.getInt(TAG_XP));
            }
        }
        return 10;
    }

    @Override
    public void appendHoverText(
        ItemStack stack,
        TooltipContext context,
        List<Component> tooltipComponents,
        TooltipFlag tooltipFlag
    ) {
        tooltipComponents.add(
            Component.translatable("tooltip.swampwanderer.soul_xp_shard", getXpAmount(stack))
                .withStyle(ChatFormatting.LIGHT_PURPLE)
        );
    }
}
