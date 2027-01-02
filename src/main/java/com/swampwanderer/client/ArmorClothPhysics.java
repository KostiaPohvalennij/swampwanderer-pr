package com.swampwanderer.client;

import com.swampwanderer.item.ApprenticeMageArmorItem;
import com.swampwanderer.item.BattlemageArmorItem;
import com.swampwanderer.item.BlightShroudArmorItem;
import com.swampwanderer.item.PilgrimAttireArmorItem;
import com.swampwanderer.item.ClassGeoArmorItem;
import com.swampwanderer.item.ElementalEndgameArmorItem;
import com.swampwanderer.item.ElementalMageArmorItem;
import com.swampwanderer.item.ShadowAssassinArmorItem;
import com.swampwanderer.item.WarriorSubclassArmorItem;
import com.swampwanderer.item.WayfarerWarriorArmorItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import yesman.epicfight.compat.geckolib.client.GeoModelTransformer;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Mixin delegation helpers for Epic Fight / Vanilla armor rendering fixes
 * (kept outside com.swampwanderer.mixin.* to satisfy SpongeMixin classloading rules).
 */
public final class ArmorClothPhysics {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger(ArmorClothPhysics.class);
    private static final java.util.Set<String> LOGGED_ERRORS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    // Epic Fight GeoModelTransformer meter-scaled chest weight table & reflection cache
    private static final float[] METER_WEIGHT_Y = {
        13.6666f / 16.0f,
        15.8333f / 16.0f,
        18.0f / 16.0f,
        20.1666f / 16.0f,
        22.3333f / 16.0f
    };
    private static final float[] CHEST_WEIGHTS = {0.23f, 0.254f, 0.50f, 0.744f, 0.77f};
    private static final float[] TORSO_WEIGHTS = {0.77f, 0.746f, 0.50f, 0.256f, 0.23f};

    private record TransformCtx(HumanoidModel<?> model, LivingEntity entity, ItemStack stack, EquipmentSlot slot) {}
    private static final ThreadLocal<TransformCtx> TRANSFORM_CTX = new ThreadLocal<>();

    private static boolean chestRefReady = false;
    private static Field weightArrayField;
    private static Field yClipField;
    private static Constructor<?> vertexWeightCtor;

    private static boolean partitionRefReady = false;
    private static Field chestField;
    private static Constructor<?> partitionCtor;

    private ArmorClothPhysics() {}

    private static boolean isSwampArmor(Item item) {
        return item instanceof WarriorSubclassArmorItem
            || item instanceof BattlemageArmorItem
            || item instanceof ElementalEndgameArmorItem
            || item instanceof WayfarerWarriorArmorItem
            || item instanceof BlightShroudArmorItem
            || item instanceof PilgrimAttireArmorItem
            || item instanceof ShadowAssassinArmorItem
            || item instanceof ClassGeoArmorItem
            || item instanceof ElementalMageArmorItem
            || item instanceof ApprenticeMageArmorItem;
    }

    private static boolean isGladiator(Item item) {
        return item instanceof WarriorSubclassArmorItem w && w.getWarriorSet().isGladiator();
    }

    private static boolean isSleevelessBattlemage(Item item) {
        if (!(item instanceof BattlemageArmorItem bm)) {
            return false;
        }
        BattlemageArmorItem.LynxSet set = bm.getLynxSet();
        return set == BattlemageArmorItem.LynxSet.LYNX_T1
            || set == BattlemageArmorItem.LynxSet.LYNX_T2
            || set == BattlemageArmorItem.LynxSet.LYNX_T3;
    }

    public static void hideCoveredOuterSkinLayers(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model) {
        Item chestItem = player.getItemBySlot(EquipmentSlot.CHEST).getItem();
        if (isSwampArmor(chestItem)) {
            model.jacket.visible = false;
            if (!isSleevelessBattlemage(chestItem)) {
                model.rightSleeve.visible = false;
                if (!isGladiator(chestItem)) {
                    model.leftSleeve.visible = false;
                }
            }
        }
        Item legsItem = player.getItemBySlot(EquipmentSlot.LEGS).getItem();
        if (isSwampArmor(legsItem) && !isGladiator(legsItem)) {
            model.leftPants.visible = false;
            model.rightPants.visible = false;
        }
    }

    private static void initChestReflection() {
        if (chestRefReady) {
            return;
        }
        chestRefReady = true;
        try {
            Class<?> chestCls = Class.forName("yesman.epicfight.compat.geckolib.client.GeoModelTransformer$ChestPartTransformer");
            Class<?> vwCls = Class.forName("yesman.epicfight.compat.geckolib.client.GeoModelTransformer$ChestPartTransformer$VertexWeight");
            weightArrayField = chestCls.getDeclaredField("WEIGHT_ALONG_Y");
            weightArrayField.setAccessible(true);
            yClipField = vwCls.getDeclaredField("yClipCoord");
            yClipField.setAccessible(true);
            vertexWeightCtor = vwCls.getDeclaredConstructor(float.class, float.class, float.class);
            vertexWeightCtor.setAccessible(true);
        } catch (Throwable ignored) {
            if (LOGGED_ERRORS.add("chestReflect")) {
                LOGGER.warn("[ArmorClothPhysics] Failed to reflect Epic Fight ChestPartTransformer fields", ignored);
            }
            vertexWeightCtor = null;
        }
    }

    public static void fixChestWeightTableUnits() {
        initChestReflection();
        if (weightArrayField == null || yClipField == null) {
            return;
        }
        try {
            Object[] arr = (Object[]) weightArrayField.get(null);
            if (arr != null && arr.length == METER_WEIGHT_Y.length) {
                for (int i = 0; i < arr.length; i++) {
                    yClipField.setFloat(arr[i], METER_WEIGHT_Y[i]);
                }
            }
        } catch (Throwable t) {
            if (LOGGED_ERRORS.add("chestWeights")) {
                LOGGER.warn("[ArmorClothPhysics] Failed to fix Epic Fight chest weight table units", t);
            }
        }
    }

