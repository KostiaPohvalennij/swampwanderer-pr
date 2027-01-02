package com.swampwanderer.item;

import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.Multimap;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassConfigManager;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * Monk class Curios accessories (16x16 icons, no 3D body renderer):
 * - ASCETIC_PRAYER_BEADS (necklace): +20 Max Faith, +10% Faith gen on hit
 * - CRACKED_BELL (charm): +15 Max Faith, +5 Faith on successful dodge
 * - SEAL_OF_INITIATION (ring): +15 Max Faith
 * Zero client imports — safe on dedicated server.
 */
public class MonkCurioItem extends Item implements ICurioItem {
    public enum Kind {
        ASCETIC_PRAYER_BEADS("ascetic_prayer_beads", 30.0),
        CRACKED_BELL("cracked_bell", 25.0),
        SEAL_OF_INITIATION("seal_of_initiation", 20.0);

        public final String id;
        public final double maxFaithBonus;

        Kind(String id, double maxFaithBonus) {
            this.id = id;
            this.maxFaithBonus = maxFaithBonus;
        }
    }

    private final Kind kind;

    public MonkCurioItem(Kind kind) {
        super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }

    @Override
    public boolean canEquipFromUse(SlotContext slotContext, ItemStack stack) {
        return true;
    }

    @Override
    public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext slotContext, ResourceLocation id, ItemStack stack) {
        Multimap<Holder<Attribute>, AttributeModifier> mods = LinkedHashMultimap.create();
        ResourceLocation modId = ResourceLocation.fromNamespaceAndPath(
            SwampWandererMod.MODID,
            kind.id + "_max_faith_" + slotContext.index()
        );
        mods.put(SwampWandererMod.MAX_FAITH, new AttributeModifier(modId, kind.maxFaithBonus, AttributeModifier.Operation.ADD_VALUE));
        return mods;
    }

    public static boolean isEquipped(Player player, Kind kind) {
        if (player == null || kind == null) {
            return false;
        }
        return CuriosApi.getCuriosInventory(player)
            .map(inv -> inv.findFirstCurio(stack -> stack.getItem() instanceof MonkCurioItem c && c.kind == kind).isPresent())
            .orElse(false);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer." + kind.id + ".max_faith", (int) Math.round(kind.maxFaithBonus)).withStyle(ChatFormatting.YELLOW));
        if (kind == Kind.ASCETIC_PRAYER_BEADS) {
            int genPct = (int) Math.round(ClassConfigManager.get().monk.asceticBeadsFaithGenBonusPct * 100.0);
            tooltip.add(Component.translatable("tooltip.swampwanderer.ascetic_prayer_beads.effect", genPct).withStyle(ChatFormatting.GREEN));
        } else if (kind == Kind.CRACKED_BELL) {
            int dodgeBonus = (int) Math.round(ClassConfigManager.get().monk.crackedBellDodgeFaithBonus);
            tooltip.add(Component.translatable("tooltip.swampwanderer.cracked_bell.effect", dodgeBonus).withStyle(ChatFormatting.GREEN));
        }
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
