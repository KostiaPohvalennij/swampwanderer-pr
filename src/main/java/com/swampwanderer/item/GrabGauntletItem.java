package com.swampwanderer.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * Creative-only purple Curios gauntlet (in the style of Create creative items)
 * that grants a guaranteed 100% grab chance with infinite hold duration.
 * Two variants: normal damage and zero-damage (for testing animations endlessly).
 */
public class GrabGauntletItem extends Item implements ICurioItem {
    private final boolean noDamage;

    public GrabGauntletItem(boolean noDamage) {
        super(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
        this.noDamage = noDamage;
    }

    public boolean isNoDamage() {
        return this.noDamage;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Креативний артефакт")
            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltip.add(Component.literal("100% шанс захвату без умов [X]")
            .withStyle(ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("Нескінченний час утримання")
            .withStyle(ChatFormatting.LIGHT_PURPLE));
        if (this.noDamage) {
            tooltip.add(Component.literal("Режим тесту: БЕЗ УРОНУ")
                .withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.literal("Режим бою: З УРОНОМ")
                .withStyle(ChatFormatting.RED));
        }
        tooltip.add(Component.literal("Удар: [ЛКМ] · Відпустити: [X]")
            .withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    public static boolean isEquipped(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        return CuriosApi.getCuriosInventory(entity)
            .map(inv -> inv.findFirstCurio(stack -> stack.getItem() instanceof GrabGauntletItem).isPresent())
            .orElse(false);
    }

    public static boolean isNoDamageEquipped(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        return CuriosApi.getCuriosInventory(entity)
            .map(inv -> inv.findFirstCurio(stack ->
                stack.getItem() instanceof GrabGauntletItem g && g.isNoDamage()
            ).isPresent())
            .orElse(false);
    }
}
