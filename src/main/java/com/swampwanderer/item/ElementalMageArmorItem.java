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
 * Mid-game Elemental Mage armor sets (Tiers I-III, no 4/4 set bonus):
 * - PYROMANCER (fire_spell_power)
 * - ELECTROMANCER (lightning_spell_power)
 * - CRYOMANCER (ice_spell_power)
 */
public class ElementalMageArmorItem extends ArmorItem implements GeoItem {
    public enum Element {
        PYROMANCER(
            "pyromancer",
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "geo/pyromancer_armor.geo.json"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "textures/models/armor/pyromancer.png"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "fire_spell_power"),
            "Клас: Маг Стихій — Вогонь (Легка броня)",
            ChatFormatting.RED
        ),
        ELECTROMANCER(
            "electromancer",
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "geo/electromancer_armor.geo.json"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "textures/models/armor/electromancer.png"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "lightning_spell_power"),
            "Клас: Маг Стихій — Блискавка (Легка броня)",
            ChatFormatting.AQUA
        ),
        CRYOMANCER(
            "cryomancer",
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "geo/cryomancer_armor.geo.json"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "textures/models/armor/cryomancer.png"),
            ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "ice_spell_power"),
            "Клас: Маг Стихій — Лід (Легка броня)",
            ChatFormatting.BLUE
        );

        final String idPrefix;
        final ResourceLocation geoModel;
        final ResourceLocation texture;
        final ResourceLocation spellPowerAttr;
        final String classLabel;
        final ChatFormatting accent;

        Element(
            String idPrefix,
            ResourceLocation geoModel,
            ResourceLocation texture,
            ResourceLocation spellPowerAttr,
            String classLabel,
            ChatFormatting accent
        ) {
            this.idPrefix = idPrefix;
            this.geoModel = geoModel;
            this.texture = texture;
            this.spellPowerAttr = spellPowerAttr;
            this.classLabel = classLabel;
            this.accent = accent;
        }
    }

    private static final ResourceLocation WIZARD_ARMOR_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");
    private static final ResourceLocation ISS_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");
    private static final ResourceLocation ISS_MANA_REGEN =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen");
    private static final ResourceLocation ISS_COOLDOWN_REDUCTION =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "cooldown_reduction");

    private final Element element;
    private final int tier;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers defaultModifiers;
    private int cachedConfigVersion = -1;

    public ElementalMageArmorItem(Holder<ArmorMaterial> material, Type type, Element element, int tier) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(getStats(element, tier).durability)
                .rarity(tier == 1 ? Rarity.RARE : Rarity.EPIC)
        );
        this.element = element;
        this.tier = tier;
        this.defaultModifiers = buildModifiers(type, element, tier);
        this.cachedConfigVersion = ArmorBalanceConfig.getVersion();
    }

    private static ArmorBalanceConfig.TierStats getStats(Element element, int tier) {
        ArmorBalanceConfig cfg = ArmorBalanceConfig.get();
        return switch (element) {
            case PYROMANCER -> cfg.getPyromancer(tier);
            case ELECTROMANCER -> cfg.getElectromancer(tier);
            case CRYOMANCER -> cfg.getCryomancer(tier);
        };
    }

    public Element getElement() {
        return element;
    }

    public int getTier() {
        return tier;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return getStats(this.element, this.tier).durability;
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = ArmorBalanceConfig.getVersion();
        if (this.cachedConfigVersion != v) {
            this.defaultModifiers = buildModifiers(this.type, this.element, this.tier);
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

    private static ItemAttributeModifiers buildModifiers(Type type, Element element, int tier) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = element.idPrefix + "_t" + tier + "_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        ArmorBalanceConfig.TierStats s = getStats(element, tier);
        double armor = ArmorBalanceConfig.splitSlotHalfStep(s.armor, idx);
        double toughness = ArmorBalanceConfig.splitSlotHalfStep(s.toughness, idx);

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
            Attributes.MAX_HEALTH,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), s.maxHealth / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            SwampWandererMod.MAGIC_RESIST,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), s.magicResist / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        if (s.elementalSpellPowerPct > 0.0) {
            BuiltInRegistries.ATTRIBUTE.getHolder(element.spellPowerAttr).ifPresent(attr ->
                builder.add(
                    attr,
                    new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_elem_power"), s.elementalSpellPowerPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    group
                )
            );
        }
        if (s.maxMana > 0.0) {
            BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MAX_MANA).ifPresent(attr ->
                builder.add(
                    attr,
                    new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_mana"), s.maxMana / 4.0, AttributeModifier.Operation.ADD_VALUE),
                    group
                )
            );
        }
        if (s.manaRegenPct > 0.0) {
            BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MANA_REGEN).ifPresent(attr ->
                builder.add(
                    attr,
                    new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_mana_regen"), s.manaRegenPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    group
                )
            );
        }
        if (s.cdrPct > 0.0) {
            BuiltInRegistries.ATTRIBUTE.getHolder(ISS_COOLDOWN_REDUCTION).ifPresent(attr ->
                builder.add(
                    attr,
                    new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_cdr"), s.cdrPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                    group
                )
            );
        }
        return builder.build();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String roman = tier == 1 ? "I" : (tier == 2 ? "II" : "III");
        tooltip.add(Component.literal("Рівень покращення: " + roman + " / III").withStyle(tier == 1 ? ChatFormatting.AQUA : ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal(element.classLabel).withStyle(element.accent));
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<ElementalMageArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new ElementalGeoModel(ElementalMageArmorItem.this.element));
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

    private PlayState predicate(AnimationState<ElementalMageArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class ElementalGeoModel extends GeoModel<ElementalMageArmorItem> {
        private final Element element;

        private ElementalGeoModel(Element element) {
            this.element = element;
        }

        @Override
        public ResourceLocation getModelResource(ElementalMageArmorItem animatable) {
            return element.geoModel;
        }

        @Override
        public ResourceLocation getTextureResource(ElementalMageArmorItem animatable) {
            return element.texture;
        }

        @Override
        public ResourceLocation getAnimationResource(ElementalMageArmorItem animatable) {
            return WIZARD_ARMOR_ANIM;
        }
    }
}
