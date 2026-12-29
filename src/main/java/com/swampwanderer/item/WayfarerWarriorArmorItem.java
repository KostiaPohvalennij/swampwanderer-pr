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
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Starter Warrior armor set ("Обладунок Мандрівного Воїна", no upgrade tiers).
 * Uses humble travel-worn 3D GeckoLib gambeson & steel model without emissive glow.
 */
public class WayfarerWarriorArmorItem extends ArmorItem implements GeoItem {
    private static final ResourceLocation GEO_MODEL =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "geo/armor/wayfarer_warrior.geo.json");
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/models/armor/wayfarer_warrior.png");
    private static final ResourceLocation ANIM =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "animations/wizard_armor_animation.json");
    private static final ResourceLocation EPIC_FIGHT_STAMINA_REGEN =
        ResourceLocation.fromNamespaceAndPath("epicfight", "stamina_regen");
    private static final ResourceLocation SET_STAMINA_REGEN_MOD_ID =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "wayfarer_warrior_set_stamina_regen");
    private static final double SET_STAMINA_REGEN_BONUS = 0.08;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ItemAttributeModifiers defaultModifiers;

    public WayfarerWarriorArmorItem(Holder<ArmorMaterial> material, Type type) {
        super(
            material,
            type,
            new Properties()
                .stacksTo(1)
                .durability(type.getDurability(18))
                .rarity(Rarity.UNCOMMON)
        );
        this.defaultModifiers = buildModifiers(type);
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        return this.defaultModifiers;
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return this.defaultModifiers;
    }

    private static ItemAttributeModifiers buildModifiers(Type type) {
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        String key = "wayfarer_warrior_" + type.getSlot().getName();
        int idx = switch (type) {
            case HELMET -> 0;
            case CHESTPLATE -> 1;
            case LEGGINGS -> 2;
            default -> 3;
        };

        double[] armorBySlot = {3.0, 5.0, 4.0, 3.0};
        double[] toughnessBySlot = {0.0, 1.0, 1.0, 0.0};

        double armor = armorBySlot[idx];
        double toughness = toughnessBySlot[idx];
        double magicResist = 0.5;
        double maxHealth = 2.0;
        double attackDamagePct = 0.01;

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
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_magic_resist"), magicResist, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.MAX_HEALTH,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_max_health"), maxHealth, AttributeModifier.Operation.ADD_VALUE),
            group
        );
        builder.add(
            Attributes.ATTACK_DAMAGE,
            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, key + "_attack_damage"), attackDamagePct, AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
            group
        );
        return builder.build();
    }

    public static boolean hasFullSet(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (!(entity.getItemBySlot(slot).getItem() instanceof WayfarerWarriorArmorItem)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Synchronizes the 4/4 full-set +8% stamina_regen bonus on the player.
     */
    public static void updateSetBonus(Player player) {
        if (player == null) {
            return;
        }
        BuiltInRegistries.ATTRIBUTE.getHolder(EPIC_FIGHT_STAMINA_REGEN).ifPresent(holder -> {
            AttributeInstance inst = player.getAttribute(holder);
            if (inst == null) {
                return;
            }
            boolean fullSet = hasFullSet(player);
            boolean hasMod = inst.hasModifier(SET_STAMINA_REGEN_MOD_ID);
            if (fullSet && !hasMod) {
                inst.addTransientModifier(new AttributeModifier(
                    SET_STAMINA_REGEN_MOD_ID,
                    SET_STAMINA_REGEN_BONUS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE
                ));
            } else if (!fullSet && hasMod) {
                inst.removeModifier(SET_STAMINA_REGEN_MOD_ID);
            }
        });
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("Стартове спорядження Воїна (Укріплене залізо)").withStyle(ChatFormatting.GREEN));
        tooltip.add(Component.literal("Клас: Воїн (Середня броня)").withStyle(ChatFormatting.GRAY));

        Player localPlayer = net.neoforged.fml.loading.FMLEnvironment.dist.isClient()
            ? ClientPlayerBridge.getLocalPlayer() : null;
        boolean setActive = localPlayer != null && hasFullSet(localPlayer);
        tooltip.add(
            Component.literal("Бонус сету (4/4): +8% швидкості регенерації стаміни")
                .withStyle(setActive ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY)
        );
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GenericCustomArmorRenderer<WayfarerWarriorArmorItem> renderer;

            @Override
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                T livingEntity,
                ItemStack itemStack,
                EquipmentSlot equipmentSlot,
                HumanoidModel<T> original
            ) {
                if (this.renderer == null) {
                    this.renderer = new GenericCustomArmorRenderer<>(new WayfarerGeoModel());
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

    private PlayState predicate(AnimationState<WayfarerWarriorArmorItem> state) {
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

    private static final class WayfarerGeoModel extends GeoModel<WayfarerWarriorArmorItem> {
        @Override
        public ResourceLocation getModelResource(WayfarerWarriorArmorItem animatable) {
            return GEO_MODEL;
        }

        @Override
        public ResourceLocation getTextureResource(WayfarerWarriorArmorItem animatable) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(WayfarerWarriorArmorItem animatable) {
            return ANIM;
        }
    }
}
