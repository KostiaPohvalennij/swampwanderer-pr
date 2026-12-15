package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Mid-game Assassin armor line (Shadow Assassin Set, Tiers I-III).
 * Reuses Iron's Spellbooks' Shadow-Walker 3D Geo model & texture across all 3 tiers.
 */
public class ShadowAssassinArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation SHADOWWALKER_GEO =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "geo/shadowwalker_armor.geo.json");
    private static final ResourceLocation SHADOWWALKER_TEX =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "textures/models/armor/shadowwalker.png");
    private static final ResourceLocation SHADOWWALKER_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");

    private final int tier;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ItemAttributeModifiers defaultModifiers;

    public ShadowAssassinArmorItem(Holder<ArmorMaterial> material, Type type, int tier) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(type.getDurability(tier == 1 ? 26 : (tier == 2 ? 32 : 38)))
                .rarity(tier == 1 ? Rarity.RARE : Rarity.EPIC)
        );
        this.tier = tier;
        this.defaultModifiers = buildModifiers(type, tier);
    }

    public int getTier() {
        return tier;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return this.defaultModifiers;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return this.defaultModifiers;
    }

    private static ItemAttributeModifiers buildModifiers(Type type, int tier) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = "shadow_assassin_t" + tier + "_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        double[] armorT1 = {2.0, 4.0, 4.0, 2.0};
        double[] armorT2 = {3.0, 5.0, 4.0, 3.0};
        double[] armorT3 = {3.0, 6.0, 5.0, 4.0};
        double[] toughT2 = {0.0, 1.0, 1.0, 0.0};

        double armor = switch (tier) {
            case 1 -> armorT1[idx];
            case 2 -> armorT2[idx];
            default -> armorT3[idx];
        };
        double toughness = switch (tier) {
            case 1 -> 0.0;
            case 2 -> toughT2[idx];
            default -> 1.0;
        };
        double mr = switch (tier) {
            case 1 -> 1.0;
            case 2 -> 1.5;
            default -> 2.0;
        };
        double hp = switch (tier) {
            case 1 -> 1.5;
            case 2 -> 2.5;
            default -> 3.5;
        };
        double atkSpeed = switch (tier) {
            case 1 -> 0.02;
            case 2 -> 0.03;
            default -> 0.04;
        };
        double moveSpeed = switch (tier) {
            case 1 -> 0.01;
            case 2 -> 0.02;
            default -> 0.03;
        };

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        builder.add(
            Attributes.ARMOR,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_armor"), armor, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        if (toughness > 0.0) {
            builder.add(
                Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_toughness"), toughness, AttributeModifier.Operation.ADD_VALUE),
                group
            );
        }
        builder.add(
            SwampWandererMod.MAGIC_RESIST,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), mr, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.MAX_HEALTH,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), hp, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.ATTACK_SPEED,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_attack_speed"), atkSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            group
        );
        builder.add(
            Attributes.MOVEMENT_SPEED,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_move_speed"), moveSpeed, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            group
        );
        return builder.build();
    }

    public static int getEquippedSetTier(LivingEntity entity) {
        if (entity == null) {
            return 0;
        }
        int minTier = Integer.MAX_VALUE;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ShadowAssassinArmorItem piece)) {
                return 0;
            }
            minTier = Math.min(minTier, piece.getTier());
        }
        return minTier == Integer.MAX_VALUE ? 0 : minTier;
    }

    public static float getSetDodgeStaminaDiscount(int setTier) {
        return switch (setTier) {
            case 1 -> 0.10f;
            case 2 -> 0.15f;
            case 3 -> 0.20f;
            default -> 0.0f;
        };
    }

    public static double getSetCritChanceBonus(int setTier) {
        return switch (setTier) {
            case 1 -> 5.0;
            case 2 -> 10.0;
            case 3 -> 15.0;
            default -> 0.0;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String roman = tier == 1 ? "I" : (tier == 2 ? "II" : "III");
        tooltip.add(Component.literal("Рівень покращення: " + roman + " / III").withStyle(tier == 1 ? ChatFormatting.AQUA : ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal("Клас: Асасин (Легка броня)").withStyle(ChatFormatting.GRAY));

        int activeTier = Minecraft.getInstance().player != null ? getEquippedSetTier(Minecraft.getInstance().player) : 0;
        boolean setActive = activeTier > 0;
        int dodgePct = tier == 1 ? 10 : (tier == 2 ? 15 : 20);
        int critPct = tier == 1 ? 5 : (tier == 2 ? 10 : 15);
        tooltip.add(
            Component.literal("Бонус сету (4/4): -" + dodgePct + "% стаміни на dodge, +" + critPct + "% шанс криту")
                .withStyle(setActive ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
        );
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<ShadowAssassinArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new ShadowAssassinGeoModel());
                }
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 0, this::predicate));
    }

    private PlayState predicate(AnimationState<ShadowAssassinArmorItem> state) {
        state.getController().setAnimation(RawAnimation.begin().thenLoop("idle"));
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class ShadowAssassinGeoModel extends GeoModel<ShadowAssassinArmorItem> {
        @Override
        public ResourceLocation getModelResource(ShadowAssassinArmorItem animatable) {
            return SHADOWWALKER_GEO;
        }

        @Override
        public ResourceLocation getTextureResource(ShadowAssassinArmorItem animatable) {
            return SHADOWWALKER_TEX;
        }

        @Override
        public ResourceLocation getAnimationResource(ShadowAssassinArmorItem animatable) {
            return SHADOWWALKER_ANIM;
        }
    }
}
