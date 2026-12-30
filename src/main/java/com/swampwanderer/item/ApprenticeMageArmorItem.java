package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * Starter Mage armor set ("Одіяння Учня-Мага", UNCOMMON, 500 durability, no 4/4 set bonus).
 */
public class ApprenticeMageArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation GEO_MODEL =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/apprentice_mage.geo.json");
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/apprentice_mage.png");
    private static final ResourceLocation ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");

    private static final ResourceLocation ISS_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");
    private static final ResourceLocation ISS_MANA_REGEN =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen");
    private static final ResourceLocation ISS_COOLDOWN_REDUCTION =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers defaultModifiers;
    private int cachedConfigVersion = -1;

    public ApprenticeMageArmorItem(Holder<ArmorMaterial> material, Type type) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(ArmorBalanceConfig.get().apprenticeMage.durability)
                .rarity(Rarity.UNCOMMON)
        );
        this.defaultModifiers = buildModifiers(type);
        this.cachedConfigVersion = ArmorBalanceConfig.getVersion();
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return ArmorBalanceConfig.get().apprenticeMage.durability;
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = ArmorBalanceConfig.getVersion();
        if (this.cachedConfigVersion != v) {
            this.defaultModifiers = buildModifiers(this.type);
            this.cachedConfigVersion = v;
        }
        return this.defaultModifiers;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return getLiveModifiers();
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return getLiveModifiers();
    }

    private static ItemAttributeModifiers buildModifiers(Type type) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = "apprentice_mage_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        ArmorBalanceConfig.TierStats s = ArmorBalanceConfig.get().apprenticeMage;
        // Exact slot shares matching 1.5 / 3.0 / 2.0 / 1.5 for 8.0 total armor
        double[] armorWeights = {1.5 / 8.0, 3.0 / 8.0, 2.0 / 8.0, 1.5 / 8.0};
        double armor = Math.round(s.armor * armorWeights[idx] * 2.0) / 2.0;

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        builder.add(
            Attributes.ARMOR,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_armor"), armor, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        if (s.toughness > 0.0) {
            builder.add(
                Attributes.ARMOR_TOUGHNESS,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_toughness"), s.toughness / 4.0, AttributeModifier.Operation.ADD_VALUE),
                group
            );
        }
        builder.add(
            Attributes.MAX_HEALTH,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), s.maxHealth / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            SwampWandererMod.MAGIC_RESIST,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), s.magicResist / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );

        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MAX_MANA).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_mana"), s.maxMana / 4.0, AttributeModifier.Operation.ADD_VALUE),
                group
            )
        );
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MANA_REGEN).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_mana_regen"), s.manaRegenPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            )
        );
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_COOLDOWN_REDUCTION).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_cdr"), s.cdrPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            )
        );

        return builder.build();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("Клас: Маг (Початкова легка броня)").withStyle(ChatFormatting.AQUA));
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<ApprenticeMageArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new ApprenticeMageGeoModel());
                }
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 0, this::predicate));
    }

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().thenLoop("idle");

    private PlayState predicate(AnimationState<ApprenticeMageArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class ApprenticeMageGeoModel extends GeoModel<ApprenticeMageArmorItem> {
        @Override
        public ResourceLocation getModelResource(ApprenticeMageArmorItem animatable) {
            return GEO_MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(ApprenticeMageArmorItem animatable) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(ApprenticeMageArmorItem animatable) {
            return ANIM;
        }
    }
}
