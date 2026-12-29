package com.swampwanderer.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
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
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Late-game Assassin armor set ("Покрови Скверни", Tier I & Tier II [Awakened]).
 * Uses dedicated native 128x128 GeckoLib models and emissive glow layers.
 */
public class BlightShroudArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation GEO_T1 =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/blight_shroud_t1.geo.json");
    private static final ResourceLocation GEO_T2 =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/blight_shroud_t2.geo.json");
    private static final ResourceLocation TEX_T1 =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/blight_shroud_t1.png");
    private static final ResourceLocation TEX_T2 =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/blight_shroud_t2.png");
    private static final ResourceLocation TEX_T1_E =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/blight_shroud_t1_e.png");
    private static final ResourceLocation TEX_T2_E =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/blight_shroud_t2_e.png");
    private static final ResourceLocation SHARED_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");
    private static final ResourceLocation WATER_EFFICIENCY_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "blight_shroud_water_resilience");
    private static final ResourceLocation ISS_ROOT_EFFECT_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "root");

    private final int tier;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers defaultModifiers;
    private int cachedConfigVersion = -1;

    public BlightShroudArmorItem(Holder<ArmorMaterial> material, Type type, int tier) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(ArmorBalanceConfig.get().getBlight(tier).durability)
                .rarity(Rarity.EPIC)
        );
        this.tier = tier;
        this.defaultModifiers = buildModifiers(type, tier);
        this.cachedConfigVersion = ArmorBalanceConfig.getVersion();
    }

    public int getTier() {
        return tier;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return ArmorBalanceConfig.get().getBlight(this.tier).durability;
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = ArmorBalanceConfig.getVersion();
        if (this.cachedConfigVersion != v) {
            this.defaultModifiers = buildModifiers(this.type, this.tier);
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

    private static ItemAttributeModifiers buildModifiers(Type type, int tier) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = "blight_shroud_t" + tier + "_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        ArmorBalanceConfig.TierStats s = ArmorBalanceConfig.get().getBlight(tier);
        double armor = ArmorBalanceConfig.splitSlotHalfStep(s.armor, idx);
        double toughness = ArmorBalanceConfig.splitSlotHalfStep(s.toughness, idx);
        double mr = s.magicResist / 4.0;
        double hp = s.maxHealth / 4.0;
        double atkSpeed = s.attackSpeedPct / 4.0;
        double moveSpeed = s.moveSpeedPct / 4.0;

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        builder.add(
            Attributes.ARMOR,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_armor"), armor, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.ARMOR_TOUGHNESS,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_toughness"), toughness, AttributeModifier.Operation.ADD_VALUE),
            group
        );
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

    /**
     * Allows mixing Tier I and Tier II pieces; counts the full set bonus by the lowest equipped tier.
     */
    public static int getEquippedSetTier(LivingEntity entity) {
        if (entity == null) {
            return 0;
        }
        int minTier = Integer.MAX_VALUE;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof BlightShroudArmorItem piece)) {
                return 0;
            }
            minTier = Math.min(minTier, piece.getTier());
        }
        return minTier == Integer.MAX_VALUE ? 0 : minTier;
    }

    public static float getSetDodgeStaminaDiscount(int setTier) {
        return switch (setTier) {
            case 1 -> 0.25f;
            case 2 -> 0.30f;
            default -> 0.0f;
        };
    }

    public static double getSetCritChanceBonus(int setTier) {
        return switch (setTier) {
            case 1 -> 18.0;
            case 2 -> 22.0;
            default -> 0.0;
        };
    }

    public static boolean isSwampResilienceBlockedEffect(Holder<net.minecraft.world.effect.MobEffect> effect) {
        if (effect == null) {
            return false;
        }
        if (effect.equals(MobEffects.POISON)
            || effect.equals(MobEffects.MOVEMENT_SLOWDOWN)
            || effect.equals(SwampWandererMod.ROOT_STUN)) {
            return true;
        }
        return effect.unwrapKey().map(k -> k.location().equals(ISS_ROOT_EFFECT_ID)).orElse(false);
    }

    /**
     * Applies "Болотна стійкість" (immunity to Poison, water/swamp slowdown, and root/immobilize effects).
     */
    public static void tickSwampResilience(Player player) {
        if (player == null) {
            return;
        }
        boolean active = getEquippedSetTier(player) >= 1;
        if (active) {
            List<Holder<net.minecraft.world.effect.MobEffect>> toRemove = new ArrayList<>();
            for (MobEffectInstance inst : player.getActiveEffects()) {
                if (isSwampResilienceBlockedEffect(inst.getEffect())) {
                    toRemove.add(inst.getEffect());
                }
            }
            for (Holder<net.minecraft.world.effect.MobEffect> eff : toRemove) {
                player.removeEffect(eff);
            }
            if (IronsSpellbooksCompat.isRooted(player)) {
                BuiltInRegistries.MOB_EFFECT.getHolder(ISS_ROOT_EFFECT_ID).ifPresent(player::removeEffect);
            }
        }
        AttributeInstance waterEff = player.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY);
        if (waterEff != null) {
            boolean hasMod = waterEff.hasModifier(WATER_EFFICIENCY_MOD_ID);
            if (active && !hasMod) {
                waterEff.addTransientModifier(new AttributeModifier(
                    WATER_EFFICIENCY_MOD_ID,
                    1.0,
                    AttributeModifier.Operation.ADD_VALUE
                ));
            } else if (!active && hasMod) {
                waterEff.removeModifier(WATER_EFFICIENCY_MOD_ID);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (tier == 1) {
            tooltip.add(Component.literal("Рівень пробудження: I / II (Викувано з Болотяного сплаву й коріння Вінця)")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else {
            tooltip.add(Component.literal("Рівень пробудження: II / II (Пробуджено силою Філактерії Ліча)")
                .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.literal("Клас: Асасин (Легка броня)").withStyle(ChatFormatting.GRAY));

        Player localPlayer = net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
            ? ClientPlayerBridge.getLocalPlayer() : null;
        int activeTier = localPlayer != null ? getEquippedSetTier(localPlayer) : 0;
        boolean setActive = activeTier >= tier;
        int dodgePct = tier == 1 ? 25 : 30;
        int critPct = tier == 1 ? 18 : 22;
        tooltip.add(
            Component.literal("Бонус сету (4/4): -" + dodgePct + "% стаміни на dodge, +" + critPct + "% шанс криту")
                .withStyle(setActive ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
        );
        tooltip.add(
            Component.literal("«Болотна стійкість»: імунітет до Отрути, води/сповільнення та коріння")
                .withStyle(setActive ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
        );
        if (tier == 2) {
            tooltip.add(
                Component.literal("«Жнива Скверни»: крит накладає роз'їдання на 4 с (-12% ефективної броні)")
                    .withStyle(setActive ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY)
            );
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<BlightShroudArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new SharedBlightShroudGeoModel(BlightShroudArmorItem.this.tier));
                    this.renderer.addRenderLayer(new EmissiveGlowLayer(this.renderer));
                }
                return this.renderer;
            }
        });
    }

    private static final class EmissiveGlowLayer extends GeoRenderLayer<BlightShroudArmorItem> {
        private EmissiveGlowLayer(GeoRenderer<BlightShroudArmorItem> renderer) {
            super(renderer);
        }

        @Override
        public void render(
            PoseStack poseStack,
            BlightShroudArmorItem animatable,
            BakedGeoModel bakedModel,
            RenderType renderType,
            MultiBufferSource bufferSource,
            VertexConsumer buffer,
            float partialTick,
            int packedLight,
            int packedOverlay
        ) {
            ResourceLocation em = animatable.getTier() == 2 ? TEX_T2_E : TEX_T1_E;
            RenderType glowType = RenderType.eyes(em);
            getRenderer().reRender(
                bakedModel,
                poseStack,
                bufferSource,
                animatable,
                glowType,
                bufferSource.getBuffer(glowType),
                partialTick,
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                0xFFFFFFFF
            );
        }
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 0, this::predicate));
    }

    private static final RawAnimation IDLE_ANIM = RawAnimation.begin().thenLoop("idle");

    private PlayState predicate(AnimationState<BlightShroudArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class ClientPlayerBridge {
        private static Player getLocalPlayer() {
            return net.minecraft.client.Minecraft.getInstance().player;
        }
    }

    private static final class SharedBlightShroudGeoModel extends GeoModel<BlightShroudArmorItem> {
        private final ResourceLocation geoModel;
        private final ResourceLocation texture;

        private SharedBlightShroudGeoModel(int tier) {
            this.geoModel = tier == 2 ? GEO_T2 : GEO_T1;
            this.texture = tier == 2 ? TEX_T2 : TEX_T1;
        }

        @Override
        public ResourceLocation getModelResource(BlightShroudArmorItem animatable) {
            return this.geoModel;
        }

        @Override
        public ResourceLocation getTextureResource(BlightShroudArmorItem animatable) {
            return this.texture;
        }

        @Override
        public ResourceLocation getAnimationResource(BlightShroudArmorItem animatable) {
            return SHARED_ANIM;
        }
    }
}
