package com.swampwanderer.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Tank (Goblin Slayer -> Ironclad Bastion -> Dreadnought Paragon)
 * and Berserker (Gladiator -> Bloodsand Champion -> Crimson Paragon) armor lines.
 */
public class WarriorSubclassArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation WIZARD_ARMOR_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");

    public enum WarriorSet {
        // Tank (Heavy Armor)
        GOBLIN_SLAYER_T1(
            "goblin_slayer_t1", "goblin_slayer", false, 1,
            850, new int[] {4, 6, 5, 3}, 3.0, 10.0, 6.0, 0.20, 0.0, 0.0,
            "Танк (Важка броня) — Вбивця Гоблінів I", null, ChatFormatting.GRAY
        ),
        GOBLIN_SLAYER_T2(
            "goblin_slayer_t2", "goblin_slayer", false, 2,
            1100, new int[] {5, 7, 6, 4}, 5.0, 16.0, 8.0, 0.30, 0.0, 0.0,
            "Танк (Важка броня) — Вбивця Гоблінів II", null, ChatFormatting.BLUE
        ),
        GOBLIN_SLAYER_T3(
            "goblin_slayer_t3", "goblin_slayer", false, 2,
            1350, new int[] {6, 8, 7, 5}, 8.0, 22.0, 10.0, 0.40, 0.0, 0.0,
            "Танк (Важка броня) — Вбивця Гоблінів III", null, ChatFormatting.DARK_PURPLE
        ),
        IRONCLAD_BASTION(
            "ironclad_bastion", "ironclad_bastion", true, 2,
            1600, new int[] {7, 9, 8, 6}, 11.0, 30.0, 12.0, 0.50, 0.0, 0.0,
            "Танк Лейт T1 — Залізний Бастіон", null, ChatFormatting.DARK_PURPLE
        ),
        DREADNOUGHT_PARAGON(
            "dreadnought_paragon", "dreadnought_paragon", true, 3,
            1900, new int[] {8, 10, 9, 7}, 14.0, 38.0, 14.0, 0.60, 0.0, 0.0,
            "Танк Лейт T2 — Парагон Дредноута",
            "4/4 Сет-бонус: Залізний бастіон (<60% HP -> Поглинання II + Опір I)", ChatFormatting.GOLD
        ),
        // Berserker (Medium Armor)
        GLADIATOR_T1(
            "gladiator_t1", "gladiator", false, 1,
            800, new int[] {3, 5, 4, 3}, 2.0, 8.0, 4.0, 0.0, 0.06, 0.04,
            "Берсерк (Середня броня) — Гладіатор I", null, ChatFormatting.RED
        ),
        GLADIATOR_T2(
            "gladiator_t2", "gladiator", false, 2,
            1050, new int[] {4, 6, 5, 3}, 4.0, 14.0, 6.0, 0.0, 0.10, 0.06,
            "Берсерк (Середня броня) — Гладіатор II", null, ChatFormatting.RED
        ),
        GLADIATOR_T3(
            "gladiator_t3", "gladiator", false, 2,
            1300, new int[] {5, 7, 5, 4}, 6.0, 20.0, 8.0, 0.0, 0.14, 0.08,
            "Берсерк (Середня броня) — Гладіатор III", null, ChatFormatting.DARK_RED
        ),
        BLOODSAND_CHAMPION(
            "bloodsand_champion", "bloodsand_champion", true, 2,
            1550, new int[] {5, 8, 6, 5}, 8.0, 26.0, 10.0, 0.0, 0.18, 0.12,
            "Берсерк Лейт T1 — Чемпіон Кривавого Піску", null, ChatFormatting.DARK_RED
        ),
        CRIMSON_PARAGON(
            "crimson_paragon", "crimson_paragon", true, 3,
            1800, new int[] {6, 9, 7, 6}, 10.0, 32.0, 12.0, 0.0, 0.24, 0.16,
            "Берсерк Лейт T2 — Багряний Парагон",
            "4/4 Сет-бонус: Жага крові (<70% HP -> +2 HP вампіризм + Сила I)", ChatFormatting.GOLD
        );

        public final String itemPrefix;
        final ResourceLocation geoModel;
        final ResourceLocation texture;
        final ResourceLocation emissiveTexture;
        final boolean hasEmissive;
        final int reforgeTier;
        final int durability;
        final int[] armorPerSlot;
        final double totalToughness;
        final double totalMaxHealth;
        final double totalMagicResist;
        final double totalKnockbackResist;
        final double attackDamagePct;
        final double attackSpeedPct;
        final String label;
        final String setBonusTooltip;
        final ChatFormatting accent;

        WarriorSet(
            String itemPrefix,
            String modelName,
            boolean hasEmissive,
            int reforgeTier,
            int durability,
            int[] armorPerSlot,
            double totalToughness,
            double totalMaxHealth,
            double totalMagicResist,
            double totalKnockbackResist,
            double attackDamagePct,
            double attackSpeedPct,
            String label,
            String setBonusTooltip,
            ChatFormatting accent
        ) {
            this.itemPrefix = itemPrefix;
            this.geoModel = ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/" + modelName + ".geo.json");
            this.texture = ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + itemPrefix + ".png");
            this.emissiveTexture = hasEmissive
                ? ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + modelName + "_e.png")
                : null;
            this.hasEmissive = hasEmissive;
            this.reforgeTier = reforgeTier;
            this.durability = durability;
            this.armorPerSlot = armorPerSlot;
            this.totalToughness = totalToughness;
            this.totalMaxHealth = totalMaxHealth;
            this.totalMagicResist = totalMagicResist;
            this.totalKnockbackResist = totalKnockbackResist;
            this.attackDamagePct = attackDamagePct;
            this.attackSpeedPct = attackSpeedPct;
            this.label = label;
            this.setBonusTooltip = setBonusTooltip;
            this.accent = accent;
        }

        public int reforgeTier() {
            return reforgeTier;
        }

        public boolean isGladiator() {
            return this == GLADIATOR_T1
                || this == GLADIATOR_T2
                || this == GLADIATOR_T3;
        }
    }

    private static final String NBT_BULWARK_CD = "swampwanderer_tank_bulwark_cd";
    private static final String NBT_BLOODLUST_CD = "swampwanderer_berserk_bloodlust_cd";
    private static final long BULWARK_COOLDOWN_TICKS = 200L;
    private static final long BLOODLUST_COOLDOWN_TICKS = 100L;

    private final WarriorSet warriorSet;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private volatile ItemAttributeModifiers defaultModifiers;

    public WarriorSubclassArmorItem(Holder<ArmorMaterial> material, Type type, WarriorSet warriorSet) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(warriorSet.durability)
                .rarity(warriorSet.reforgeTier == 1 ? Rarity.RARE : Rarity.EPIC)
        );
        this.warriorSet = warriorSet;
    }

    public WarriorSet getWarriorSet() {
        return warriorSet;
    }

    private ItemAttributeModifiers getOrBuildModifiers() {
        ItemAttributeModifiers mods = this.defaultModifiers;
        if (mods == null) {
            mods = buildModifiers(this.type, this.warriorSet);
            this.defaultModifiers = mods;
        }
        return mods;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return getOrBuildModifiers();
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return getOrBuildModifiers();
    }

    private static ItemAttributeModifiers buildModifiers(Type type, WarriorSet set) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = set.itemPrefix + "_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        builder.add(
            Attributes.ARMOR,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_armor"), set.armorPerSlot[idx], AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.ARMOR_TOUGHNESS,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_toughness"), set.totalToughness / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.MAX_HEALTH,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), set.totalMaxHealth / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            SwampWandererMod.MAGIC_RESIST,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), set.totalMagicResist / 4.0, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        if (set.totalKnockbackResist > 0.0) {
            builder.add(
                Attributes.KNOCKBACK_RESISTANCE,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_kb_resist"), set.totalKnockbackResist / 4.0, AttributeModifier.Operation.ADD_VALUE),
                group
            );
        }
        if (set.attackDamagePct > 0.0) {
            builder.add(
                Attributes.ATTACK_DAMAGE,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_atk_dmg"), set.attackDamagePct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            );
        }
        if (set.attackSpeedPct > 0.0) {
            builder.add(
                Attributes.ATTACK_SPEED,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_atk_spd"), set.attackSpeedPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            );
        }
        return builder.build();
    }

    public static boolean hasFullSet(LivingEntity entity, WarriorSet targetSet) {
        if (entity == null) {
            return false;
        }
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof WarriorSubclassArmorItem item)
                || item.getWarriorSet() != targetSet) {
                return false;
            }
        }
        return true;
    }

    public static void triggerTankBulwark(ServerPlayer player) {
        if (player.getHealth() >= player.getMaxHealth() * 0.60F) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now < player.getPersistentData().getLong(NBT_BULWARK_CD)) {
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 1));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 0));
        level.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 16, 0.6, 0.5, 0.6, 0.12);
        level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.85F, 0.90F);
        player.getPersistentData().putLong(NBT_BULWARK_CD, now + BULWARK_COOLDOWN_TICKS);
    }

    public static void triggerBerserkBloodlust(ServerPlayer player) {
        if (player.getHealth() >= player.getMaxHealth() * 0.70F) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now < player.getPersistentData().getLong(NBT_BLOODLUST_CD)) {
            return;
        }
        player.heal(2.0F);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0));
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, player.getX(), player.getY() + 1.1, player.getZ(), 10, 0.4, 0.3, 0.4, 0.08);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.65F, 0.85F);
        player.getPersistentData().putLong(NBT_BLOODLUST_CD, now + BLOODLUST_COOLDOWN_TICKS);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal(warriorSet.label).withStyle(warriorSet.accent));
        if (warriorSet.setBonusTooltip != null) {
            tooltip.add(Component.literal(warriorSet.setBonusTooltip).withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<WarriorSubclassArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new WarriorGeoModel(WarriorSubclassArmorItem.this.warriorSet));
                    if (WarriorSubclassArmorItem.this.warriorSet.hasEmissive) {
                        this.renderer.addRenderLayer(new EmissiveGlowLayer(this.renderer));
                    }
                }
                return this.renderer;
            }
        });
    }

    private static final class EmissiveGlowLayer extends GeoRenderLayer<WarriorSubclassArmorItem> {
        private EmissiveGlowLayer(GeoRenderer<WarriorSubclassArmorItem> renderer) {
            super(renderer);
        }

        @Override
        public void render(
            PoseStack poseStack,
            WarriorSubclassArmorItem animatable,
            BakedGeoModel bakedModel,
            RenderType renderType,
            MultiBufferSource bufferSource,
            VertexConsumer buffer,
            float partialTick,
            int packedLight,
            int packedOverlay
        ) {
            ResourceLocation em = animatable.getWarriorSet().emissiveTexture;
            if (em == null) {
                return;
            }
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

    private PlayState predicate(AnimationState<WarriorSubclassArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class WarriorGeoModel extends GeoModel<WarriorSubclassArmorItem> {
        private final WarriorSet set;

        private WarriorGeoModel(WarriorSet set) {
            this.set = set;
        }

        @Override
        public ResourceLocation getModelResource(WarriorSubclassArmorItem animatable) {
            return set.geoModel;
        }

        @Override
        public ResourceLocation getTextureResource(WarriorSubclassArmorItem animatable) {
            return set.texture;
        }

        @Override
        public ResourceLocation getAnimationResource(WarriorSubclassArmorItem animatable) {
            return WIZARD_ARMOR_ANIM;
        }
    }
}
