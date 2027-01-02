package com.swampwanderer.item;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.classes.ClassConfigManager;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import java.util.List;
import java.util.function.Consumer;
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
import net.minecraft.world.entity.player.Player;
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

/**
 * Late-game Monk light armor set ("Одяг Паломника"), native 128x128 GeckoLib model.
 * Full 4/4 bonus (+25 Max Faith, +10% Faith buff effectiveness) is applied by MonkFaithSystem.
 */
public class PilgrimAttireArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation GEO_MODEL =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/pilgrim_attire.geo.json");
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/pilgrim_attire.png");
    private static final ResourceLocation SHARED_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");
    private static final ResourceLocation EF_STUN_ARMOR =
        ResourceLocation.fromNamespaceAndPath("epicfight", "stun_armor");
    private static final ResourceLocation EF_STAMINA_REGEN =
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers defaultModifiers;
    private int cachedConfigVersion = -1;

    public PilgrimAttireArmorItem(Holder<ArmorMaterial> material, Type type) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(ArmorBalanceConfig.get().pilgrimAttire.durability)
                .rarity(Rarity.EPIC)
        );
        this.defaultModifiers = buildModifiers(type);
        this.cachedConfigVersion = ArmorBalanceConfig.getVersion();
    }

    public static boolean hasFullSet(Player player) {
        if (player == null) {
            return false;
        }
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof PilgrimAttireArmorItem
            && player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof PilgrimAttireArmorItem
            && player.getItemBySlot(EquipmentSlot.LEGS).getItem() instanceof PilgrimAttireArmorItem
            && player.getItemBySlot(EquipmentSlot.FEET).getItem() instanceof PilgrimAttireArmorItem;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return ArmorBalanceConfig.get().pilgrimAttire.durability;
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
        String key = "pilgrim_attire_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };
        ArmorBalanceConfig.TierStats s = ArmorBalanceConfig.get().pilgrimAttire;
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.builder();

        double armor = ArmorBalanceConfig.splitSlotHalfStep(s.armor, idx);
        double toughness = ArmorBalanceConfig.splitSlotHalfStep(s.toughness, idx);
        double health = ArmorBalanceConfig.splitSlotHalfStep(s.maxHealth, idx);
        if (armor > 0.0) {
            b.add(Attributes.ARMOR, new AttributeModifier(modId(key + "_armor"), armor, AttributeModifier.Operation.ADD_VALUE), group);
        }
        if (toughness > 0.0) {
            b.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(modId(key + "_toughness"), toughness, AttributeModifier.Operation.ADD_VALUE), group);
        }
        if (health > 0.0) {
            b.add(Attributes.MAX_HEALTH, new AttributeModifier(modId(key + "_hp"), health, AttributeModifier.Operation.ADD_VALUE), group);
        }

        double maxFaith = switch (type) {
            case HELMET -> 25.0;
            case CHESTPLATE -> 45.0;
            case LEGGINGS -> 35.0;
            default -> 25.0;
        };
        b.add(SwampWandererMod.MAX_FAITH, new AttributeModifier(modId(key + "_max_faith"), maxFaith, AttributeModifier.Operation.ADD_VALUE), group);

        switch (type) {
            case HELMET -> {
                if (s.attackSpeedPct > 0.0) {
                    b.add(Attributes.ATTACK_SPEED, new AttributeModifier(modId(key + "_atk_spd"), s.attackSpeedPct, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), group);
                }
            }
            case CHESTPLATE -> BuiltInRegistries.ATTRIBUTE.getHolder(EF_STUN_ARMOR).ifPresent(attr ->
                b.add(attr, new AttributeModifier(modId(key + "_poise"), 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), group));
            case LEGGINGS -> BuiltInRegistries.ATTRIBUTE.getHolder(EF_STAMINA_REGEN).ifPresent(attr ->
                b.add(attr, new AttributeModifier(modId(key + "_stam_regen"), 0.10, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), group));
            default -> {
                if (s.moveSpeedPct > 0.0) {
                    b.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(modId(key + "_move_spd"), s.moveSpeedPct, AttributeModifier.Operation.ADD_MULTIPLIED_BASE), group);
                }
            }
        }
        return b.build();
    }

    private static ResourceLocation modId(String path) {
        return ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, path);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.class").withStyle(ChatFormatting.GOLD));
        switch (this.type) {
            case HELMET -> tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.helmet").withStyle(ChatFormatting.YELLOW));
            case CHESTPLATE -> tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.chestplate").withStyle(ChatFormatting.YELLOW));
            case LEGGINGS -> tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.leggings").withStyle(ChatFormatting.YELLOW));
            default -> tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.boots").withStyle(ChatFormatting.YELLOW));
        }
        int setFaith = (int) Math.round(ClassConfigManager.get().monk.pilgrimSetMaxFaithBonus);
        int setBuffPct = (int) Math.round(ClassConfigManager.get().monk.pilgrimSetFaithBuffMult * 100.0);
        tooltip.add(Component.translatable("tooltip.swampwanderer.pilgrim_attire.set_bonus", setFaith, setBuffPct).withStyle(ChatFormatting.GREEN));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<PilgrimAttireArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new PilgrimGeoModel());
                }
                return this.renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 0, this::predicate));
    }

    private PlayState predicate(AnimationState<PilgrimAttireArmorItem> state) {
        state.getController().setAnimation(RawAnimation.begin().thenLoop("idle"));
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class PilgrimGeoModel extends GeoModel<PilgrimAttireArmorItem> {
        @Override
        public ResourceLocation getModelResource(PilgrimAttireArmorItem animatable) {
            return GEO_MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(PilgrimAttireArmorItem animatable) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(PilgrimAttireArmorItem animatable) {
            return SHARED_ANIM;
        }
    }
}
