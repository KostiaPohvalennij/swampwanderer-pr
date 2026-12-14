package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.IronsSpellbooksCompat;
import com.swampwanderer.compat.IronsSpellbooksCompat.MagicSpellView;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import com.swampwanderer.progression.ProgressionEvents;
import com.swampwanderer.progression.SpecializationType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;

/**
 * In-game HUD overlays (backstab crosshair badge, active spell & weapon-ability cooldown widgets)
 * and shared client caches for spell views and 2x2 available craftables.
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, value = Dist.CLIENT)
public final class InventoryHudOverlay {
    private static Map<ResourceLocation, MagicSpellView> cachedSpellsById = Map.of();
    private static List<ItemStack> cachedCraftables = List.of();
    private static int cachedCraftablesTick = -100;
    private static int cachedCraftablesInvHash = 0;

    private InventoryHudOverlay() {}

    static void resetCaches() {
        cachedSpellsById = Map.of();
        cachedCraftables = List.of();
        cachedCraftablesTick = -100;
        cachedCraftablesInvHash = 0;
    }

    static Map<ResourceLocation, MagicSpellView> getSpellsById() {
        if (cachedSpellsById.isEmpty() && IronsSpellbooksCompat.isLoaded()) {
            Map<ResourceLocation, MagicSpellView> map = new HashMap<>();
            for (MagicSpellView view : IronsSpellbooksCompat.listMagicSpells()) {
                map.put(view.id(), view);
            }
            cachedSpellsById = Map.copyOf(map);
        }
        return cachedSpellsById;
    }

    static List<ItemStack> findAvailable2x2Crafts(Player player) {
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
    public static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();

        // Assassin Backstab Zone Indicator near crosshair
        if (SpecializationType.computeCombinedProfile(ProgressionClientState.getData()).backstabCritChance() > 0.0) {
            LivingEntity backstabTarget = null;
            if (mc.crosshairPickEntity instanceof LivingEntity le && le.isAlive()
                && mc.player.distanceToSqr(le) <= 25.0) {
                backstabTarget = le;
            } else {
                Vec3 look = mc.player.getLookAngle();
                double bestD2 = 25.0;
                for (LivingEntity le : mc.level.getEntitiesOfClass(
                        LivingEntity.class, mc.player.getBoundingBox().inflate(5.0),
                        e -> e != mc.player && e.isAlive() && !e.isSpectator())) {
                    double d2 = mc.player.distanceToSqr(le);
                    if (d2 < bestD2) {
                        Vec3 dir = le.position().add(0.0, le.getBbHeight() * 0.5, 0.0)
                            .subtract(mc.player.getEyePosition()).normalize();
                        if (dir.dot(look) > 0.7) {
                            bestD2 = d2;
                            backstabTarget = le;
                        }
                    }
                }
            }
            if (backstabTarget != null && ProgressionEvents.isBehindTarget(mc.player, backstabTarget)) {
                int sw = mc.getWindow().getGuiScaledWidth();
                int sh = mc.getWindow().getGuiScaledHeight();
                String badge = "⚔ СПИНА +КРІТ";
                int tw = mc.font.width(badge);
                int bx = sw / 2 - tw / 2 - 4;
                int by = sh / 2 + 13;
                g.fill(bx, by, bx + tw + 8, by + 12, 0xBB1A0A0E);
                g.renderOutline(bx, by, tw + 8, 12, 0xFFE04858);
                g.drawString(mc.font, badge, bx + 4, by + 2, 0xFFFF7A88, true);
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
        boolean holdingFangs = mc.player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
            || mc.player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem;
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
            ProgressionUi.drawRecessedSlot(g, sx, sy, boxSize, border);

            if (view != null && view.texture() != null) {
                g.blit(view.texture(), sx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, sx + 2, sy + 2, boxSize - 4, 1.0f - Math.min(1.0f, cdPct));
                }
            } else {
                g.drawCenteredString(mc.font, String.valueOf(selected + 1), sx + boxSize / 2, sy + boxSize / 2 - 4, 0xFF7D6129);
            }
        }

        if (holdingFangs) {
            int wx = anyEquipped ? (sx + boxSize + 6) : sx;
            ResourceLocation rootId = ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "root");
            ResourceLocation rootTex = IronsSpellbooksCompat.getSpellIcon(rootId);
            ProgressionUi.drawRecessedSlot(g, wx, sy, boxSize, 0xFF56C271);
            if (rootTex != null) {
                g.blit(rootTex, wx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(rootId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, wx + 2, sy + 2, boxSize - 4, 1.0f - Math.min(1.0f, cdPct));
                }
            }
            String keyLbl = CombatKeyHandler.WEAPON_ABILITY_KEY.getTranslatedKeyMessage().getString();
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
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Matrix4f pose = g.pose().last().pose();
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
