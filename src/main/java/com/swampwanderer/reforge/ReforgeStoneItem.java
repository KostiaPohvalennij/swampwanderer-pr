package com.swampwanderer.reforge;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.fml.loading.FMLEnvironment;

public class ReforgeStoneItem extends Item {
    private final String reforgeId;

    public ReforgeStoneItem(String reforgeId) {
        super(new Properties().stacksTo(16));
        this.reforgeId = reforgeId;
    }

    public String getReforgeId() {
        return reforgeId;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ReforgeModifier mod = ReforgeModifier.byId(reforgeId);
        if (mod == null) {
            return;
        }
        tooltip.add(Component.literal("Камінь перековки: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(mod.displayName).withStyle(ChatFormatting.AQUA)));
        tooltip.add(Component.literal("Рекомендований клас: ").withStyle(ChatFormatting.GRAY)
            .append(Component.literal(recommendedClassFor(reforgeId)).withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.literal("Слот: " + (mod.category == ReforgeModifier.TargetCategory.ARMOR ? "Броня" : "Зброя / Фоліант"))
            .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal("Застосовується на Ковальському столі").withStyle(ChatFormatting.YELLOW));

        if (FMLEnvironment.dist.isClient() && ClientShiftBridge.hasShiftDown()) {
            tooltip.add(Component.literal("Бафи (Rare ×1.0):").withStyle(ChatFormatting.GRAY));
            for (String line : mod.describeBonuses(ItemRarity.RARE)) {
                tooltip.add(Component.literal("  • " + line).withStyle(ChatFormatting.GREEN));
            }
            tooltip.add(Component.literal("На Mythic (×2.5):").withStyle(ChatFormatting.RED));
            for (String line : mod.describeBonuses(ItemRarity.MYTHIC)) {
                if (!line.startsWith("Сет") && !line.startsWith("Пасивка") && !line.startsWith("Глибокі")
                    && !line.startsWith("Жага") && !line.startsWith("Перехоплює")) {
                    tooltip.add(Component.literal("  • " + line).withStyle(ChatFormatting.AQUA));
                }
            }
            String debuff = debuffLineFor(reforgeId);
            if (debuff != null) {
                tooltip.add(Component.literal("Дебаф: " + debuff).withStyle(ChatFormatting.RED));
            }
        } else {
            tooltip.add(Component.literal("Утримуйте [Shift] для деталей (бафи і дебафи)").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private static String recommendedClassFor(String id) {
        return switch (id) {
            case "tempered" -> "Воїн (ближній бій)";
            case "arcane" -> "Маг";
            case "sturdy" -> "Універсальний (будь-який клас)";
            case "balanced" -> "Мультиклас (Дуелянт / Бойовий Маг)";
            case "serrated", "shadowed", "shadowed_advanced" -> "Асасин";
            case "fierce", "bloodthirsty" -> "Берсерк";
            case "titanic", "bastion" -> "Танк";
            case "wise", "cataclysmic" -> "Маг Стихій";
            case "quickened", "blessed" -> "Хілер";
            case "blighted", "venomous" -> "Алхімік";
            default -> "Універсальний";
        };
    }

    private static String debuffLineFor(String id) {
        return switch (id) {
            case "shadowed", "shadowed_advanced" -> "+15% витрат мани (при сеті 4/4)";
            case "bloodthirsty" -> "-10% опору магії під час Жаги бою";
            case "cataclysmic" -> "+10% витрат мани всіх заклинань";
            default -> null;
        };
    }

    private static final class ClientShiftBridge {
        private static boolean hasShiftDown() {
            return net.minecraft.client.gui.screens.Screen.hasShiftDown();
        }
    }
}
