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
 * Mid-game class armor sets (Tiers I-III) reusing Iron's Spellbooks 3D Geo models & textures:
 * - ALCHEMIST ("plague_alchemist_t{1,2,3}_*", Plagued visual)
 * - HEALER ("sanctuary_healer_t{1,2,3}_*", Priest visual)
 */
public class ClassGeoArmorItem extends ArmorItem implements GeoItem {
    public enum ArmorRole {
        ALCHEMIST(
            "plague_alchemist",
            "Клас: Алхімік (Легка броня)",
            ChatFormatting.DARK_GREEN
        ),
        HEALER(
            "sanctuary_healer",
            "Клас: Хілер (Легка броня)",
            ChatFormatting.GOLD
        );

        final String idPrefix;
        final ResourceLocation geoModel;
        final ResourceLocation[] textures;
        final String classLabel;
        final ChatFormatting accent;

        ArmorRole(
            String idPrefix,
            String classLabel,
            ChatFormatting accent
        ) {
            this.idPrefix = idPrefix;
            this.geoModel = ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/" + idPrefix + ".geo.json");
            this.textures = new ResourceLocation[] {
                ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + idPrefix + "_t1.png"),
                ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + idPrefix + "_t2.png"),
                ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + idPrefix + "_t3.png"),
            };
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

    private final ArmorRole role;
    private final int tier;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ItemAttributeModifiers defaultModifiers;
    private int cachedConfigVersion = -1;

    public ClassGeoArmorItem(Holder<ArmorMaterial> material, Type type, ArmorRole role, int tier) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(getConfiguredDurability(role, tier))
                .rarity(tier == 1 ? Rarity.RARE : Rarity.EPIC)
        );
        this.role = role;
        this.tier = tier;
        this.defaultModifiers = buildModifiers(type, role, tier);
        this.cachedConfigVersion = ArmorBalanceConfig.getVersion();
    }

    private static int getConfiguredDurability(ArmorRole role, int tier) {
        ArmorBalanceConfig cfg = ArmorBalanceConfig.get();
        return role == ArmorRole.ALCHEMIST
            ? cfg.getAlchemist(tier).durability
            : cfg.getHealer(tier).durability;
    }

    public ArmorRole getRole() {
        return role;
    }

    public int getTier() {
        return tier;
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return getConfiguredDurability(this.role, this.tier);
    }

    private ItemAttributeModifiers getLiveModifiers() {
        int v = ArmorBalanceConfig.getVersion();
        if (this.cachedConfigVersion != v) {
            this.defaultModifiers = buildModifiers(this.type, this.role, this.tier);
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

    private static ItemAttributeModifiers buildModifiers(Type type, ArmorRole role, int tier) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = role.idPrefix + "_t" + tier + "_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        ArmorBalanceConfig cfg = ArmorBalanceConfig.get();
        ArmorBalanceConfig.TierStats s = role == ArmorRole.ALCHEMIST
            ? cfg.getAlchemist(tier)
            : cfg.getHealer(tier);

        double armor = ArmorBalanceConfig.splitSlotHalfStep(s.armor, idx);
        double toughness = ArmorBalanceConfig.splitSlotHalfStep(s.toughness, idx);
        double hp = s.maxHealth / 4.0;
        double mr = s.magicResist / 4.0;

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
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), hp, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            SwampWandererMod.MAGIC_RESIST,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), mr, AttributeModifier.Operation.ADD_VALUE),
            group
        );

        if (s.moveSpeedPct > 0.0) {
            builder.add(
                Attributes.MOVEMENT_SPEED,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_move_speed"), s.moveSpeedPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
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

    public static int getEquippedSetTier(LivingEntity entity, ArmorRole role) {
        if (entity == null) {
            return 0;
        }
        int minTier = Integer.MAX_VALUE;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ClassGeoArmorItem piece) || piece.getRole() != role) {
                return 0;
            }
            minTier = Math.min(minTier, piece.getTier());
        }
        return minTier == Integer.MAX_VALUE ? 0 : minTier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String roman = tier == 1 ? "I" : (tier == 2 ? "II" : "III");
        tooltip.add(Component.literal("Рівень покращення: " + roman + " / III").withStyle(tier == 1 ? ChatFormatting.AQUA : ChatFormatting.LIGHT_PURPLE));
        tooltip.add(Component.literal(role.classLabel).withStyle(role.accent));

        if (role == ArmorRole.ALCHEMIST) {
            ArmorBalanceConfig cfg = ArmorBalanceConfig.get();
            net.minecraft.world.entity.player.Player localPlayer = net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
                ? ClientPlayerBridge.getLocalPlayer() : null;
            boolean setActive = localPlayer != null && getEquippedSetTier(localPlayer, role) >= tier;
            ChatFormatting setColor = setActive ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY;
            int redPct = (int) Math.round(cfg.getAlchemist(tier).poisonWitherReductionPct * 100);
            tooltip.add(Component.literal("Опір отруті/гнилі (4/4): -" + redPct + "% тривалості" + (tier >= 3 ? " + імунітет до своїх хмар" : ""))
                .withStyle(setColor));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<ClassGeoArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new RoleGeoModel(ClassGeoArmorItem.this.role));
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

    private PlayState predicate(AnimationState<ClassGeoArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class ClientPlayerBridge {
        private static net.minecraft.world.entity.player.Player getLocalPlayer() {
            return net.minecraft.client.Minecraft.getInstance().player;
        }
    }

    private static final class RoleGeoModel extends GeoModel<ClassGeoArmorItem> {
        private final ArmorRole role;

        private RoleGeoModel(ArmorRole role) {
            this.role = role;
        }

        @Override
        public ResourceLocation getModelResource(ClassGeoArmorItem animatable) {
            return role.geoModel;
        }

        @Override
        public ResourceLocation getTextureResource(ClassGeoArmorItem animatable) {
            return role.textures[Math.clamp(animatable.getTier() - 1, 0, 2)];
        }

        @Override
        public ResourceLocation getAnimationResource(ClassGeoArmorItem animatable) {
            return WIZARD_ARMOR_ANIM;
        }
    }
}
