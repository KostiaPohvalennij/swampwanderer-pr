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
import com.swampwanderer.item.LichBlackKatanaItem;
import com.swampwanderer.item.TwinBogIronFangsItem;
import com.swampwanderer.item.TwinBogIronFangsOffhandItem;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

/**
 * Symmetric HP & Mana HUD bars (AppleSkin-aware), chat offset, crit/backstab crosshair popups,
 * Lich Katana step distance ticks, and bottom-left spell/staff cooldown slot boxes.
 */
final class HudBarsAndIndicatorsRenderer {
    private static final ResourceLocation ISS_MANA_OVERLAY_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "mana_overlay");
    private static final ResourceLocation APPLESKIN_FOOD_OFFSET_ID =
        ResourceLocation.fromNamespaceAndPath("appleskin", "food_offset");
    private static final ResourceLocation HUD_BACKSTAB_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_backstab.png");
    private static final ResourceLocation HUD_CRIT_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_crit.png");
    private static final ResourceLocation HUD_CRIT_BACKSTAB_ICON =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/hud_crit_backstab.png");
    private static final ResourceLocation ROOT_SPELL_ID =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "root");
    private static final ResourceLocation ROOT_ABILITY_TEX =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/gui/weapon_ability_root.png");

    private static boolean manaBarDrawnThisFrame = false;
    private static boolean faithBarDrawnThisFrame = false;
    private static boolean chatPoseShifted = false;
    private static long lastCritGameTime = -100L;
    private static boolean lastCritBackstab = false;

    private HudBarsAndIndicatorsRenderer() {}

    static void resetClientState() {
        manaBarDrawnThisFrame = false;
        faithBarDrawnThisFrame = false;
        chatPoseShifted = false;
        lastCritGameTime = -100L;
        lastCritBackstab = false;
    }

    static void notifyCritHit(boolean backstab, float multiplier) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            lastCritGameTime = mc.level.getGameTime();
            lastCritBackstab = backstab;
        }
    }

    private static boolean shouldShowBottomLeftHud(Minecraft mc) {
        if (mc.player == null || !IronsSpellbooksCompat.isLoaded()) {
            return false;
        }
        int maxSlots = ProgressionClientState.getUnlockedSpellSlotCount();
        for (int i = 0; i < maxSlots; i++) {
            if (ProgressionClientState.getEquippedSpellInSlot(i) != null) {
                return true;
            }
        }
        boolean holdingFangs = mc.player.getMainHandItem().getItem() instanceof TwinBogIronFangsItem
            || mc.player.getOffhandItem().getItem() instanceof TwinBogIronFangsOffhandItem;
        return holdingFangs
            || InventoryTabsHandler.isHoldingHiveCrook(mc)
            || !InventoryTabsHandler.getHeldGenericIronsStaff(mc).isEmpty();
    }

    private static void drawSymmetricHudBar(
        GuiGraphics g,
        Font font,
        int x,
        int y,
        int barW,
        int barH,
        float current,
        float max,
        float absorption,
        int fillTop,
        int fillBottom,
        int trackBg,
        String label
    ) {
        float safeMax = Math.max(1.0f, max);
        float pct = Math.max(0.0f, Math.min(1.0f, current / safeMax));
        int innerW = barW - 4;
        int fillW = Math.round(innerW * pct);

        g.fill(x, y, x + barW, y + barH, InventoryThemeConfig.outlineDark());
        g.fill(x + 1, y + 1, x + barW - 1, y + 2, InventoryThemeConfig.accentSoft(0x77));
        g.fill(x + 1, y + barH - 2, x + barW - 1, y + barH - 1, InventoryThemeConfig.borderDim());
        g.fill(x + 1, y + 2, x + 2, y + barH - 2, InventoryThemeConfig.border());
        g.fill(x + barW - 2, y + 2, x + barW - 1, y + barH - 2, InventoryThemeConfig.border());
        g.fill(x + 2, y + 2, x + barW - 2, y + barH - 2, trackBg);

        if (fillW > 0) {
            g.fillGradient(x + 2, y + 2, x + 2 + fillW, y + barH - 2, fillTop, fillBottom);
            g.fill(x + 2, y + 2, x + 2 + fillW, y + 3, InventoryThemeConfig.accentSoft(0x44));
            g.fill(x + 2, y + barH - 3, x + 2 + fillW, y + barH - 2, InventoryThemeConfig.shadow(0x66));
        }
        for (int sx = x + 10; sx < x + barW - 3; sx += 8) {
            g.fill(sx, y + 2, sx + 1, y + barH - 2, InventoryThemeConfig.shadow(sx < x + 2 + fillW ? 0x55 : 0x77));
        }
        if (absorption > 0.0f) {
            int absW = Math.max(2, Math.round(innerW * Math.min(1.0f, absorption / safeMax)));
            g.fill(x + 2, y + barH - 3, x + 2 + absW, y + barH - 2, InventoryThemeConfig.absorptionBar());
        }

        g.pose().pushPose();
        float scale = 0.75f;
        g.pose().scale(scale, scale, 1.0f);
        int textW = font.width(label);
        float tx = ((x + barW * 0.5f) / scale) - textW * 0.5f;
        float ty = ((y + 2.0f) / scale);
        g.drawString(font, label, Math.round(tx), Math.round(ty), InventoryThemeConfig.textBright(), true);
        g.pose().popPose();
    }

    static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        manaBarDrawnThisFrame = false;
        faithBarDrawnThisFrame = false;
        chatPoseShifted = false;
    }

    static void onRenderChatLayerPre(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.options.hideGui && shouldShowBottomLeftHud(mc) && !chatPoseShifted) {
            event.getGuiGraphics().pose().pushPose();
            event.getGuiGraphics().pose().translate(0.0f, -24.0f, 0.0f);
            chatPoseShifted = true;
        }
    }

    static void onRenderGuiLayerPre(RenderGuiLayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        ResourceLocation layer = event.getName();

        if (layer.equals(VanillaGuiLayers.CHAT)) {
            return;
        }

        if (mc.gameMode == null || !mc.gameMode.canHurtPlayer()) {
            return;
        }

        if (layer.equals(ISS_MANA_OVERLAY_ID)) {
            event.setCanceled(true);
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int barW = 81;
        int barH = 10;

        if (layer.equals(VanillaGuiLayers.PLAYER_HEALTH)) {
            event.setCanceled(true);
            int x = screenW / 2 - 91;
            int y = screenH - mc.gui.leftHeight - 1;
            float hp = Math.max(0.0f, mc.player.getHealth());
            float maxHp = Math.max(1.0f, mc.player.getMaxHealth());
            float abs = Math.max(0.0f, mc.player.getAbsorptionAmount());
            String label = abs > 0.5f
                ? (Math.round(hp) + "+" + Math.round(abs) + "/" + Math.round(maxHp))
                : (Math.round(hp) + "/" + Math.round(maxHp));
            drawSymmetricHudBar(
                g, mc.font, x, y, barW, barH, hp, maxHp, abs,
                InventoryThemeConfig.hpBarTop(), InventoryThemeConfig.hpBarBottom(), InventoryThemeConfig.hpBarTrack(),
                label
            );
            mc.gui.leftHeight += 11;
            return;
        }

        if (!manaBarDrawnThisFrame
                && (layer.equals(APPLESKIN_FOOD_OFFSET_ID) || layer.equals(VanillaGuiLayers.FOOD_LEVEL))
                && IronsSpellbooksCompat.isLoaded()) {
            manaBarDrawnThisFrame = true;
            int maxMana = InventoryTabsHandler.cachedAttr(InventoryTabsHandler.ATTR_ISS_MAX_MANA)
                .map(attr -> (int) Math.round(mc.player.getAttributeValue(attr)))
                .orElse(0);
            if (maxMana > 0) {
                int curMana = Math.max(0, Math.min(maxMana, IronsSpellbooksCompat.getClientMana()));
                int x = screenW / 2 + 10;
                int y = screenH - mc.gui.rightHeight - 1;
                String label = curMana + "/" + maxMana;
                drawSymmetricHudBar(
                    g, mc.font, x, y, barW, barH, curMana, maxMana, 0.0f,
                    InventoryThemeConfig.manaBarTop(), InventoryThemeConfig.manaBarBottom(), InventoryThemeConfig.manaBarTrack(),
                    label
                );
                mc.gui.rightHeight += 11;
            }
        }

        if (!faithBarDrawnThisFrame
                && (layer.equals(APPLESKIN_FOOD_OFFSET_ID) || layer.equals(VanillaGuiLayers.FOOD_LEVEL))
                && ProgressionClientState.isSubclassActive(com.swampwanderer.classes.SubclassType.MONK)) {
            faithBarDrawnThisFrame = true;
            int maxFaith = Math.max(1, Math.round(ProgressionClientState.getClientMaxFaith()));
            int curFaith = Math.max(0, Math.min(maxFaith, Math.round(ProgressionClientState.getClientFaith())));
            int x = screenW / 2 + 10;
            int y = screenH - mc.gui.rightHeight - 1;
            String label = curFaith + "/" + maxFaith;
            drawSymmetricHudBar(
                g, mc.font, x, y, barW, barH, curFaith, maxFaith, 0.0f,
                InventoryThemeConfig.faithBarTop(), InventoryThemeConfig.faithBarBottom(), InventoryThemeConfig.faithBarTrack(),
                label
            );
            mc.gui.rightHeight += 11;
        }
    }

    static void onRenderGuiLayerPost(RenderGuiLayerEvent.Post event) {
        if (chatPoseShifted && event.getName().equals(VanillaGuiLayers.CHAT)) {
            event.getGuiGraphics().pose().popPose();
            chatPoseShifted = false;
        }
    }

    static void onRenderHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();

        if (mc.player.getMainHandItem().getItem() instanceof LichBlackKatanaItem) {
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            int bx = sw / 2 - 94;
            int baseY = sh - 5;
            int accent = InventoryThemeConfig.accent();
            int stepDist = LichKatanaClientInput.lichStepDistance();
            for (int i = 0; i < 4; i++) {
                int py = baseY - i * 5;
                boolean filled = i < stepDist;
                g.fill(bx, py - 3, bx + 2, py, filled ? accent : 0x55FFFFFF);
            }
        }

        if (mc.level != null) {
            long critAge = mc.level.getGameTime() - lastCritGameTime;
            if (critAge >= 0 && critAge <= 18) {
                float alpha = critAge <= 10 ? 1.0f : Math.max(0.0f, 1.0f - (critAge - 10) / 8.0f);
                int sw = mc.getWindow().getGuiScaledWidth();
                int sh = mc.getWindow().getGuiScaledHeight();
                RenderSystem.enableBlend();
                g.setColor(1.0f, 1.0f, 1.0f, alpha);
                g.blit(lastCritBackstab ? HUD_CRIT_BACKSTAB_ICON : HUD_CRIT_ICON, sw / 2 - 8, sh / 2 - 26, 0, 0, 16, 16, 16, 16);
                g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
        }

        if (ClientWeaponAndSpellHotkeys.cachedBackstabIndicator()) {
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            RenderSystem.enableBlend();
            g.blit(HUD_BACKSTAB_ICON, sw / 2 - 8, sh / 2 + 12, 0, 0, 16, 16, 16, 16);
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
        boolean holdingHiveCrook = InventoryTabsHandler.isHoldingHiveCrook(mc);
        ItemStack genericStaff = holdingHiveCrook ? ItemStack.EMPTY : InventoryTabsHandler.getHeldGenericIronsStaff(mc);
        boolean holdingGenericStaff = !genericStaff.isEmpty();
        if (!anyEquipped && !holdingFangs && !holdingHiveCrook && !holdingGenericStaff) {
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
            MagicSpellView view = spellId != null ? InventoryTabsHandler.getSpellsById().get(spellId) : null;
            ProgressionUi.drawBoxFrame(g, sx, sy, boxSize, boxSize);
            ProgressionUi.drawRecessedSlot(g, sx + 3, sy + 3, boxSize - 6, border);

            if (view != null && view.texture() != null) {
                g.blit(view.texture(), sx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, sx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
                }
            } else {
                g.drawCenteredString(mc.font, String.valueOf(selected + 1), sx + boxSize / 2, sy + boxSize / 2 - 4, InventoryThemeConfig.textDim());
            }
        }

        if (holdingFangs) {
            int wx = anyEquipped ? (sx + boxSize + 6) : sx;
            ProgressionUi.drawBoxFrame(g, wx, sy, boxSize, boxSize);
            ProgressionUi.drawRecessedSlot(g, wx + 3, sy + 3, boxSize - 6, InventoryThemeConfig.border());
            g.blit(ROOT_ABILITY_TEX, wx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 32, 32, 32, 32);
            float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(ROOT_SPELL_ID);
            if (cdPct > 0.001f) {
                drawClockwiseCooldownSweep(g, wx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
            }
            String keyLbl = InventoryTabsHandler.shortKeyLabel(InventoryTabsHandler.WEAPON_ABILITY_KEY);
            int kw = mc.font.width(keyLbl);
            g.drawString(mc.font, keyLbl, wx + boxSize - kw - 3, sy + boxSize - 10, InventoryThemeConfig.textBright(), true);
        }

        if (holdingHiveCrook && !IronsSpellbooksCompat.HIVE_CROOK_SPELLS.isEmpty()) {
            int hx = sx + (anyEquipped ? (boxSize + 6) : 0) + (holdingFangs ? (boxSize + 6) : 0);
            int idx = Math.max(0, Math.min(IronsSpellbooksCompat.HIVE_CROOK_SPELLS.size() - 1, InventoryTabsHandler.getSelectedHiveCrookSpell()));
            ResourceLocation spellId = IronsSpellbooksCompat.HIVE_CROOK_SPELLS.get(idx);
            MagicSpellView view = spellId != null ? InventoryTabsHandler.getSpellsById().get(spellId) : null;
            ResourceLocation iconTex = (view != null && view.texture() != null)
                ? view.texture()
                : (spellId != null ? IronsSpellbooksCompat.getSpellIcon(spellId) : null);
            ProgressionUi.drawBoxFrame(g, hx, sy, boxSize, boxSize);
            ProgressionUi.drawRecessedSlot(g, hx + 3, sy + 3, boxSize - 6, InventoryThemeConfig.border());
            if (iconTex != null) {
                g.blit(iconTex, hx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, hx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
                }
            }
            String wheelLbl = InventoryTabsHandler.shortKeyLabel(InventoryTabsHandler.WEAPON_ABILITY_KEY);
            g.drawString(mc.font, wheelLbl, hx + 3, sy + 2, InventoryThemeConfig.accent(), true);
            String castLbl = InventoryTabsHandler.shortKeyLabel(InventoryTabsHandler.BACKSTAB_STRIKE_KEY);
            int kw = mc.font.width(castLbl);
            g.drawString(mc.font, castLbl, hx + boxSize - kw - 3, sy + boxSize - 10, InventoryThemeConfig.textBright(), true);
        }

        if (holdingGenericStaff) {
            int gx = sx + (anyEquipped ? (boxSize + 6) : 0) + (holdingFangs ? (boxSize + 6) : 0);
            int idx = IronsSpellbooksCompat.getStaffSelectedSlot(genericStaff);
            List<ResourceLocation> bound = IronsSpellbooksCompat.getStaffBoundSpells(genericStaff);
            ResourceLocation spellId = idx < bound.size() ? bound.get(idx) : null;
            MagicSpellView view = spellId != null ? InventoryTabsHandler.getSpellsById().get(spellId) : null;
            ResourceLocation iconTex = (view != null && view.texture() != null)
                ? view.texture()
                : (spellId != null ? IronsSpellbooksCompat.getSpellIcon(spellId) : null);
            ProgressionUi.drawBoxFrame(g, gx, sy, boxSize, boxSize);
            ProgressionUi.drawRecessedSlot(g, gx + 3, sy + 3, boxSize - 6, InventoryThemeConfig.border());
            if (iconTex != null) {
                g.blit(iconTex, gx + 5, sy + 5, 26, 26, 0.0f, 0.0f, 16, 16, 16, 16);
                float cdPct = IronsSpellbooksCompat.getClientCooldownPercent(spellId);
                if (cdPct > 0.001f) {
                    drawClockwiseCooldownSweep(g, gx + 4, sy + 4, boxSize - 8, 1.0f - Math.min(1.0f, cdPct));
                }
            } else {
                g.drawCenteredString(mc.font, String.valueOf(idx + 1), gx + boxSize / 2, sy + boxSize / 2 - 4, InventoryThemeConfig.textMuted());
            }
            String wheelLbl = InventoryTabsHandler.shortKeyLabel(InventoryTabsHandler.WEAPON_ABILITY_KEY);
            g.drawString(mc.font, wheelLbl, gx + 3, sy + 2, InventoryThemeConfig.accent(), true);
            String castLbl = InventoryTabsHandler.shortKeyLabel(InventoryTabsHandler.BACKSTAB_STRIKE_KEY);
            int kw = mc.font.width(castLbl);
            g.drawString(mc.font, castLbl, gx + boxSize - kw - 3, sy + boxSize - 10, InventoryThemeConfig.textBright(), true);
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
            int c = InventoryThemeConfig.cooldownSweepFill();
            int ca = (c >>> 24) & 0xFF, cr = (c >>> 16) & 0xFF, cg = (c >>> 8) & 0xFF, cb = c & 0xFF;
            BufferBuilder fillBuf = tesselator.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            fillBuf.addVertex(pose, cx, cy, 10.0f).setColor(cr, cg, cb, ca);
            for (int i = 0; i <= filledSteps; i++) {
                double ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / steps;
                fillBuf.addVertex(pose, cx + (float) Math.cos(ang) * radius, cy + (float) Math.sin(ang) * radius, 10.0f)
                    .setColor(cr, cg, cb, ca);
            }
            BufferUploader.drawWithShader(fillBuf.buildOrThrow());
        }
        if (filledSteps < steps) {
            int c = InventoryThemeConfig.cooldownSweepDark();
            int ca = (c >>> 24) & 0xFF, cr = (c >>> 16) & 0xFF, cg = (c >>> 8) & 0xFF, cb = c & 0xFF;
            BufferBuilder darkBuf = tesselator.begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            darkBuf.addVertex(pose, cx, cy, 10.0f).setColor(cr, cg, cb, ca);
            for (int i = filledSteps; i <= steps; i++) {
                double ang = -Math.PI / 2.0 + (2.0 * Math.PI * i) / steps;
                darkBuf.addVertex(pose, cx + (float) Math.cos(ang) * radius, cy + (float) Math.sin(ang) * radius, 10.0f)
                    .setColor(cr, cg, cb, ca);
            }
            BufferUploader.drawWithShader(darkBuf.buildOrThrow());
        }

        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        g.disableScissor();
    }
}
