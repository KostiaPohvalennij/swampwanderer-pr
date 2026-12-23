package com.swampwanderer.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.compat.EpicFightSkillBridge;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.progression.PlayerProgressionData;
import com.swampwanderer.progression.ProgressionNetwork.ActivateQuenPayload;
import com.swampwanderer.progression.ProgressionNetwork.CastBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.CurioSwapPayload;
import com.swampwanderer.progression.ProgressionNetwork.EquipBuiltInSpellPayload;
import com.swampwanderer.progression.ProgressionNetwork.ExtraBagClickPayload;
import com.swampwanderer.progression.ProgressionNetwork.GodOfWarDodgePayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.common.network.client.CPacketToggleRender;

/**
 * Compact 3-frame dark FTB Inventory (Armor/Curios | Bag+Hotbar | Stats+MagicSlots),
 * dedicated Crafting (+JEI & available craftables) tab, and Quen + spell slot hotkeys.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class InventoryTabsHandler {
    private static final String CURIOS_SCREEN_CLASS = "top.theillusivec4.curios.client.gui.CuriosScreen";
    private static final int TOP_BAR_H = 24;
    private static final int RAIL_W = 22;

    public static final KeyMapping OPEN_PROGRESSION_KEY = new KeyMapping(
        "key.swampwanderer.progression",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_J,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping OPEN_WEAPON_POS_DEV_KEY = new KeyMapping(
        "key.swampwanderer.weapon_pos_dev",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F7,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping OPEN_DEV_CONFIG_KEY = new KeyMapping(
        "key.swampwanderer.dev_config",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_F8,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping WEAPON_ABILITY_KEY = new KeyMapping(
        "key.swampwanderer.weapon_ability",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.MOUSE,
        GLFW.GLFW_MOUSE_BUTTON_4,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping BACKSTAB_STRIKE_KEY = new KeyMapping(
        "key.swampwanderer.katana_backstab",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.MOUSE,
        GLFW.GLFW_MOUSE_BUTTON_5,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CAST_BUILTIN_SPELL_KEY = new KeyMapping(
        "key.swampwanderer.cast_slot",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_V,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping CYCLE_BUILTIN_SPELL_KEY = new KeyMapping(
        "key.swampwanderer.cycle_slot",
        KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_B,
        "key.categories.swampwanderer"
    );

    public static final KeyMapping[] SPELL_SLOT_KEYS = new KeyMapping[8];
    static {
        for (int i = 0; i < SPELL_SLOT_KEYS.length; i++) {
            SPELL_SLOT_KEYS[i] = new KeyMapping(
                "key.swampwanderer.spell_slot_" + (i + 1),
                KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM,
                InputConstants.UNKNOWN.getValue(),
                "key.categories.swampwanderer"
            );
        }
    }

    private static final int TOTAL_BAG_SLOTS = 54;
    private static final int LEFT_FRAME_W = 148;
    private static final int LARGE_SLOT_SIZE = 28;
    private static final int LARGE_SLOT_PAD = (LARGE_SLOT_SIZE - 16) / 2;

    private static boolean craftingMode = false;
    private static int bagScrollRow = 0;
    private static int curioScrollRow = 0;
    private static long lastDodgeTapMs = 0L;
    private static int lichStepDistance = 3;
    private static long pendingLichStepAtMs = 0L;
    private static net.minecraft.nbt.CompoundTag pendingLichStepArgs = null;
    private static boolean altUsedForScroll = false;
    private static boolean wasDodgeDownLich = false;
    private static long dodgeDownSinceMs = 0L;
    private static boolean lastSentShadowStepHold = false;
    private static float lastShadowStepMoveYaw = Float.NaN;

    public static float getShadowStepMoveYaw(float fallback) {
        return Float.isNaN(lastShadowStepMoveYaw) ? fallback : lastShadowStepMoveYaw;
    }
    private static Map<ResourceLocation, MagicSpellView> cachedSpellsById = Map.of();
    private static List<ItemStack> cachedCraftables = List.of();
    private static int cachedCraftablesTick = -100;
    private static int cachedCraftablesInvHash = 0;

    private record CurioSlotEntry(String identifier, int index, ItemStack stack, Component slotName, boolean rendered) {}

    private InventoryTabsHandler() {}

    public static boolean isCraftingMode() {
        return craftingMode;
    }

    public static void setCraftingMode(boolean crafting) {
        craftingMode = crafting;
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PROGRESSION_KEY);
        event.register(OPEN_WEAPON_POS_DEV_KEY);
        event.register(OPEN_DEV_CONFIG_KEY);
        event.register(WEAPON_ABILITY_KEY);
        event.register(BACKSTAB_STRIKE_KEY);
        event.register(CAST_BUILTIN_SPELL_KEY);
        event.register(CYCLE_BUILTIN_SPELL_KEY);
        for (KeyMapping km : SPELL_SLOT_KEYS) {
            event.register(km);
        }
    }

    private static boolean lichRevolverStanceHeld = false;
    private static boolean wasHoldingLichKatana = false;

    private static boolean interruptClientKatanaAttack(Minecraft mc, boolean includeGuardAndAim) {
        if (mc.player == null || !EpicFightSkillBridge.isLoaded()) {
            return false;
        }
        yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
            yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
        if (localPatch == null) {
            return false;
        }
        var animator = localPatch.getClientAnimator();
        java.util.List<yesman.epicfight.api.asset.AssetAccessor<? extends yesman.epicfight.api.animation.types.StaticAnimation>> toStop = new java.util.ArrayList<>();
        for (var layer : animator.getAllLayers()) {
            var ap = layer.animationPlayer;
            if (ap == null || ap.isEnd()) {
                continue;
            }
            var realAnim = ap.getRealAnimation();
            if (realAnim == null) {
                continue;
            }
            boolean isAttack = realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_AUTO1
                || realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_AUTO2
                || realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_AUTO3
                || realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_DASH
                || realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_AIRSLASH
                || realAnim.get() instanceof yesman.epicfight.api.animation.types.AttackAnimation;
            boolean isGuardOrAim = includeGuardAndAim && (
                realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_KATANA_GUARD
                || realAnim == com.swampwanderer.compat.EpicFightCompat.LICH_REVOLVER_AIMING
            );
            if (isAttack || isGuardOrAim) {
                toStop.add(realAnim);
            }
        }
        if (toStop.isEmpty()) {
            return false;
        }
        for (var anim : toStop) {
            localPatch.stopPlaying(anim);
        }
        localPatch.updateEntityState();
        return true;
    }
    private static boolean clientQuenGuardHeld = false;
    private static int revolverChargeTicks = 0;

    public static boolean isLichRevolverStanceHeld() {
        return lichRevolverStanceHeld;
    }

    private static float getAimYaw(Minecraft mc) {
        if (ShoulderSurfingCompat.isShoulderSurfingActive()) {
            return ShoulderSurfingCompat.getCameraYaw(mc.player.getYRot());
        }
        var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
        return cam.isTPSMode() ? cam.getCameraYRot() : mc.player.getYRot();
    }

    private static float getAimPitch(Minecraft mc) {
        if (ShoulderSurfingCompat.isShoulderSurfingActive()) {
            return ShoulderSurfingCompat.getCameraPitch(mc.player.getXRot());
        }
        var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
        return cam.isTPSMode() ? cam.getCameraXRot() : mc.player.getXRot();
    }

    private static float[] getCrosshairShotAngles(Minecraft mc) {
        float fallbackYaw = getAimYaw(mc);
        float fallbackPitch = getAimPitch(mc);
        if (mc.level == null || mc.player == null) {
            return new float[]{fallbackYaw, fallbackPitch};
        }
        var mainCam = mc.gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 camPos = mainCam.getPosition();
        net.minecraft.world.phys.Vec3 camLook = net.minecraft.world.phys.Vec3.directionFromRotation(fallbackPitch, fallbackYaw).normalize();
        double range = 54.0;
        net.minecraft.world.phys.Vec3 camEnd = camPos.add(camLook.scale(range));

        var blockHit = mc.level.clip(new net.minecraft.world.level.ClipContext(
            camPos, camEnd,
            net.minecraft.world.level.ClipContext.Block.COLLIDER,
            net.minecraft.world.level.ClipContext.Fluid.NONE,
            mc.player
        ));
        net.minecraft.world.phys.Vec3 targetPoint = blockHit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
            ? camEnd
            : blockHit.getLocation();
        double bestDistSq = camPos.distanceToSqr(targetPoint);

        var searchBox = new net.minecraft.world.phys.AABB(camPos, targetPoint).inflate(1.0);
        var entHit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
            mc.player, camPos, targetPoint, searchBox,
            e -> e instanceof net.minecraft.world.entity.LivingEntity && e.isAlive() && e.isPickable(),
            bestDistSq
        );
        if (entHit != null) {
            targetPoint = entHit.getLocation();
        }

        net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition();
        net.minecraft.world.phys.Vec3 toTarget = targetPoint.subtract(eye);
        double horiz = Math.sqrt(toTarget.x * toTarget.x + toTarget.z * toTarget.z);
        if (horiz < 1e-4 && Math.abs(toTarget.y) < 1e-4) {
            return new float[]{fallbackYaw, fallbackPitch};
        }
        float yaw = (float) (net.minecraft.util.Mth.atan2(toTarget.z, toTarget.x) * (180.0 / Math.PI)) - 90.0f;
        float pitch = (float) (-net.minecraft.util.Mth.atan2(toTarget.y, horiz) * (180.0 / Math.PI));
        return new float[]{yaw, pitch};
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMovementInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        if (LichShadowVfxRenderer.isBackstabLocked()) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD) && event.isAttack()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (lichRevolverStanceHeld && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !EpicFightSkillBridge.isLoaded()) {
            return;
        }
        if (GrabClientHandler.isLocalPlayerHolding()) {
            // Block Alt dodge roll, katana backstab, weapon skills, and combos while holding a grabbed target
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (BACKSTAB_STRIKE_KEY.consumeClick()) {}
            while (WEAPON_ABILITY_KEY.consumeClick()) {}
            return;
        }
        if (BloodsandBastionClientHandler.isLocalPlayerControlsLocked()) {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (BACKSTAB_STRIKE_KEY.consumeClick()) {}
            if (BloodsandBastionClientHandler.isLocalPlayerShielding()) {
                while (WEAPON_ABILITY_KEY.consumeClick()) {}
            }
            return;
        }
        if (lichRevolverStanceHeld) {
            boolean attackPressed = false;
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {
                attackPressed = true;
            }
            while (mc.options.keyAttack.consumeClick()) {
                attackPressed = true;
            }
            if (attackPressed) {
                float[] angles = getCrosshairShotAngles(mc);
                PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.RevolverShootPayload(
                    false, angles[0], angles[1]
                ));
            }
            boolean guardPressed = false;
            while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {
                guardPressed = true;
            }
            while (mc.options.keyUse.consumeClick()) {
                guardPressed = true;
            }
            if (guardPressed) {
                float[] angles = getCrosshairShotAngles(mc);
                PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.RevolverShootPayload(
                    true, angles[0], angles[1]
                ));
            }
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {
                // Block katana innate skill while aiming revolver
            }
        }
        revolverChargeTicks = 0;
        LichShadowVfxRenderer.setClientChargeProgress(0.0f);
        boolean holdingLichKatana = mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem;
        boolean quenActive = mc.player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD);
        if (holdingLichKatana && !lichRevolverStanceHeld && !quenActive
                && (mc.options.keyUse.isDown() || yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown())) {
            if (interruptClientKatanaAttack(mc, false)) {
                if (!clientQuenGuardHeld) {
                    clientQuenGuardHeld = true;
                    PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.QuenGuardStatePayload(true));
                }
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                    yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                        mc.player,
                        yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                    );
                if (localPatch != null) {
                    var guardSlot = localPatch.getSkill(yesman.epicfight.skill.SkillSlots.GUARD);
                    if (guardSlot != null && guardSlot.hasSkill()) {
                        guardSlot.sendCastRequest(localPatch, yesman.epicfight.client.events.engine.ControlEngine.getInstance());
                    }
                }
            }
        }
        if (quenActive) {
            while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()
                    || mc.options.keyAttack.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.WEAPON_INNATE_SKILL.consumeClick()) {}
            while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {}
            while (BACKSTAB_STRIKE_KEY.consumeClick()) {}
            while (WEAPON_ABILITY_KEY.consumeClick()) {}
            return;
        }
        if (holdingLichKatana) {
            boolean blocking = !lichRevolverStanceHeld
                && (mc.options.keyUse.isDown() || yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown());
            while (BACKSTAB_STRIKE_KEY.consumeClick()) {
                if (blocking) {
                    PacketDistributor.sendToServer(new ActivateQuenPayload());
                } else {
                    PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.KatanaBackstabPayload(
                        getAimYaw(mc), getAimPitch(mc)
                    ));
                }
            }
        }
        if (!holdingLichKatana && ProgressionClientState.shouldUseEnderstepDodge()) {
            if (IronsSpellbooksCompat.getClientMana() < 20) {
                while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {
                    mc.player.displayClientMessage(
                        Component.literal("Недостатньо мани для Ендерстепу!").withStyle(ChatFormatting.AQUA),
                        true
                    );
                }
            }
            return;
        }
        boolean dodgeDownNow = yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.isDown();
        if (holdingLichKatana) {
            long tickNow = System.currentTimeMillis();
            if (dodgeDownNow && !wasDodgeDownLich) {
                dodgeDownSinceMs = tickNow;
            }
            if (!dodgeDownNow && wasDodgeDownLich) {
                // Released Alt: if it was used for scrolling or held >240ms, swallow cleanly without dashing
                if (altUsedForScroll || (tickNow - dodgeDownSinceMs > 240L)) {
                    altUsedForScroll = false;
                    pendingLichStepAtMs = 0L;
                    pendingLichStepArgs = null;
                }
            }
            // If Alt is held longer than 240ms, cancel any pending single-tap step (player is holding Alt to scroll!)
            if (dodgeDownNow && pendingLichStepAtMs != 0L && (tickNow - dodgeDownSinceMs > 240L)) {
                pendingLichStepAtMs = 0L;
                pendingLichStepArgs = null;
            }

            // Only fire buffered single-tap step when Alt is NOT being held (so holding Alt + scroll never dashes)
            if (pendingLichStepAtMs != 0L && !dodgeDownNow && tickNow >= pendingLichStepAtMs && pendingLichStepArgs != null) {
                net.minecraft.nbt.CompoundTag sendArgs = pendingLichStepArgs;
                pendingLichStepAtMs = 0L;
                pendingLichStepArgs = null;
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, sendArgs));
            }

            var lp = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                mc.player,
                yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
            );
            boolean inShadow = false;
            if (lp != null) {
                var act = lp.getClientAnimator().baseLayer.animationPlayer.getAnimation();
                inShadow = act != null && act.registryName() != null && act.registryName().getPath().contains("shadow_step");
            }
            if (inShadow && mc.options.keyShift.isDown()) {
                lastSentShadowStepHold = false;
                pendingLichStepAtMs = 0L;
                pendingLichStepArgs = null;
                net.minecraft.nbt.CompoundTag cancelArgs = new net.minecraft.nbt.CompoundTag();
                cancelArgs.putBoolean("cancelShadowStep", true);
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, cancelArgs));
            } else {
                boolean wantHold = inShadow && dodgeDownNow;
                if (wantHold != lastSentShadowStepHold) {
                    lastSentShadowStepHold = wantHold;
                    net.minecraft.nbt.CompoundTag holdArgs = new net.minecraft.nbt.CompoundTag();
                    holdArgs.putBoolean("hasShadowStepHold", true);
                    holdArgs.putBoolean("shadowStepHold", wantHold);
                    PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, holdArgs));
                }
            }
        } else {
            altUsedForScroll = false;
            pendingLichStepAtMs = 0L;
            pendingLichStepArgs = null;
            if (lastSentShadowStepHold) {
                lastSentShadowStepHold = false;
                net.minecraft.nbt.CompoundTag holdArgs = new net.minecraft.nbt.CompoundTag();
                holdArgs.putBoolean("hasShadowStepHold", true);
                holdArgs.putBoolean("shadowStepHold", false);
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(false, holdArgs));
            }
        }
        boolean justPressedDodge = dodgeDownNow && !wasDodgeDownLich;
        wasDodgeDownLich = dodgeDownNow;

        while (yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.consumeClick()) {
            // On Lich Katana, ignore OS key-repeat events while Alt is already physically held down!
            if (holdingLichKatana && !justPressedDodge && dodgeDownNow) {
                continue;
            }
            justPressedDodge = false;
            yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
            long now = System.currentTimeMillis();
            if (holdingLichKatana && localPatch != null) {
                var activeAnim = localPatch.getClientAnimator().baseLayer.animationPlayer.getAnimation();
                if (activeAnim != null && activeAnim.registryName() != null
                    && activeAnim.registryName().getPath().contains("shadow_step")) {
                    // Never cancel Shadow Step with Alt taps — holding Alt extends it, releasing ends it cleanly
                    continue;
                }
            }
            boolean isDoubleTap;
            if (holdingLichKatana) {
                if (pendingLichStepAtMs != 0L && now <= pendingLichStepAtMs + 60L && !altUsedForScroll) {
                    isDoubleTap = true;
                    pendingLichStepAtMs = 0L;
                    pendingLichStepArgs = null;
                    lastDodgeTapMs = 0L;
                } else {
                    isDoubleTap = false;
                }
            } else {
                isDoubleTap = (now - lastDodgeTapMs) <= 380L;
                lastDodgeTapMs = isDoubleTap ? 0L : now;
            }
            if (isDoubleTap) {
                net.minecraft.client.sounds.SoundManager sm = mc.getSoundManager();
                for (ResourceLocation soundId : EpicFightSkillBridge.getDodgeSoundIds()) {
                    sm.stop(soundId, net.minecraft.sounds.SoundSource.PLAYERS);
                }
            }
            net.minecraft.nbt.CompoundTag args = new net.minecraft.nbt.CompoundTag();
            if (localPatch != null) {
                yesman.epicfight.skill.SkillContainer dodgeSlot = localPatch.getSkill(yesman.epicfight.skill.SkillSlots.DODGE);
                ResourceLocation targetId;
                if (holdingLichKatana) {
                    targetId = isDoubleTap
                        ? ResourceLocation.fromNamespaceAndPath("wom", "shadow_step")
                        : ResourceLocation.fromNamespaceAndPath("epicfight", "step");
                } else if (isDoubleTap) {
                    ResourceLocation preciseRollId = ResourceLocation.fromNamespaceAndPath("wom", "precise_roll");
                    com.swampwanderer.progression.ProgressionConfig.ActiveRule preciseRule =
                        ProgressionClientState.getConfig().getActiveRule(preciseRollId);
                    yesman.epicfight.skill.Skill preciseSkill =
                        yesman.epicfight.registry.EpicFightRegistries.SKILL.get(preciseRollId);
                    boolean preciseEnabled = preciseSkill != null
                        && preciseRule.mode() != com.swampwanderer.progression.ProgressionConfig.SkillAvailability.DISABLED
                        && (preciseRule.mode() == com.swampwanderer.progression.ProgressionConfig.SkillAvailability.ALWAYS_ACTIVE
                            || preciseRule.mode() == com.swampwanderer.progression.ProgressionConfig.SkillAvailability.STARTER_LEARNED
                            || ProgressionClientState.getActiveRank(preciseRollId) > 0
                            || ProgressionClientState.getData().getLearnedMirror().contains(preciseRollId)
                            || localPatch.getPlayerSkills().hasLearned(preciseSkill));
                    targetId = preciseEnabled
                        ? preciseRollId
                        : ResourceLocation.fromNamespaceAndPath("epicfight", "roll");
                } else {
                    targetId = ResourceLocation.fromNamespaceAndPath("epicfight", "step");
                }
                yesman.epicfight.skill.Skill gatherSkill = yesman.epicfight.registry.EpicFightRegistries.SKILL.get(targetId);
                if (gatherSkill == null && dodgeSlot != null && dodgeSlot.hasSkill()) {
                    gatherSkill = dodgeSlot.getSkill();
                }
                if (holdingLichKatana && isDoubleTap) {
                    // Vergil-style Shadow Step:
                    // Forward -> shadow_step_forward (dir=0) facing forward.
                    // Left/Right/Back -> shadow_step_backward (dir=1) facing opposite the dash (back-first!).
                    float camYaw = getAimYaw(mc);
                    float fwd = mc.player.input.forwardImpulse;
                    float left = mc.player.input.leftImpulse;
                    float offset = 0.0f;
                    if (fwd > 0.1f) {
                        if (left > 0.1f) offset = -45.0f;
                        else if (left < -0.1f) offset = 45.0f;
                    } else if (fwd < -0.1f) {
                        if (left > 0.1f) offset = -135.0f;
                        else if (left < -0.1f) offset = 135.0f;
                        else offset = 180.0f;
                    } else if (left > 0.1f) {
                        offset = -90.0f;
                    } else if (left < -0.1f) {
                        offset = 90.0f;
                    }
                    float moveYaw = net.minecraft.util.Mth.wrapDegrees(camYaw + offset);
                    lastShadowStepMoveYaw = moveYaw;
                    boolean goBackwardAnim = (fwd < -0.1f) || (Math.abs(left) > 0.1f);
                    float modelYaw = goBackwardAnim ? net.minecraft.util.Mth.wrapDegrees(moveYaw + 180.0f) : moveYaw;
                    args.putInt("direction", goBackwardAnim ? 1 : 0);
                    args.putFloat("yRot", modelYaw);
                    args.putFloat("faceYaw", modelYaw);
                    args.putFloat("moveYaw", moveYaw);
                } else if (dodgeSlot != null && gatherSkill != null) {
                    gatherSkill.gatherArguments(
                        dodgeSlot,
                        yesman.epicfight.client.events.engine.ControlEngine.getInstance(),
                        args
                    );
                    if (ShoulderSurfingCompat.isShoulderSurfingActive()
                            && args.contains("yRot", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
                        float efForward = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance().getForwardYRot();
                        float ssForward = ShoulderSurfingCompat.getCameraYaw(efForward);
                        float adjusted = net.minecraft.util.Mth.wrapDegrees(
                            args.getFloat("yRot") + (ssForward - efForward)
                        );
                        args.putFloat("yRot", adjusted);
                    }
                    // WOM PreciseRollSkill bug: for pure left (2) / right (3), it adds +-90 deg to yRot
                    // even though roll_left/roll_right already move laterally, causing a 180 deg backward roll.
                    if (ResourceLocation.fromNamespaceAndPath("wom", "precise_roll").equals(targetId)
                            && (args.getInt("direction") == 2 || args.getInt("direction") == 3)) {
                        args.putFloat("yRot", getAimYaw(mc));
                    }
                }
            }
            if (holdingLichKatana && !isDoubleTap) {
                args.putInt("stepDist", lichStepDistance);
                args.putFloat("faceYaw", getAimYaw(mc));
                pendingLichStepAtMs = now + 180L;
                pendingLichStepArgs = args;
            } else {
                PacketDistributor.sendToServer(new GodOfWarDodgePayload(isDoubleTap, args));
            }
        }
    }

    @SubscribeEvent
    public static void onMouseScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            return;
        }
        if (!(mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)) {
            return;
        }
        if (!yesman.epicfight.client.input.EpicFightKeyMappings.DODGE.isDown()) {
            return;
        }
        double dy = event.getScrollDeltaY();
        if (dy == 0.0) {
            return;
        }
        // Mark Alt as used for scroll adjustment so releasing Alt never triggers a dash
        altUsedForScroll = true;
        pendingLichStepAtMs = 0L;
        pendingLichStepArgs = null;
        int next = net.minecraft.util.Mth.clamp(lichStepDistance + (dy > 0 ? 1 : -1), 1, 4);
        if (next != lichStepDistance) {
            lichStepDistance = next;
        }
        mc.player.displayClientMessage(
            Component.literal("Ривок: " + lichStepDistance + " бл.").withStyle(ChatFormatting.DARK_PURPLE),
            true
        );
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        while (OPEN_PROGRESSION_KEY.consumeClick()) {
            if (mc.screen instanceof ProgressionScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new ProgressionScreen(Tab.PASSIVE));
            }
        }
        while (OPEN_WEAPON_POS_DEV_KEY.consumeClick()) {
            if (mc.screen instanceof WeaponPositionDevScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new WeaponPositionDevScreen());
            }
        }
        while (OPEN_DEV_CONFIG_KEY.consumeClick()) {
            if (mc.screen instanceof SwampDevConfigScreen) {
                mc.setScreen(null);
            } else if (mc.screen == null) {
                mc.setScreen(new SwampDevConfigScreen());
            }
        }
        if (mc.screen == null) {
            com.swampwanderer.entity.VineFangProjectileEntity.clientSteerZ =
                (mc.options.keyUp.isDown() ? 1.0f : 0.0f) - (mc.options.keyDown.isDown() ? 1.0f : 0.0f);
            com.swampwanderer.entity.VineFangProjectileEntity.clientSteerX =
                (mc.options.keyLeft.isDown() ? 1.0f : 0.0f) - (mc.options.keyRight.isDown() ? 1.0f : 0.0f);
        } else {
            com.swampwanderer.entity.VineFangProjectileEntity.clientSteerZ = 0.0f;
            com.swampwanderer.entity.VineFangProjectileEntity.clientSteerX = 0.0f;
        }
        if (mc.screen == null && mc.options.keyAttack.isDown()) {
            for (com.swampwanderer.entity.VineFangProjectileEntity p : mc.level.getEntitiesOfClass(
                    com.swampwanderer.entity.VineFangProjectileEntity.class, mc.player.getBoundingBox().inflate(48.0))) {
                if (p.getOwnerId() == mc.player.getId()) {
                    mc.player.stopUsingItem();
                    PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.DetachVineFangPayload());
                    break;
                }
            }
        }
        boolean holdingLich = mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem;
        if (!holdingLich && wasHoldingLichKatana) {
            if (LichShadowVfxRenderer.isBackstabLocked()) {
                LichShadowVfxRenderer.setBackstabState(0, 60, false);
            }
            interruptClientKatanaAttack(mc, true);
        }
        wasHoldingLichKatana = holdingLich;
        boolean holdingBlock = mc.screen == null
            && holdingLich
            && !lichRevolverStanceHeld
            && (mc.options.keyUse.isDown() || yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.isDown());
        if (holdingBlock != clientQuenGuardHeld) {
            clientQuenGuardHeld = holdingBlock;
            PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.QuenGuardStatePayload(holdingBlock));
        }
        boolean shouldHoldRevolver = mc.screen == null
            && holdingLich
            && WEAPON_ABILITY_KEY.isDown()
            && !holdingBlock
            && !mc.player.hasEffect(com.swampwanderer.SwampWandererMod.QUEN_SHIELD);
        if (shouldHoldRevolver != lichRevolverStanceHeld) {
            lichRevolverStanceHeld = shouldHoldRevolver;
            if (shouldHoldRevolver) {
                interruptClientKatanaAttack(mc, false);
                while (yesman.epicfight.client.input.EpicFightKeyMappings.ATTACK.consumeClick()) {}
                while (mc.options.keyAttack.consumeClick()) {}
                while (yesman.epicfight.client.input.EpicFightKeyMappings.GUARD.consumeClick()) {}
                while (mc.options.keyUse.consumeClick()) {}
            }
            PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.RevolverStancePayload(shouldHoldRevolver));
        }
        if (lichRevolverStanceHeld && EpicFightSkillBridge.isLoaded()) {
            ShoulderSurfingCompat.lockToCrosshair();
            var cam = yesman.epicfight.api.client.camera.EpicFightCameraAPI.getInstance();
            if (!ShoulderSurfingCompat.isShoulderSurfingActive() && cam.isTPSMode()) {
                cam.setCouplingState(true);
                cam.alignPlayerLookToCameraRotation(true, false, false);
            }
            float aimYaw = getAimYaw(mc);
            float aimPitch = getAimPitch(mc);
            // Turn body 45 deg right while locking head & left arm directly to the crosshair
            float bodyYaw = aimYaw + 45.0f;
            mc.player.setXRot(aimPitch);
            mc.player.setYHeadRot(aimYaw);
            mc.player.setYBodyRot(bodyYaw);
            yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch localPatch =
                yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
                    mc.player,
                    yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch.class
                );
            if (localPatch != null) {
                localPatch.setModelYRot(bodyYaw, true);
            }
        }
        while (WEAPON_ABILITY_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && (mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.TwinBogIronFangsItem
                    || mc.player.getOffhandItem().getItem() instanceof com.swampwanderer.item.TwinBogIronFangsOffhandItem)) {
                PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.CastWeaponAbilityPayload());
            }
        }
        while (CYCLE_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                && ProgressionClientState.getUnlockedSpellSlotCount() > 0) {
                mc.setScreen(new SpellRadialScreen(getSpellsById()));
            }
        }
        while (CAST_BUILTIN_SPELL_KEY.consumeClick()) {
            if (mc.screen == null && IronsSpellbooksCompat.isLoaded()) {
                int slot = ProgressionClientState.getSelectedSpellSlot();
                if (ProgressionClientState.getEquippedSpellInSlot(slot) != null) {
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(slot));
                }
            }
        }
        for (int i = 0; i < SPELL_SLOT_KEYS.length; i++) {
            while (SPELL_SLOT_KEYS[i].consumeClick()) {
                if (mc.screen == null && IronsSpellbooksCompat.isLoaded()
                    && i < ProgressionClientState.getUnlockedSpellSlotCount()
                    && ProgressionClientState.getEquippedSpellInSlot(i) != null) {
                    ProgressionClientState.setSelectedSpellSlotLocal(i);
                    PacketDistributor.sendToServer(new CastBuiltInSpellPayload(i));
                }
            }
        }
    }

    private static boolean isInventoryOrCurios(Screen screen) {
        return screen instanceof InventoryScreen || CURIOS_SCREEN_CLASS.equals(screen.getClass().getName());
    }

    private static boolean isStyledContainer(Screen screen) {
        return isInventoryOrCurios(screen) || screen instanceof CraftingScreen;
    }

    private static Map<ResourceLocation, MagicSpellView> getSpellsById() {
        if (cachedSpellsById.isEmpty() && IronsSpellbooksCompat.isLoaded()) {
            Map<ResourceLocation, MagicSpellView> map = new HashMap<>();
            for (MagicSpellView view : IronsSpellbooksCompat.listMagicSpells()) {
                map.put(view.id(), view);
            }
            cachedSpellsById = Map.copyOf(map);
        }
        return cachedSpellsById;
    }

    private static List<CurioSlotEntry> collectCurioSlots(Player player) {
        List<CurioSlotEntry> list = new ArrayList<>();
        if (player == null) {
            return list;
        }
        CuriosApi.getCuriosInventory(player).ifPresent(handler -> {
            for (Map.Entry<String, ICurioStacksHandler> entry : handler.getCurios().entrySet()) {
                String id = entry.getKey();
                ICurioStacksHandler stacksHandler = entry.getValue();
                if (!stacksHandler.isVisible()) {
                    continue;
                }
                IDynamicStackHandler stacks = stacksHandler.getStacks();
                Component label = Component.translatable("curios.identifier." + id);
                for (int i = 0; i < stacks.getSlots(); i++) {
                    boolean rendered = i >= stacksHandler.getRenders().size() || stacksHandler.getRenders().get(i);
                    list.add(new CurioSlotEntry(id, i, stacks.getStackInSlot(i), label, rendered));
                }
            }
        });
        return list;
    }

    private static int rightFrameX() {
        return LEFT_FRAME_W + 6;
    }

    private static int bagCols(int rw) {
        return Math.max(9, Math.min(13, (rw - 28) / 26));
    }

    private static int bagPitch(int rw, int cols) {
        return Math.max(24, Math.min(30, (rw - 28) / cols));
    }

    private static int unlockedBagSlots() {
        return 27 + ProgressionClientState.getUnlockedExtraBagSlots();
    }

    private static int bagTotalRows(int cols) {
        return (unlockedBagSlots() + cols - 1) / cols;
    }

    private static int bagVisibleRows(int bagH, int pitch) {
        return Math.max(2, (bagH - 36) / pitch);
    }

    private static int bagGridX(int imageWidth, int cols, int pitch) {
        int rx = rightFrameX();
        int rw = imageWidth - rx;
        int gridW = (cols - 1) * pitch + LARGE_SLOT_SIZE;
        return rx + Math.max(8, (rw - gridW - 8) / 2);
    }

    private static int bagGridY(int bagH, int visRows, int pitch) {
        int gridH = (visRows - 1) * pitch + LARGE_SLOT_SIZE;
        return 28 + Math.max(4, (bagH - 34 - gridH) / 2);
    }

    private static int hotbarPitch(int rw) {
        return Math.min(LARGE_SLOT_SIZE + 3, Math.max(LARGE_SLOT_SIZE + 1, (rw - 16 - LARGE_SLOT_SIZE) / 8));
    }

    private static int hotbarX(int imageWidth) {
        int rx = rightFrameX();
        int rw = imageWidth - rx;
        int hp = hotbarPitch(rw);
        int hbW = 8 * hp + LARGE_SLOT_SIZE;
        return rx + Math.max(8, (rw - hbW) / 2) + LARGE_SLOT_PAD;
    }

    private static int magicSlotPitch(int rw, int magicCount) {
        if (magicCount <= 1) {
            return LARGE_SLOT_SIZE;
        }
        return Math.min(44, Math.max(24, (rw - 16 - LARGE_SLOT_SIZE) / (magicCount - 1)));
    }

    private static int magicSlotStartX(int rx, int rw, int magicCount) {
        int pitch = magicSlotPitch(rw, magicCount);
        int gridW = (Math.max(1, magicCount) - 1) * pitch + LARGE_SLOT_SIZE;
        return rx + Math.max(8, (rw - gridW) / 2);
    }

    private static int craftPitch(int imageWidth, int imageHeight) {
        int px = (imageWidth - 24) / 9;
        int py = (imageHeight - 104) / 5;
        return Math.max(25, Math.min(34, Math.min(px, py)));
    }

    private static int craftStartX(int imageWidth, int pitch) {
        int totalW = 8 * pitch + 16;
        return Math.max(14, (imageWidth - totalW) / 2);
    }

    private static void hideForeignWidgets(InventoryScreen inv) {
        for (GuiEventListener child : inv.children()) {
            if (child instanceof AbstractWidget w && !(w instanceof InventoryTabWidget)) {
                w.visible = false;
                w.active = false;
            }
        }
    }

    private static void applyInventoryLayout(InventoryScreen inv) {
        if (!craftingMode) {
            inv.leftPos = 6;
            inv.topPos = 26;
            inv.imageWidth = Math.max(380, inv.width - 12);
            inv.imageHeight = Math.max(180, inv.height - 32);

            int rx = rightFrameX();
            int rw = inv.imageWidth - rx;
            int bagH = inv.imageHeight - 80;
            int cols = bagCols(rw);
            int pitch = bagPitch(rw, cols);
            int totalRows = bagTotalRows(cols);
            int visRows = bagVisibleRows(bagH, pitch);
            int maxScroll = Math.max(0, totalRows - visRows);
            bagScrollRow = Math.max(0, Math.min(maxScroll, bagScrollRow));

            int bagX = bagGridX(inv.imageWidth, cols, pitch);
            int bagY = bagGridY(bagH, visRows, pitch);
            int hbPitch = hotbarPitch(rw);
            int hbX = hotbarX(inv.imageWidth);
            int hbY = inv.imageHeight - 28;

            for (Slot slot : inv.getMenu().slots) {
                int idx = slot.index;
                if (idx >= 0 && idx <= 4) {
                    slot.x = -10000;
                    slot.y = -10000;
                } else if (idx >= 5 && idx <= 8) {
                    slot.x = 8;
                    slot.y = 30 + (idx - 5) * 20;
                } else if (idx == 45) {
                    slot.x = 8;
                    slot.y = 112;
                } else if (idx >= 9 && idx <= 35) {
                    int bagIdx = idx - 9;
                    int r = bagIdx / cols;
                    int c = bagIdx % cols;
                    int visRow = r - bagScrollRow;
                    if (visRow >= 0 && visRow < visRows) {
                        slot.x = bagX + c * pitch;
                        slot.y = bagY + visRow * pitch;
                    } else {
                        slot.x = -10000;
                        slot.y = -10000;
                    }
                } else if (idx >= 36 && idx <= 44) {
                    int c = idx - 36;
                    slot.x = hbX + c * hbPitch;
                    slot.y = hbY;
                }
            }
        } else {
            // Crafting tab: fill all available space left of JEI
            inv.leftPos = 8;
            inv.topPos = 28;
            inv.imageWidth = Math.max(220, inv.width - 200);
            inv.imageHeight = Math.max(180, inv.height - 36);

            int cp = craftPitch(inv.imageWidth, inv.imageHeight);
            int cx0 = craftStartX(inv.imageWidth, cp);
            int gridX = cx0 + cp * 2;
            int outX = gridX + cp * 2 + 24;

            for (Slot slot : inv.getMenu().slots) {
                int idx = slot.index;
                if (idx == 0) {
                    slot.x = outX;
                    slot.y = 32 + cp / 2;
                } else if (idx >= 1 && idx <= 4) {
                    int r = (idx - 1) / 2;
                    int c = (idx - 1) % 2;
                    slot.x = gridX + c * cp;
                    slot.y = 32 + r * cp;
                } else if ((idx >= 5 && idx <= 8) || idx == 45) {
                    slot.x = -10000;
                    slot.y = -10000;
                } else if (idx >= 9 && idx <= 35) {
                    int r = (idx - 9) / 9;
                    int c = (idx - 9) % 9;
                    slot.x = cx0 + c * cp;
                    slot.y = 40 + cp * 2 + r * cp;
                } else if (idx >= 36 && idx <= 44) {
                    int c = idx - 36;
                    slot.x = cx0 + c * cp;
                    slot.y = 48 + cp * 5;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenInitPost(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (isStyledContainer(screen)) {
            Minecraft mc = Minecraft.getInstance();
            boolean isCraftScreen = screen instanceof CraftingScreen;
            if (!isCraftScreen && screen instanceof InventoryScreen inv) {
                applyInventoryLayout(inv);
                hideForeignWidgets(inv);
            }

            boolean invTabActive = !isCraftScreen && !craftingMode;
            boolean craftTabActive = isCraftScreen || craftingMode;
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 4, 2, 62, 20,
                ProgressionLocalization.tr("tab.swampwanderer.inventory"), invTabActive, 0xFFB89B62,
                () -> {
                    craftingMode = false;
                    if (isCraftScreen && mc.player != null) {
                        mc.setScreen(new InventoryScreen(mc.player));
                    } else if (screen instanceof InventoryScreen inv) {
                        inv.init(mc, inv.width, inv.height);
                    }
                }
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 68, 2, 66, 20,
                ProgressionLocalization.tr("tab.swampwanderer.crafting"), craftTabActive, 0xFFD49A4A,
                () -> {
                    craftingMode = true;
                    if (isCraftScreen) {
                        return;
                    }
                    if (screen instanceof InventoryScreen inv) {
                        inv.init(mc, inv.width, inv.height);
                    } else if (mc.player != null) {
                        mc.setScreen(new InventoryScreen(mc.player));
                    }
                }
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 136, 2, 74, 20,
                ProgressionLocalization.tr("tab.swampwanderer.progression_short"), false, 0xFFD4AF37,
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
            event.addListener(new InventoryTabWidget(
                () -> 0, () -> 0, 212, 2, 48, 20,
                ProgressionLocalization.tr("tab.swampwanderer.theme"), false, InventoryThemeConfig.accent(),
                () -> mc.setScreen(new InventoryThemeScreen(screen))
            ));
        } else if (screen instanceof CreativeModeInventoryScreen creative) {
            Minecraft mc = Minecraft.getInstance();
            event.addListener(new InventoryTabWidget(
                creative::getGuiLeft,
                creative::getGuiTop,
                -72,
                4,
                68,
                20,
                ProgressionLocalization.tr("tab.swampwanderer.progression_short"),
                false,
                0xFFC8A252,
                () -> mc.setScreen(new ProgressionScreen(Tab.PASSIVE))
            ));
        }
    }

    @SubscribeEvent
    public static void onScreenRenderPre(ScreenEvent.Render.Pre event) {
        Screen screen = event.getScreen();
        if (!isStyledContainer(screen)) {
            return;
        }
        if (screen instanceof InventoryScreen inv) {
            hideForeignWidgets(inv);
        }
        GuiGraphics g = event.getGuiGraphics();
        ProgressionUi.drawFtbOverlayBackdrop(g, screen.width, screen.height, TOP_BAR_H, RAIL_W);
    }

    @SubscribeEvent
    public static void onContainerBackground(ContainerScreenEvent.Render.Background event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        if (!isStyledContainer(screen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        int w = screen.getXSize();
        int h = screen.getYSize();

        if (screen instanceof InventoryScreen) {
            if (!craftingMode) {
                // Frame 1 (Left): Armor + Player + Curios + Player Stats
                ProgressionUi.drawPanelFrame(g, left, top, LEFT_FRAME_W, h);
                g.drawString(mc.font, ProgressionLocalization.tr("tab.swampwanderer.inventory"), left + 8, top + 7, InventoryThemeConfig.text());

                int px = left + 29;
                int py = top + 29;
                int pw = 64;
                int ph = Math.max(92, h - 109);
                g.fill(px, py, px + pw, py + ph, 0xFF08080C);
                g.fill(px, py, px + pw, py + 1, InventoryThemeConfig.border());
                g.fill(px, py + ph - 1, px + pw, py + ph, InventoryThemeConfig.border());
                g.fill(px, py, px + 1, py + ph, InventoryThemeConfig.border());
                g.fill(px + pw - 1, py, px + pw, py + ph, InventoryThemeConfig.border());
                if (mc.player != null) {
                    int entityScale = Math.max(32, Math.min(48, ph / 3));
                    InventoryScreen.renderEntityInInventoryFollowsMouse(
                        g, px, py, px + pw, py + ph, entityScale, 0.0625F,
                        event.getMouseX(), event.getMouseY(), mc.player
                    );
                }

                // Curios slot boxes right next to player model (2 cols x up to 6 rows)
                List<CurioSlotEntry> curios = collectCurioSlots(mc.player);
                int curioMaxRows = Math.max(5, Math.min(7, (ph + 2) / 20));
                int maxCurioScroll = Math.max(0, (curios.size() + 1) / 2 - curioMaxRows);
                curioScrollRow = Math.max(0, Math.min(maxCurioScroll, curioScrollRow));
                int curioStart = curioScrollRow * 2;
                int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
                for (int i = 0; i < curioShow; i++) {
                    int cx = left + 98 + (i % 2) * 20;
                    int cy = top + 29 + (i / 2) * 20;
                    drawSlotBox(g, cx, cy);
                }

                // Stats below player model
                int statDivY = top + 29 + ph + 6;
                g.fill(left + 6, statDivY, left + LEFT_FRAME_W - 6, statDivY + 1, InventoryThemeConfig.border());
                if (mc.player != null) {
                    int hp = Math.round(mc.player.getHealth());
                    int maxHp = Math.round(mc.player.getMaxHealth());
                    int armor = mc.player.getArmorValue();
                    int stamina = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.fromNamespaceAndPath("epicfight", "stamina"))
                        .map(attr -> (int) Math.round(mc.player.getAttributeValue(attr)))
                        .orElse(0);
                    int maxMana = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "max_mana"))
                        .map(attr -> (int) Math.round(mc.player.getAttributeValue(attr)))
                        .orElse(0);
                    int curMana = Math.max(0, Math.min(maxMana, IronsSpellbooksCompat.getClientMana()));

                    int sy = statDivY + 5;
                    double physDrPct = com.swampwanderer.event.ArmorDefenseHandler.getPhysicalDamageReduction(mc.player) * 100.0;
                    double critPct = com.swampwanderer.progression.ProgressionEvents.computeCritChance(
                        mc.player,
                        ProgressionClientState.getData(),
                        ProgressionClientState.getConfig(),
                        false
                    );
                    String armorLine = String.format(java.util.Locale.ROOT, "Броня: %d (-%.1f%%)", armor, physDrPct);
                    String critLine = String.format(java.util.Locale.ROOT, "Крит: %.1f%%", critPct);
                    g.drawString(mc.font, "HP: " + hp + "/" + maxHp, left + 8, sy, 0xFFE06C6C);
                    g.drawString(mc.font, critLine, left + 78, sy, 0xFFFFD147);
                    g.drawString(mc.font, "Витрив.: " + stamina, left + 8, sy + 11, 0xFF7BE08A);
                    g.drawString(mc.font, "Мана: " + curMana + "/" + maxMana, left + 8, sy + 22, 0xFF74C0FC);
                    g.drawString(mc.font, armorLine, left + 8, sy + 33, InventoryThemeConfig.text());

                    int rpgLvl = ProgressionClientState.getRpgLevel();
                    int rpgXp = ProgressionClientState.getRpgXp();
                    int rpgNext = ProgressionClientState.getRpgXpNext();
                    int barX = left + 8;
                    int barW = LEFT_FRAME_W - 16;
                    int barH = 18;
                    int barY = sy + 45;
                    int border = InventoryThemeConfig.accent();
                    g.fill(barX, barY, barX + barW, barY + barH, 0xCC11121A);
                    g.renderOutline(barX, barY, barW, barH, (0xAA << 24) | (border & 0x00FFFFFF));

                    String lvlStr = ProgressionLocalization.tr("hud.swampwanderer.rpg_level", rpgLvl).getString();
                    String xpStr = rpgXp + "/" + rpgNext;
                    g.drawString(mc.font, lvlStr, barX + 5, barY + 4, 0xFFD4AF37);
                    int xpW = mc.font.width(xpStr);
                    g.drawString(mc.font, xpStr, barX + barW - xpW - 5, barY + 4, 0xFFC8B8E8);

                    int trackX = barX + 4;
                    int trackY = barY + barH - 4;
                    int trackW = barW - 8;
                    g.fill(trackX, trackY, trackX + trackW, trackY + 2, 0xFF231D30);
                    float pct = Math.max(0.0f, Math.min(1.0f, (float) rpgXp / Math.max(1, rpgNext)));
                    int fillW = Math.round(trackW * pct);
                    if (fillW > 0) {
                        g.fill(trackX, trackY, trackX + fillW, trackY + 2, 0xFFB07CE8);
                    }
                }

                // Frame 2 (Top-Right): 54-slot Stretched Scrollable Bag
                int rx = left + rightFrameX();
                int rw = w - rightFrameX();
                int bagH = h - 80;
                ProgressionUi.drawPanelFrame(g, rx, top, rw, bagH);
                g.drawString(mc.font, ProgressionLocalization.tr("screen.swampwanderer.bag_header"), rx + 8, top + 7, InventoryThemeConfig.text());

                int cols = bagCols(rw);
                int pitch = bagPitch(rw, cols);
                int totalRows = bagTotalRows(cols);
                int visRows = bagVisibleRows(bagH, pitch);
                int bagX = left + bagGridX(w, cols, pitch);
                int bagY = top + bagGridY(bagH, visRows, pitch);

                for (int r = 0; r < visRows; r++) {
                    int actualRow = r + bagScrollRow;
                    if (actualRow >= totalRows) {
                        break;
                    }
                    for (int c = 0; c < cols; c++) {
                        int bagIdx = actualRow * cols + c;
                        if (bagIdx >= 27 && bagIdx < unlockedBagSlots()) {
                            drawSlotBox(g, bagX + c * pitch - LARGE_SLOT_PAD, bagY + r * pitch - LARGE_SLOT_PAD, LARGE_SLOT_SIZE);
                        }
                    }
                }
                // Scrollbar if rows exceed visible area
                int maxScroll = Math.max(0, totalRows - visRows);
                if (maxScroll > 0) {
                    int sbX = bagX + (cols - 1) * pitch + LARGE_SLOT_SIZE + 3;
                    int sbY = bagY - LARGE_SLOT_PAD;
                    int sbH = (visRows - 1) * pitch + LARGE_SLOT_SIZE;
                    g.fill(sbX, sbY, sbX + 4, sbY + sbH, 0xFF07070A);
                    int thumbH = Math.max(16, sbH * visRows / totalRows);
                    int thumbY = sbY + (sbH - thumbH) * bagScrollRow / maxScroll;
                    g.fill(sbX, thumbY, sbX + 4, thumbY + thumbH, InventoryThemeConfig.accent());
                }

                // Frame 3 (Bottom-Center/Right): Magic Slots (single horizontal line) + Hotbar
                int botY = top + h - 74;
                int botH = 74;
                ProgressionUi.drawBoxFrame(g, rx, botY, rw, botH);
                g.fill(rx + 6, top + h - 37, rx + rw - 6, top + h - 36, InventoryThemeConfig.border());
                g.fill(rx + 6, top + h - 36, rx + rw - 6, top + h - 35, 0x66000000);
            } else {
                ProgressionUi.drawPanelFrame(g, left, top, w, h);
                g.drawString(mc.font, ProgressionLocalization.tr("tab.swampwanderer.crafting"), left + 12, top + 8, InventoryThemeConfig.text());
                int cp = craftPitch(w, h);
                int cx0 = craftStartX(w, cp);
                int gridX = cx0 + cp * 2;
                g.drawString(mc.font, "→", left + gridX + cp + (cp + 24) / 2, top + 36 + cp / 2, InventoryThemeConfig.text());
            }
        } else {
            // CraftingScreen or CuriosScreen frame
            RenderSystem.disableDepthTest();
            ProgressionUi.drawPanelFrame(g, left - 4, top - 4, w + 8, h + 8);
            g.fill(left, top, left + w, top + h, 0xFF171820);
            RenderSystem.enableDepthTest();
        }

        // Draw dark FTB-styled slots for every visible slot
        for (Slot slot : screen.getMenu().slots) {
            if (slot.x < -1000 || slot.y < -1000) {
                continue;
            }
            boolean useLarge = screen instanceof InventoryScreen && (craftingMode || (slot.index >= 9 && slot.index <= 44));
            if (useLarge) {
                drawSlotBox(g, left + slot.x - LARGE_SLOT_PAD, top + slot.y - LARGE_SLOT_PAD, LARGE_SLOT_SIZE);
            } else {
                drawSlotBox(g, left + slot.x - 1, top + slot.y - 1, 18);
            }
        }
    }

    private static void drawSlotBox(GuiGraphics g, int sx, int sy) {
        drawSlotBox(g, sx, sy, 18);
    }

    private static void drawSlotBox(GuiGraphics g, int sx, int sy, int size) {
        ProgressionUi.drawRecessedSlot(g, sx, sy, size, InventoryThemeConfig.slotBorder());
    }

    @SubscribeEvent
    public static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (!isInventoryOrCurios(screen)) {
            return;
        }
        AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int mouseX = event.getMouseX();
        int mouseY = event.getMouseY();

        if (!craftingMode && screen instanceof InventoryScreen) {
            int left = container.getGuiLeft();
            int top = container.getGuiTop();
            int w = container.getXSize();
            int h = container.getYSize();

            // 1) Curios slots right next to player model (with translucent placeholder icons when empty)
            int ph = Math.max(92, h - 109);
            List<CurioSlotEntry> curios = collectCurioSlots(mc.player);
            int curioMaxRows = Math.max(5, Math.min(7, (ph + 2) / 20));
            int curioStart = curioScrollRow * 2;
            int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
            for (int i = 0; i < curioShow; i++) {
                CurioSlotEntry entry = curios.get(curioStart + i);
                int cx = left + 98 + (i % 2) * 20;
                int cy = top + 29 + (i / 2) * 20;
                boolean hovered = ProgressionUi.contains(cx, cy, 18, 18, mouseX, mouseY);
                if (hovered) {
                    g.fill(cx + 1, cy + 1, cx + 17, cy + 17, 0x33D4AF37);
                }
                if (!entry.stack().isEmpty()) {
                    g.renderItem(entry.stack(), cx + 1, cy + 1);
                    g.renderItemDecorations(mc.font, entry.stack(), cx + 1, cy + 1);
                } else {
                    ResourceLocation icon = CuriosApi.getSlotIcon(entry.identifier());
                    if (icon != null) {
                        RenderSystem.enableBlend();
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 0.45F);
                        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(icon);
                        if (sprite != null && !sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
                            g.blit(cx + 1, cy + 1, 0, 16, 16, sprite);
                        } else {
                            ResourceLocation tex = icon.getPath().endsWith(".png")
                                ? icon
                                : ResourceLocation.fromNamespaceAndPath(icon.getNamespace(), "textures/" + icon.getPath() + ".png");
                            g.blit(tex, cx + 1, cy + 1, 0, 0, 16, 16, 16, 16);
                        }
                        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                    }
                }
                // Visibility indicator dot (top-right corner: gold = visible, red = hidden)
                g.fill(cx + 13, cy + 2, cx + 16, cy + 5, entry.rendered() ? 0xFFD4AF37 : 0xFFAA3A3A);
                if (hovered) {
                    List<Component> lines = new ArrayList<>();
                    if (!entry.stack().isEmpty()) {
                        lines.addAll(Screen.getTooltipFromItem(mc, entry.stack()));
                    } else {
                        lines.add(entry.slotName());
                    }
                    lines.add(Component.literal(
                        entry.rendered() ? "Відображення: Увімк. (ПКМ — сховати)" : "Відображення: Приховано (ПКМ — показати)"
                    ).withStyle(entry.rendered() ? ChatFormatting.GOLD : ChatFormatting.RED));
                    g.renderComponentTooltip(mc.font, lines, mouseX, mouseY);
                }
            }

            // 2) Extra 27 Bag slots (indices 27..53) in the stretched scrollable right bag
            int rw = w - rightFrameX();
            int bagH = h - 80;
            int cols = bagCols(rw);
            int pitch = bagPitch(rw, cols);
            int totalRows = bagTotalRows(cols);
            int visRows = bagVisibleRows(bagH, pitch);
            int bagX = left + bagGridX(w, cols, pitch);
            int bagY = top + bagGridY(bagH, visRows, pitch);

            for (int r = 0; r < visRows; r++) {
                int actualRow = r + bagScrollRow;
                if (actualRow >= totalRows) {
                    break;
                }
                for (int c = 0; c < cols; c++) {
                    int bagIdx = actualRow * cols + c;
                    if (bagIdx < 27 || bagIdx >= unlockedBagSlots()) {
                        continue;
                    }
                    int extraIdx = bagIdx - 27;
                    int sx = bagX + c * pitch - LARGE_SLOT_PAD;
                    int sy = bagY + r * pitch - LARGE_SLOT_PAD;
                    ItemStack stack = ProgressionClientState.getExtraBagStack(extraIdx);
                    boolean hovered = ProgressionUi.contains(sx, sy, LARGE_SLOT_SIZE, LARGE_SLOT_SIZE, mouseX, mouseY);
                    if (hovered) {
                        g.fill(sx + 1, sy + 1, sx + LARGE_SLOT_SIZE - 1, sy + LARGE_SLOT_SIZE - 1, 0x33D4AF37);
                    }
                    if (!stack.isEmpty()) {
                        com.swampwanderer.reforge.ReforgeComponent comp = com.swampwanderer.reforge.ReforgeHelper.getOrDefaultComponent(stack);
                        if (comp != null) {
                            int rgb = comp.effectiveRarity().color() & 0x00FFFFFF;
                            g.fillGradient(
                                sx + LARGE_SLOT_PAD,
                                sy + LARGE_SLOT_PAD + 4,
                                sx + LARGE_SLOT_PAD + 16,
                                sy + LARGE_SLOT_PAD + 16,
                                0x00000000 | rgb,
                                0x66000000 | rgb
                            );
                        }
                        g.renderItem(stack, sx + LARGE_SLOT_PAD, sy + LARGE_SLOT_PAD);
                        g.renderItemDecorations(mc.font, stack, sx + LARGE_SLOT_PAD, sy + LARGE_SLOT_PAD);
                    }
                    if (hovered && !stack.isEmpty()) {
                        g.renderTooltip(mc.font, stack, mouseX, mouseY);
                    }
                }
            }

            // 3) Built-in Magic Slots in ONE horizontal line right above Hotbar
            if (IronsSpellbooksCompat.isLoaded()) {
                int maxSlots = ProgressionClientState.getUnlockedSpellSlotCount();
                int selected = ProgressionClientState.getSelectedSpellSlot();
                int magicCount = Math.max(1, maxSlots);
                int magicPitch = magicSlotPitch(rw, magicCount);
                int magicStartX = magicSlotStartX(left + rightFrameX(), rw, magicCount);
                int magicY = top + h - 66;
                Map<ResourceLocation, MagicSpellView> spells = getSpellsById();

                for (int i = 0; i < maxSlots; i++) {
                    int sx = magicStartX + i * magicPitch;
                    int sy = magicY;
                    boolean isSel = i == selected;
                    boolean hovered = ProgressionUi.contains(sx, sy, LARGE_SLOT_SIZE, LARGE_SLOT_SIZE, mouseX, mouseY);
                    ResourceLocation spellId = ProgressionClientState.getEquippedSpellInSlot(i);
                    MagicSpellView view = spellId != null ? spells.get(spellId) : null;

                    int border = isSel ? InventoryThemeConfig.accent() : (hovered ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border());
                    ProgressionUi.drawRecessedSlot(g, sx, sy, LARGE_SLOT_SIZE, border);
                    if (hovered) {
                        g.fill(sx + 1, sy + 1, sx + LARGE_SLOT_SIZE - 1, sy + LARGE_SLOT_SIZE - 1, 0x22FFD875);
                    }

                    if (view != null && view.texture() != null) {
                        g.blit(view.texture(), sx + 3, sy + 3, 20, 20, 0.0f, 0.0f, 16, 16, 16, 16);
                    } else {
                        g.drawCenteredString(mc.font, String.valueOf(i + 1), sx + LARGE_SLOT_SIZE / 2, sy + LARGE_SLOT_SIZE / 2 - 4, 0xFF6B5B3E);
                    }

                    if (hovered) {
                        List<Component> tip = view != null
                            ? List.of(
                                view.displayName().copy().withStyle(ChatFormatting.GOLD),
                                ProgressionLocalization.tr("tooltip.swampwanderer.slot_hint_filled", i + 1).withStyle(ChatFormatting.GRAY)
                            )
                            : List.of(
                                ProgressionLocalization.tr("tooltip.swampwanderer.slot_empty", i + 1).withStyle(ChatFormatting.GRAY)
                            );
                        g.renderComponentTooltip(mc.font, tip, mouseX, mouseY);
                    }
                }
            }
        } else if (craftingMode && screen instanceof InventoryScreen inv && mc.level != null && mc.player != null) {
            // Available 2x2 crafts below the stretched hotbar in Crafting mode
            int cp = craftPitch(inv.getXSize(), inv.getYSize());
            int ax = inv.getGuiLeft() + 12;
            int ay = inv.getGuiTop() + 48 + cp * 5 + 26;
            int availH = inv.getGuiTop() + inv.getYSize() - ay - 6;
            if (availH >= 24) {
                g.drawString(mc.font, ProgressionLocalization.tr("screen.swampwanderer.available_crafts"), ax, ay, InventoryThemeConfig.text());
                List<ItemStack> craftables = findAvailable2x2Crafts(mc.player);
                int iconSize = 18;
                int cols = Math.max(1, (inv.getXSize() - 24) / (iconSize + 2));
                int maxRows = Math.max(1, (availH - 12) / (iconSize + 2));
                int maxShow = Math.min(craftables.size(), cols * maxRows);
                for (int i = 0; i < maxShow; i++) {
                    int r = i / cols;
                    int c = i % cols;
                    int ix = ax + c * (iconSize + 2);
                    int iy = ay + 12 + r * (iconSize + 2);
                    ItemStack out = craftables.get(i);
                    boolean hovered = ProgressionUi.contains(ix, iy, iconSize, iconSize, mouseX, mouseY);
                    g.fill(ix, iy, ix + iconSize, iy + iconSize, hovered ? 0xFF2B2E3A : 0xFF14151C);
                    g.renderItem(out, ix + 1, iy + 1);
                    if (hovered) {
                        g.renderTooltip(mc.font, out, mouseX, mouseY);
                    }
                }
            }
        }
    }

    private static List<ItemStack> findAvailable2x2Crafts(Player player) {
        if (player == null || player.level() == null) {
            return List.of();
        }
        int invHash = 1;
        for (ItemStack st : player.getInventory().items) {
            if (!st.isEmpty()) {
                invHash = invHash * 31 + BuiltInRegistries.ITEM.getId(st.getItem()) * 17 + st.getCount();
            } else {
                invHash = invHash * 31;
            }
        }
        if (invHash == cachedCraftablesInvHash && Math.abs(player.tickCount - cachedCraftablesTick) < 10) {
            return cachedCraftables;
        }
        List<ItemStack> out = new ArrayList<>();
        List<ItemStack> invStacks = new ArrayList<>();
        for (ItemStack st : player.getInventory().items) {
            if (!st.isEmpty()) {
                invStacks.add(st.copy());
            }
        }
        for (RecipeHolder<CraftingRecipe> holder : player.level().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (!recipe.canCraftInDimensions(2, 2)) {
                continue;
            }
            List<Ingredient> ings = recipe.getIngredients();
            if (ings.isEmpty()) {
                continue;
            }
            if (canSatisfyIngredients(ings, invStacks)) {
                ItemStack result = recipe.getResultItem(player.level().registryAccess());
                if (!result.isEmpty()) {
                    out.add(result);
                    if (out.size() >= 24) {
                        break;
                    }
                }
            }
        }
        cachedCraftablesInvHash = invHash;
        cachedCraftablesTick = player.tickCount;
        cachedCraftables = List.copyOf(out);
        return cachedCraftables;
    }

    private static boolean canSatisfyIngredients(List<Ingredient> ings, List<ItemStack> invStacks) {
        int[] used = new int[invStacks.size()];
        for (Ingredient ing : ings) {
            if (ing.isEmpty()) {
                continue;
            }
            boolean found = false;
            for (int i = 0; i < invStacks.size(); i++) {
                ItemStack st = invStacks.get(i);
                if (st.getCount() - used[i] > 0 && ing.test(st)) {
                    used[i]++;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void onScreenMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof InventoryScreen inv) || craftingMode) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int left = inv.getGuiLeft();
        int top = inv.getGuiTop();
        int w = inv.getXSize();
        int h = inv.getYSize();
        double mx = event.getMouseX();
        double my = event.getMouseY();

        // 1) Curios slot click
        int ph = Math.max(92, h - 109);
        List<CurioSlotEntry> curios = collectCurioSlots(mc.player);
        int curioMaxRows = Math.max(5, Math.min(7, (ph + 2) / 20));
        int curioStart = curioScrollRow * 2;
        int curioShow = Math.min(curioMaxRows * 2, Math.max(0, curios.size() - curioStart));
        for (int i = 0; i < curioShow; i++) {
            int cx = left + 98 + (i % 2) * 20;
            int cy = top + 29 + (i / 2) * 20;
            if (ProgressionUi.contains(cx, cy, 18, 18, mx, my)) {
                CurioSlotEntry entry = curios.get(curioStart + i);
                if (event.getButton() == 1) {
                    PacketDistributor.sendToServer(new CPacketToggleRender(entry.identifier(), entry.index()));
                } else {
                    PacketDistributor.sendToServer(new CurioSwapPayload(entry.identifier(), entry.index(), event.getButton()));
                }
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                event.setCanceled(true);
                return;
            }
        }

        // 2) Extra 27 Bag slot click
        int extraIdx = getHoveredExtraBagSlot(inv, mx, my);
        if (extraIdx >= 0) {
            PacketDistributor.sendToServer(new ExtraBagClickPayload(extraIdx, event.getButton(), Screen.hasShiftDown()));
            event.setCanceled(true);
            return;
        }

        // 2b) Shift+LMB from vanilla inventory/hotbar into Extra Bag when vanilla destination is full
        if (Screen.hasShiftDown() && event.getButton() == 0 && ProgressionClientState.getUnlockedExtraBagSlots() > 0 && mc.player != null) {
            Slot hovered = inv.getSlotUnderMouse();
            if (hovered != null && hovered.hasItem() && hovered.index >= 9 && hovered.index <= 44) {
                ItemStack stack = hovered.getItem();
                int start = hovered.index >= 36 ? 9 : 0;
                int end = hovered.index >= 36 ? 36 : 9;
                boolean vanillaHasRoom = false;
                for (int i = start; i < end; i++) {
                    ItemStack dst = mc.player.getInventory().items.get(i);
                    if (dst.isEmpty() || (ItemStack.isSameItemSameComponents(dst, stack) && dst.getCount() < dst.getMaxStackSize())) {
                        vanillaHasRoom = true;
                        break;
                    }
                }
                if (!vanillaHasRoom) {
                    PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload(
                        hovered.getContainerSlot(),
                        com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload.ACTION_DEPOSIT_VANILLA,
                        0
                    ));
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 3) Single-row Magic Slots click
        int rw = w - rightFrameX();
        if (IronsSpellbooksCompat.isLoaded()) {
            int maxSlots = ProgressionClientState.getUnlockedSpellSlotCount();
            int magicCount = Math.max(1, maxSlots);
            int magicPitch = magicSlotPitch(rw, magicCount);
            int magicStartX = magicSlotStartX(left + rightFrameX(), rw, magicCount);
            int magicY = top + h - 64;
            for (int i = 0; i < maxSlots; i++) {
                int sx = magicStartX + i * magicPitch;
                int sy = magicY;
                if (ProgressionUi.contains(sx, sy, LARGE_SLOT_SIZE, LARGE_SLOT_SIZE, mx, my)) {
                    if (event.getButton() == 1) {
                        PacketDistributor.sendToServer(new EquipBuiltInSpellPayload(i, EquipBuiltInSpellPayload.EMPTY_ID));
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        event.setCanceled(true);
                        return;
                    }
                    if (event.getButton() == 0) {
                        ProgressionClientState.setSelectedSpellSlotLocal(i);
                        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                        event.setCanceled(true);
                        return;
                    }
                }
            }
        }
    }

    private static int getHoveredExtraBagSlot(InventoryScreen inv, double mx, double my) {
        int left = inv.getGuiLeft();
        int top = inv.getGuiTop();
        int w = inv.getXSize();
        int h = inv.getYSize();
        int rw = w - rightFrameX();
        int bagH = h - 80;
        int cols = bagCols(rw);
        int pitch = bagPitch(rw, cols);
        int totalRows = bagTotalRows(cols);
        int visRows = bagVisibleRows(bagH, pitch);
        int bagX = left + bagGridX(w, cols, pitch);
        int bagY = top + bagGridY(bagH, visRows, pitch);
        for (int r = 0; r < visRows; r++) {
            int actualRow = r + bagScrollRow;
            if (actualRow >= totalRows) {
                break;
            }
            for (int c = 0; c < cols; c++) {
                int bagIdx = actualRow * cols + c;
                if (bagIdx < 27 || bagIdx >= unlockedBagSlots()) {
                    continue;
                }
                int sx = bagX + c * pitch - LARGE_SLOT_PAD;
                int sy = bagY + r * pitch - LARGE_SLOT_PAD;
                if (ProgressionUi.contains(sx, sy, LARGE_SLOT_SIZE, LARGE_SLOT_SIZE, mx, my)) {
                    return bagIdx - 27;
                }
            }
        }
        return -1;
    }

    @SubscribeEvent
    public static void onScreenKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv) || craftingMode) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        double mx = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double my = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        int extraIdx = getHoveredExtraBagSlot(inv, mx, my);
        if (extraIdx < 0) {
            return;
        }
        if (mc.options.keyDrop.matches(event.getKeyCode(), event.getScanCode())) {
            int action = Screen.hasControlDown()
                ? com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload.ACTION_DROP_STACK
                : com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload.ACTION_DROP_ONE;
            PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload(extraIdx, action, 0));
            event.setCanceled(true);
            return;
        }
        if (mc.options.keySwapOffhand.matches(event.getKeyCode(), event.getScanCode())) {
            PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload(
                extraIdx,
                com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload.ACTION_SWAP_OFFHAND,
                0
            ));
            event.setCanceled(true);
            return;
        }
        for (int i = 0; i < 9; i++) {
            if (mc.options.keyHotbarSlots[i].matches(event.getKeyCode(), event.getScanCode())) {
                PacketDistributor.sendToServer(new com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload(
                    extraIdx,
                    com.swampwanderer.progression.ProgressionNetwork.ExtraBagActionPayload.ACTION_SWAP_HOTBAR,
                    i
                ));
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onScreenMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof InventoryScreen inv) || craftingMode) {
            return;
        }
        int left = inv.getGuiLeft();
        int top = inv.getGuiTop();
        int w = inv.getXSize();
        int h = inv.getYSize();
        double mx = event.getMouseX();
        double my = event.getMouseY();
        int delta = event.getScrollDeltaY() > 0 ? -1 : 1;

        int rx = left + rightFrameX();
        int rw = w - rightFrameX();
        int bagH = h - 80;
        if (ProgressionUi.contains(rx, top, rw, bagH, mx, my)) {
            int cols = bagCols(rw);
            int pitch = bagPitch(rw, cols);
            int totalRows = bagTotalRows(cols);
            int visRows = bagVisibleRows(bagH, pitch);
            int maxScroll = Math.max(0, totalRows - visRows);
            int next = Math.max(0, Math.min(maxScroll, bagScrollRow + delta));
            if (next != bagScrollRow) {
                bagScrollRow = next;
                applyInventoryLayout(inv);
            }
            event.setCanceled(true);
            return;
        }

        int ph = Math.max(96, h - 102);
        if (ProgressionUi.contains(left + 96, top + 18, 46, ph + 6, mx, my)) {
            List<CurioSlotEntry> curios = collectCurioSlots(Minecraft.getInstance().player);
            int curioMaxRows = Math.max(5, Math.min(7, (ph + 2) / 20));
            int maxCurioRows = Math.max(0, (curios.size() + 1) / 2 - curioMaxRows);
            curioScrollRow = Math.max(0, Math.min(maxCurioRows, curioScrollRow + delta));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRenderGuiLayerPre(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.PLAYER_HEALTH)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
            return;
        }
        event.setCanceled(true);

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int barW = 81;
        int barH = 10;
        int x = screenW / 2 - 91;
        int y = screenH - mc.gui.leftHeight - 1;

        float hp = Math.max(0.0f, mc.player.getHealth());
        float maxHp = Math.max(1.0f, mc.player.getMaxHealth());
        float abs = Math.max(0.0f, mc.player.getAbsorptionAmount());
        float pct = Math.max(0.0f, Math.min(1.0f, hp / maxHp));
        int innerW = barW - 4;
        int fillW = Math.round(innerW * pct);

        // Metallic beveled frame + dark recessed segmented track matching mana bar style
        g.fill(x, y, x + barW, y + barH, 0xFF0C0E12);
        // Top & bottom silver/steel bevel
        g.fill(x + 1, y + 1, x + barW - 1, y + 2, 0xFFD6E0E8);
        g.fill(x + 1, y + barH - 2, x + barW - 1, y + barH - 1, 0xFF56606B);
        // Left & right steel bevel
        g.fill(x + 1, y + 2, x + 2, y + barH - 2, 0xFF9AA6B2);
        g.fill(x + barW - 2, y + 2, x + barW - 1, y + barH - 2, 0xFF7B8691);
        // Dark recessed track
        g.fill(x + 2, y + 2, x + barW - 2, y + barH - 2, 0xFF21080D);

        if (fillW > 0) {
            g.fillGradient(x + 2, y + 2, x + 2 + fillW, y + barH - 2, 0xFFE62E3D, 0xFF9E1522);
            g.fill(x + 2, y + 2, x + 2 + fillW, y + 3, 0x77FF8A94);
            g.fill(x + 2, y + barH - 3, x + 2 + fillW, y + barH - 2, 0x664A060C);
        }
        // Subtle vertical segment dividers across track (like Iron's Spellbooks mana bar)
        for (int sx = x + 10; sx < x + barW - 3; sx += 8) {
            int segColor = sx < x + 2 + fillW ? 0x66520911 : 0x88110306;
            g.fill(sx, y + 2, sx + 1, y + barH - 2, segColor);
        }
        if (abs > 0.0f) {
            int absW = Math.max(2, Math.round(innerW * Math.min(1.0f, abs / maxHp)));
            g.fill(x + 2, y + barH - 3, x + 2 + absW, y + barH - 2, 0xFFF2C94C);
        }

        // Small centered ruby gem emblem at top-center (mirrors mana orb)
        int gx = x + barW / 2 - 2;
        int gy = y - 1;
        g.fill(gx, gy, gx + 5, gy + 4, 0xFF0C0E12);
        g.fill(gx + 1, gy + 1, gx + 4, gy + 3, 0xFFE62E3D);
        g.fill(gx + 1, gy + 1, gx + 2, gy + 2, 0xFFFF9AA4);

        String label = abs > 0.5f
            ? (Math.round(hp) + "+" + Math.round(abs) + "/" + Math.round(maxHp))
            : (Math.round(hp) + "/" + Math.round(maxHp));
        g.pose().pushPose();
        float scale = 0.75f;
        g.pose().scale(scale, scale, 1.0f);
        int textW = mc.font.width(label);
        float tx = ((x + barW * 0.5f) / scale) - textW * 0.5f;
        float ty = ((y + 2.0f) / scale);
        g.drawString(mc.font, label, Math.round(tx), Math.round(ty), 0xFFFFFFFF, true);
        g.pose().popPose();

        mc.gui.leftHeight += 10;
    }

    private static final ResourceLocation HUD_BACKSTAB_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_backstab.png");
    private static final ResourceLocation HUD_CRIT_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_crit.png");
    private static final ResourceLocation HUD_CRIT_BACKSTAB_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_crit_backstab.png");

    private static long lastCritGameTime = -100L;
    private static boolean lastCritBackstab = false;
    private static float lastCritMultiplier = 2.0f;

    public static void notifyCritHit(boolean backstab, float multiplier) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            lastCritGameTime = mc.level.getGameTime();
            lastCritBackstab = backstab;
            lastCritMultiplier = multiplier;
        }
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();

        // Minimalist Lich Katana Step Distance indicator: 4 tiny vertical strips bottom-to-top right of revolver cylinder
        if (mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem) {
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            // Revolver cylinder is at x = sw/2 - 119, w = 24 (right edge = sw/2 - 95); hotbar starts at sw/2 - 91
            int bx = sw / 2 - 94;
            int baseY = sh - 5;
            int accent = InventoryThemeConfig.accent();
            for (int i = 0; i < 4; i++) {
                int py = baseY - i * 5;
                boolean filled = i < lichStepDistance;
                g.fill(bx, py - 3, bx + 2, py, filled ? accent : 0x55FFFFFF);
            }
        }

        if (mc.level != null) {
            long critAge = mc.level.getGameTime() - lastCritGameTime;
            if (critAge >= 0 && critAge <= 18) {
                float alpha = critAge <= 10 ? 1.0f : Math.max(0.0f, 1.0f - (critAge - 10) / 8.0f);
                int sw = mc.getWindow().getGuiScaledWidth();
                int sh = mc.getWindow().getGuiScaledHeight();
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.setColor(1.0f, 1.0f, 1.0f, alpha);
                g.blit(lastCritBackstab ? HUD_CRIT_BACKSTAB_ICON : HUD_CRIT_ICON, sw / 2 - 8, sh / 2 - 26, 0, 0, 16, 16, 16, 16);
                g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
        }

        // Assassin Backstab Zone Indicator near crosshair
        if (com.swampwanderer.progression.SpecializationType.computeCombinedProfile(ProgressionClientState.getData()).backstabCritChance() > 0.0) {
            net.minecraft.world.entity.LivingEntity backstabTarget = null;
            if (mc.crosshairPickEntity instanceof net.minecraft.world.entity.LivingEntity le && le.isAlive()
                && mc.player.distanceToSqr(le) <= 25.0) {
                backstabTarget = le;
            } else {
                net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle();
                double bestD2 = 25.0;
                for (net.minecraft.world.entity.LivingEntity le : mc.level.getEntitiesOfClass(
                        net.minecraft.world.entity.LivingEntity.class, mc.player.getBoundingBox().inflate(5.0),
                        e -> e != mc.player && e.isAlive() && !e.isSpectator())) {
                    double d2 = mc.player.distanceToSqr(le);
                    if (d2 < bestD2) {
                        net.minecraft.world.phys.Vec3 dir = le.position().add(0.0, le.getBbHeight() * 0.5, 0.0)
                            .subtract(mc.player.getEyePosition()).normalize();
                        if (dir.dot(look) > 0.7) {
                            bestD2 = d2;
                            backstabTarget = le;
                        }
                    }
                }
            }
            if (backstabTarget != null && com.swampwanderer.progression.ProgressionEvents.isBehindTarget(mc.player, backstabTarget)) {
                int sw = mc.getWindow().getGuiScaledWidth();
                int sh = mc.getWindow().getGuiScaledHeight();
                com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                g.blit(HUD_BACKSTAB_ICON, sw / 2 - 8, sh / 2 + 12, 0, 0, 16, 16, 16, 16);
            }
        }

        if (!IronsSpellbooksCompat.isLoaded()) {
            return;
        }
        int maxSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        boolean anyEquipped = false;
        for (int i = 0; i < maxSlots; i++) {
            if (ProgressionClientState.getEquippedSpellInSlot(i) != null) {
                anyEquipped = true;
                break;
            }
        }
        boolean holdingFangs = mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.TwinBogIronFangsItem
            || mc.player.getOffhandItem().getItem() instanceof com.swampwanderer.item.TwinBogIronFangsOffhandItem;
        if (!anyEquipped && !holdingFangs) {
            return;
        }

        int screenH = mc.getWindow().getGuiScaledHeight();
        int boxSize = 36;
        int sx = 10;
        int sy = screenH - boxSize - 10;
        int border = InventoryThemeConfig.accent();

        if (anyEquipped) {
            int selected = ProgressionClientState.getSelectedSpellSlot();
            ResourceLocation spellId = ProgressionClientState.getEquippedSpellInSlot(selected);
            MagicSpellView view = spellId != null ? getSpellsById().get(spellId) : null;
            ResourceLocation spellFrame = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/hud_spell_slot.png");
            RenderSystem.enableBlend();
            g.blit(spellFrame, sx, sy, boxSize, boxSize, 0.0f, 0.0f, 36, 36, 36, 36);

            if (view != null && view.texture() != null) {
                g.blit(view.texture(), sx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, sx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
                }
            } else {
                g.drawCenteredString(mc.font, String.valueOf(selected + 1), sx + boxSize / 2, sy + boxSize / 2 - 4, 0xFF7D6129);
            }
        }

        if (holdingFangs) {
            int wx = anyEquipped ? (sx + boxSize + 6) : sx;
            ResourceLocation rootId = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "root");
            ResourceLocation rootTex = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/weapon_ability_root.png");
            ResourceLocation weaponFrame = ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/hud_weapon_slot.png");
            RenderSystem.enableBlend();
            g.blit(weaponFrame, wx, sy, boxSize, boxSize, 0.0f, 0.0f, 36, 36, 36, 36);
            g.blit(rootTex, wx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 32, 32, 32, 32);
            float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(rootId);
            if (cdPct > 0.001f) {
                drawClockwiseCooldownSweep(g, wx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
            }
            String keyLbl = WEAPON_ABILITY_KEY.getTranslatedKeyMessage().getString();
            if (keyLbl.length() > 4) {
                keyLbl = keyLbl.replace("Mouse Button ", "M").replace("Button ", "M");
            }
            if (keyLbl.length() > 5) {
                keyLbl = keyLbl.substring(0, 5);
            }
            int kw = mc.font.width(keyLbl);
            g.drawString(mc.font, keyLbl, wx + boxSize - kw - 3, sy + boxSize - 10, 0xFFE6EEF5, true);
        }
    }

    private static void drawClockwiseCooldownSweep(GuiGraphics g, int x, int y, int size, float progress) {
        g.enableScissor(x, y, x + size, y + size);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);

        org.joml.Matrix4f pose = g.pose().last().pose();
        Tesselator tesselator = Tesselator.getInstance();
        float cx = x + size * 0.5f;
        float cy = y + size * 0.5f;
        float radius = size * 0.85f;
        int steps = 48;
        int filledSteps = Math.max(0, Math.min(steps, Math.round(progress * steps)));

        if (filledSteps > 0) {
            BufferBuilder fillBuf = tesselator.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            fillBuf.addVertex(pose, cx, cy, 10.0f).setColor(0xD4, 0xAF, 0x37, 0x48);
            for (int i = 0; i <= filledSteps; i++) {
                double ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / steps;
                fillBuf.addVertex(pose, cx + (float) Math.cos(ang) * radius, cy + (float) Math.sin(ang) * radius, 10.0f)
                    .setColor(0xD4, 0xAF, 0x37, 0x48);
            }
            BufferUploader.drawWithShader(fillBuf.buildOrThrow());
        }
        if (filledSteps < steps) {
            BufferBuilder darkBuf = tesselator.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            darkBuf.addVertex(pose, cx, cy, 10.0f).setColor(0x06, 0x06, 0x0C, 0xAA);
            for (int i = filledSteps; i <= steps; i++) {
                double ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / steps;
                darkBuf.addVertex(pose, cx + (float) Math.cos(ang) * radius, cy + (float) Math.sin(ang) * radius, 10.0f)
                    .setColor(0x06, 0x06, 0x0C, 0xAA);
            }
            BufferUploader.drawWithShader(darkBuf.buildOrThrow());
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        g.disableScissor();
    }
}
