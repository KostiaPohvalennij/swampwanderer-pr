package com.swampwanderer.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import io.redspace.ironsspellbooks.entity.armor.GenericCustomArmorRenderer;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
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

/**
 * Battle Mage 5-tier "Lynx" (School of the Cat) armor line:
 * lynx_t1 -> lynx_t2 -> lynx_t3 -> mastercrafted_lynx -> grandmaster_lynx.
 * Every tier uses a 3D hood helmet and blends melee + Iron's Spellbooks stats.
 * Grandmaster 4/4 bonus: "Arcane Rhythm" (3rd normal hit +15 mana, spell cast -> Speed I + 15% next melee hit).
 */
public class BattlemageArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation WIZARD_ARMOR_ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");
    private static final ResourceLocation ISS_SPELL_POWER =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "spell_power");
    private static final ResourceLocation ISS_MAX_MANA =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana");
    private static final ResourceLocation ISS_MANA_REGEN =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_regen");

    private static final String TAG_RHYTHM_HITS = "swampwanderer_lynx_rhythm_hits";
    private static final String TAG_RHYTHM_MANA_CD = "swampwanderer_lynx_rhythm_mana_cd";
    private static final String TAG_RHYTHM_EMPOWER_UNTIL = "swampwanderer_lynx_rhythm_empower_until";
    private static final long RHYTHM_MANA_CD_TICKS = 80L;
    private static final long RHYTHM_EMPOWER_WINDOW_TICKS = 100L;

    public enum LynxSet {
        LYNX_T1(
            "lynx_t1", false, 1,
            780, new int[] {3, 4, 4, 2}, 1.0, 6.0, 6.0,
            0.04, 0.04, 0.06, 70.0, 0.08, 0.0,
            "Бойовий маг — Багряний Авангард I", null, ChatFormatting.BLUE
        ),
        LYNX_T2(
            "lynx_t2", false, 2,
            1020, new int[] {3, 5, 5, 3}, 3.0, 11.0, 8.0,
            0.07, 0.06, 0.10, 110.0, 0.12, 0.0,
            "Бойовий маг — Багряний Авангард II", null, ChatFormatting.BLUE
        ),
        LYNX_T3(
            "lynx_t3", false, 2,
            1280, new int[] {4, 6, 5, 4}, 5.0, 16.0, 10.0,
            0.10, 0.08, 0.14, 150.0, 0.16, 0.0,
            "Бойовий маг — Багряний Авангард III", null, ChatFormatting.DARK_PURPLE
        ),
        MASTERCRAFTED_LYNX(
            "mastercrafted_lynx", true, 2,
            1520, new int[] {5, 7, 6, 4}, 7.0, 21.0, 12.0,
            0.14, 0.10, 0.18, 200.0, 0.20, 0.04,
            "Бойовий маг Лейт T1 — Аркановий Дуелянт", null, ChatFormatting.DARK_PURPLE
        ),
        GRANDMASTER_LYNX(
            "grandmaster_lynx", true, 3,
            1780, new int[] {5, 8, 7, 5}, 9.0, 26.0, 15.0,
            0.18, 0.12, 0.22, 250.0, 0.24, 0.08,
            "Бойовий маг Лейт T2 — Парагон Арканового Клинка",
            "4/4 Сет-бонус: Аркановий Ритм (3-й удар +15 мани; каст -> Швидкість I +15% урон мечем)",
            ChatFormatting.GOLD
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
        final double attackDamagePct;
        final double attackSpeedPct;
        final double spellPowerPct;
        final double totalMaxMana;
        final double manaRegenPct;
        final double moveSpeedPct;
        final String label;
        final String setBonusTooltip;
        final ChatFormatting accent;

        LynxSet(
            String itemPrefix,
            boolean hasEmissive,
            int reforgeTier,
            int durability,
            int[] armorPerSlot,
            double totalToughness,
            double totalMaxHealth,
            double totalMagicResist,
            double attackDamagePct,
            double attackSpeedPct,
            double spellPowerPct,
            double totalMaxMana,
            double manaRegenPct,
            double moveSpeedPct,
            String label,
            String setBonusTooltip,
            ChatFormatting accent
        ) {
            this.itemPrefix = itemPrefix;
            this.geoModel = ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/" + itemPrefix + ".geo.json");
            this.texture = ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + itemPrefix + ".png");
            this.emissiveTexture = hasEmissive
                ? ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/" + itemPrefix + "_e.png")
                : null;
            this.hasEmissive = hasEmissive;
            this.reforgeTier = reforgeTier;
            this.durability = durability;
            this.armorPerSlot = armorPerSlot;
            this.totalToughness = totalToughness;
            this.totalMaxHealth = totalMaxHealth;
            this.totalMagicResist = totalMagicResist;
            this.attackDamagePct = attackDamagePct;
            this.attackSpeedPct = attackSpeedPct;
            this.spellPowerPct = spellPowerPct;
            this.totalMaxMana = totalMaxMana;
            this.manaRegenPct = manaRegenPct;
            this.moveSpeedPct = moveSpeedPct;
            this.label = label;
            this.setBonusTooltip = setBonusTooltip;
            this.accent = accent;
        }

        public int reforgeTier() {
            return reforgeTier;
        }
    }

    private final LynxSet lynxSet;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private volatile ItemAttributeModifiers defaultModifiers;

    public BattlemageArmorItem(Holder<ArmorMaterial> material, Type type, LynxSet lynxSet) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(lynxSet.durability)
                .rarity(lynxSet.reforgeTier == 1 ? Rarity.RARE : Rarity.EPIC)
        );
        this.lynxSet = lynxSet;
    }

    public LynxSet getLynxSet() {
        return lynxSet;
    }

    private ItemAttributeModifiers getOrBuildModifiers() {
        ItemAttributeModifiers mods = this.defaultModifiers;
        if (mods == null) {
            mods = buildModifiers(this.type, this.lynxSet);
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

    private static ItemAttributeModifiers buildModifiers(Type type, LynxSet set) {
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
        if (set.moveSpeedPct > 0.0) {
            builder.add(
                Attributes.MOVEMENT_SPEED,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_move_spd"), set.moveSpeedPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            );
        }

        // Optional Iron's Spellbooks attributes — safe if ISS is absent
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_SPELL_POWER).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_spell_power"), set.spellPowerPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            )
        );
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MAX_MANA).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_mana"), set.totalMaxMana / 4.0, AttributeModifier.Operation.ADD_VALUE),
                group
            )
        );
        BuiltInRegistries.ATTRIBUTE.getHolder(ISS_MANA_REGEN).ifPresent(attr ->
            builder.add(
                attr,
                new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_mana_regen"), set.manaRegenPct / 4.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                group
            )
        );
        return builder.build();
    }

    public static boolean hasFullSet(LivingEntity entity, LynxSet targetSet) {
        if (entity == null) {
            return false;
        }
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof BattlemageArmorItem item)
                || item.getLynxSet() != targetSet) {
                return false;
            }
        }
        return true;
    }

    public static void onSpellCast(ServerPlayer player) {
        if (player == null || !hasFullSet(player, LynxSet.GRANDMASTER_LYNX)) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, false, false, true));
        player.getPersistentData().putLong(TAG_RHYTHM_EMPOWER_UNTIL, now + RHYTHM_EMPOWER_WINDOW_TICKS);
        player.serverLevel().sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.1, player.getZ(), 10, 0.45, 0.5, 0.45, 0.15);
    }

    public static float consumeSpellEmpowerMultiplier(ServerPlayer player) {
        if (player == null || !hasFullSet(player, LynxSet.GRANDMASTER_LYNX)) {
            return 1.0f;
        }
        long until = player.getPersistentData().getLong(TAG_RHYTHM_EMPOWER_UNTIL);
        if (until <= 0L) {
            return 1.0f;
        }
        player.getPersistentData().remove(TAG_RHYTHM_EMPOWER_UNTIL);
        if (player.serverLevel().getGameTime() <= until) {
            player.serverLevel().sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.35, 0.35, 0.35, 0.08);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.45f, 1.35f);
            return 1.15f;
        }
        return 1.0f;
    }

    public static void onNormalMeleeHit(ServerPlayer player) {
        if (player == null || !hasFullSet(player, LynxSet.GRANDMASTER_LYNX)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        int hits = player.getPersistentData().getInt(TAG_RHYTHM_HITS) + 1;
        if (hits >= 3) {
            player.getPersistentData().putInt(TAG_RHYTHM_HITS, 0);
            if (now >= player.getPersistentData().getLong(TAG_RHYTHM_MANA_CD) && IronsSpellbooksCompat.isLoaded()) {
                float maxMana = IronsSpellbooksCompat.getMaxMana(player);
                float curMana = IronsSpellbooksCompat.getMana(player);
                if (maxMana > 0.0f && curMana < maxMana) {
                    IronsSpellbooksCompat.setMana(player, Math.min(maxMana, curMana + 15.0f));
                }
                player.getPersistentData().putLong(TAG_RHYTHM_MANA_CD, now + RHYTHM_MANA_CD_TICKS);
                level.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.45, 0.45, 0.45, 0.20);
                level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.50f, 1.25f);
            }
        } else {
            player.getPersistentData().putInt(TAG_RHYTHM_HITS, hits);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal(lynxSet.label).withStyle(lynxSet.accent));
        if (lynxSet.setBonusTooltip != null) {
            tooltip.add(Component.literal(lynxSet.setBonusTooltip).withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<BattlemageArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new LynxGeoModel(BattlemageArmorItem.this.lynxSet));
                    if (BattlemageArmorItem.this.lynxSet.hasEmissive) {
                        this.renderer.addRenderLayer(new EmissiveGlowLayer(this.renderer));
                    }
                }
                return this.renderer;
            }
        });
    }

    private static final class EmissiveGlowLayer extends GeoRenderLayer<BattlemageArmorItem> {
        private EmissiveGlowLayer(GeoRenderer<BattlemageArmorItem> renderer) {
            super(renderer);
        }

        @Override
        public void render(
            PoseStack poseStack,
            BattlemageArmorItem animatable,
            BakedGeoModel bakedModel,
            RenderType renderType,
            MultiBufferSource bufferSource,
            VertexConsumer buffer,
            float partialTick,
            int packedLight,
            int packedOverlay
        ) {
            ResourceLocation em = animatable.getLynxSet().emissiveTexture;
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

    private PlayState predicate(AnimationState<BattlemageArmorItem> state) {
        state.getController().setAnimation(IDLE_ANIM);
        return PlayState.CONTINUE;
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    private static final class LynxGeoModel extends GeoModel<BattlemageArmorItem> {
        private final LynxSet set;

        private LynxGeoModel(LynxSet set) {
            this.set = set;
        }

        @Override
        public ResourceLocation getModelResource(BattlemageArmorItem animatable) {
            return set.geoModel;
        }

        @Override
        public ResourceLocation getTextureResource(BattlemageArmorItem animatable) {
            return set.texture;
        }

        @Override
        public ResourceLocation getAnimationResource(BattlemageArmorItem animatable) {
            return WIZARD_ARMOR_ANIM;
        }
    }
}