    public static Object createInterpolatedVertexWeight(float y) {
        initChestReflection();
        if (vertexWeightCtor == null) {
            return null;
        }
        float cw;
        float tw;
        if (y <= METER_WEIGHT_Y[0]) {
            cw = 0.0f;
            tw = 1.0f;
        } else if (y >= METER_WEIGHT_Y[METER_WEIGHT_Y.length - 1]) {
            cw = 1.0f;
            tw = 0.0f;
        } else {
            cw = CHEST_WEIGHTS[0];
            tw = TORSO_WEIGHTS[0];
            for (int i = 0; i < METER_WEIGHT_Y.length - 1; i++) {
                float y0 = METER_WEIGHT_Y[i];
                float y1 = METER_WEIGHT_Y[i + 1];
                if (y >= y0 && y <= y1) {
                    float t = (y - y0) / (y1 - y0);
                    cw = CHEST_WEIGHTS[i] + (CHEST_WEIGHTS[i + 1] - CHEST_WEIGHTS[i]) * t;
                    tw = TORSO_WEIGHTS[i] + (TORSO_WEIGHTS[i + 1] - TORSO_WEIGHTS[i]) * t;
                    break;
                }
            }
        }
        try {
            return vertexWeightCtor.newInstance(y, cw, tw);
        } catch (Throwable ignored) {
            if (LOGGED_ERRORS.add("vertexWeight")) {
                LOGGER.warn("[ArmorClothPhysics] Failed to create interpolated VertexWeight", ignored);
            }
            return null;
        }
    }

    public static void pushTransformCtx(HumanoidModel<?> model, LivingEntity entity, ItemStack stack, EquipmentSlot slot) {
        TRANSFORM_CTX.set(new TransformCtx(model, entity, stack, slot));
    }

    public static void clearTransformCtx() {
        TRANSFORM_CTX.remove();
    }

    private static void initPartitionReflection() {
        if (partitionRefReady) {
            return;
        }
        partitionRefReady = true;
        try {
            chestField = GeoModelTransformer.class.getDeclaredField("CHEST");
            chestField.setAccessible(true);
            Class<?> partCls = Class.forName("yesman.epicfight.api.client.model.transformer.HumanoidModelTransformer$PartTransformer");
            Class<?> partitionCls = Class.forName("yesman.epicfight.compat.geckolib.client.GeoModelTransformer$GeoModelPartition");
            partitionCtor = partitionCls.getDeclaredConstructor(partCls, GeoBone.class);
            partitionCtor.setAccessible(true);
        } catch (Throwable ignored) {
            if (LOGGED_ERRORS.add("partitionReflect")) {
                LOGGER.warn("[ArmorClothPhysics] Failed to reflect Epic Fight GeoModelPartition", ignored);
            }
            partitionCtor = null;
        }
    }

    private static void resetBoneTree(GeoBone bone) {
        if (bone == null) {
            return;
        }
        var snap = bone.getInitialSnapshot();
        if (snap != null) {
            bone.setPosX(snap.getOffsetX());
            bone.setPosY(snap.getOffsetY());
            bone.setPosZ(snap.getOffsetZ());
            bone.setRotX(snap.getRotX());
            bone.setRotY(snap.getRotY());
            bone.setRotZ(snap.getRotZ());
            bone.setScaleX(snap.getScaleX());
            bone.setScaleY(snap.getScaleY());
            bone.setScaleZ(snap.getScaleZ());
        }
        for (GeoBone child : bone.getChildBones()) {
            resetBoneTree(child);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static List addLeggingTorsoPartition(List partitions) {
        TransformCtx ctx = TRANSFORM_CTX.get();
        if (ctx == null || ctx.slot != EquipmentSlot.LEGS || ctx.stack.isEmpty()) {
            return partitions;
        }
        initPartitionReflection();
        if (chestField == null || partitionCtor == null) {
            return partitions;
        }
        try {
            HumanoidModel<LivingEntity> origModel = (HumanoidModel<LivingEntity>) ctx.model;
            HumanoidModel<?> hm = GeoRenderProvider.of(ctx.stack)
                .getGeoArmorRenderer(ctx.entity, ctx.stack, ctx.slot, origModel);
            if (hm instanceof GeoArmorRenderer<?> geoRenderer) {
                GeoBone waistBone = geoRenderer.getGeoModel().getBone("armorLeggingTorsoLayer").orElse(null);
                if (waistBone != null && !waistBone.isHidden()) {
                    resetBoneTree(waistBone);
                    Object chestTransformer = chestField.get(null);
                    partitions.add(partitionCtor.newInstance(chestTransformer, waistBone));
                }
            }
        } catch (Throwable t) {
            if (LOGGED_ERRORS.add("waistPartition")) {
                LOGGER.warn("[ArmorClothPhysics] Failed to attach legging torso partition", t);
            }
        }
        return partitions;
    }

    public static GeoQuad[] nonNullQuads(GeoCube cube) {
        GeoQuad[] raw = cube.quads();
        int nonNull = 0;
        for (GeoQuad q : raw) {
            if (q != null) {
                nonNull++;
            }
        }
        if (nonNull == raw.length) {
            return raw;
        }
        GeoQuad[] filtered = new GeoQuad[nonNull];
        int i = 0;
        for (GeoQuad q : raw) {
            if (q != null) {
                filtered[i++] = q;
            }
        }
        return filtered;
    }
}
