package com.swampwanderer.client;

import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.progression.ProgressionNetwork;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Pure display HUD overlay for the server-computed TestDummyEntity damage meter.
 * Renders in the top-right corner using strictly InventoryThemeConfig colors
 * and translatable lang keys (uk_ua / en_us).
 */
@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class DummyDamageHudOverlay {
    private static final Component TITLE = Component.translatable("hud.swampwanderer.dummy.title");
    private static final Component CRIT_TAG = Component.translatable("hud.swampwanderer.dummy.crit_tag");
    private static final Component LBL_LAST = Component.translatable("hud.swampwanderer.dummy.last_hit");
    private static final Component LBL_TOTAL = Component.translatable("hud.swampwanderer.dummy.total");
    private static final Component LBL_DPS = Component.translatable("hud.swampwanderer.dummy.dps");
    private static final Component LBL_DPS_5S = Component.translatable("hud.swampwanderer.dummy.dps_5s");
    private static final Component LBL_MAX = Component.translatable("hud.swampwanderer.dummy.max_hit");
    private static final Component LBL_NORMAL = Component.translatable("hud.swampwanderer.dummy.cat_normal");
    private static final Component LBL_SPELL = Component.translatable("hud.swampwanderer.dummy.cat_spell");
    private static final Component LBL_ABILITY = Component.translatable("hud.swampwanderer.dummy.cat_weapon_ability");
    private static final Component LBL_OTHER = Component.translatable("hud.swampwanderer.dummy.cat_other");
    private static final Component HINT = Component.translatable("hud.swampwanderer.dummy.hint");

    private static volatile ProgressionNetwork.DummyStatsPayload currentStats = null;

    private DummyDamageHudOverlay() {}

    public static void handleStatsPacket(ProgressionNetwork.DummyStatsPayload payload) {
        currentStats = (payload != null && payload.active()) ? payload : null;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        currentStats = null;
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        ProgressionNetwork.DummyStatsPayload stats = currentStats;
        if (stats == null || !stats.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || mc.options.hideGui) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int guiW = g.guiWidth();
        int pad = 6;
        int rowH = 10;

        Component title = TITLE;
        Component duration = Component.translatable("hud.swampwanderer.dummy.duration", fmt(stats.durationSec()));
        Component critTag = CRIT_TAG;

        Component lblLast = LBL_LAST;
        String valLast = fmt(stats.lastHit());
        Component lblTotal = LBL_TOTAL;
        String valTotal = fmt(stats.totalDamage());
        Component lblDps = LBL_DPS;
        String valDps = fmt(stats.totalDps());
        Component lblDps5 = LBL_DPS_5S;
        String valDps5 = fmt(stats.dps5s());
        Component lblMax = LBL_MAX;
        String valMax = fmt(stats.maxHit());

        Component lblNormal = LBL_NORMAL;
        String valNormal = fmt(stats.normalDamage());
        Component lblSpell = LBL_SPELL;
        String valSpell = fmt(stats.spellDamage());
        Component lblAbility = LBL_ABILITY;
        String valAbility = fmt(stats.weaponAbilityDamage());
        Component lblOther = LBL_OTHER;
        String valOther = fmt(stats.otherDamage());
        Component hint = HINT;

        int critW = font.width(critTag) + 4;
        int maxContentW = font.width(title) + 12 + font.width(duration);
        maxContentW = Math.max(maxContentW, font.width(lblLast) + 10 + font.width(valLast) + (stats.lastHitCrit() ? critW : 0));
        maxContentW = Math.max(maxContentW, font.width(lblTotal) + 10 + font.width(valTotal));
        maxContentW = Math.max(maxContentW, font.width(lblDps) + 10 + font.width(valDps));
        maxContentW = Math.max(maxContentW, font.width(lblDps5) + 10 + font.width(valDps5));
        maxContentW = Math.max(maxContentW, font.width(lblMax) + 10 + font.width(valMax) + (stats.maxHitCrit() ? critW : 0));
        maxContentW = Math.max(maxContentW, font.width(lblNormal) + 10 + font.width(valNormal));
        maxContentW = Math.max(maxContentW, font.width(lblSpell) + 10 + font.width(valSpell));
        maxContentW = Math.max(maxContentW, font.width(lblAbility) + 10 + font.width(valAbility));
        maxContentW = Math.max(maxContentW, font.width(lblOther) + 10 + font.width(valOther));
        maxContentW = Math.max(maxContentW, font.width(hint));

        int boxW = Math.min(Math.max(150, maxContentW + pad * 2), Math.max(100, guiW - 12));
        // Header + divider + 5 main rows + divider + 4 breakdown rows + divider + hint
        int boxH = pad + rowH + 4 + (rowH * 5) + 4 + (rowH * 4) + 4 + rowH + pad - 2;
        ClientHudConfig hudCfg = ClientHudConfig.get();
        if (!hudCfg.layout(ClientHudConfig.W_DUMMY).enabled) {
            return;
        }
        float scale = net.minecraft.util.Mth.clamp(hudCfg.layout(ClientHudConfig.W_DUMMY).scale, 0.6f, 1.6f);
        int[] pos = hudCfg.resolvePos(ClientHudConfig.W_DUMMY, guiW, g.guiHeight(), Math.round(boxW * scale), Math.round(boxH * scale));
        int x = 0;
        int y = 0;

        g.pose().pushPose();
        g.pose().translate(pos[0], pos[1], 0);
        g.pose().scale(scale, scale, 1.0f);

        int bgTop = InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelTop(), 0xE0);
        int bgBot = InventoryThemeConfig.withAlpha(InventoryThemeConfig.panelBottom(), 0xE0);
        int border = InventoryThemeConfig.border();
        int divider = InventoryThemeConfig.divider();

        g.fillGradient(x, y, x + boxW, y + boxH, bgTop, bgBot);
        g.fill(x, y, x + boxW, y + 1, border);
        g.fill(x, y + boxH - 1, x + boxW, y + boxH, border);
        g.fill(x, y, x + 1, y + boxH, border);
        g.fill(x + boxW - 1, y, x + boxW, y + boxH, border);

        int lx = x + pad;
        int rx = x + boxW - pad;
        int cy = y + pad;

        // Header
        g.drawString(font, title, lx, cy, InventoryThemeConfig.accent(), false);
        g.drawString(font, duration, rx - font.width(duration), cy, InventoryThemeConfig.textDim(), false);
        cy += rowH;
        g.fill(lx, cy + 1, rx, cy + 2, divider);
        cy += 4;

        // Core metrics
        drawValueRow(g, font, lx, rx, cy, lblLast, valLast, InventoryThemeConfig.textDim(), InventoryThemeConfig.textBright(), stats.lastHitCrit() ? critTag : null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblTotal, valTotal, InventoryThemeConfig.textDim(), InventoryThemeConfig.textBright(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblDps, valDps, InventoryThemeConfig.textDim(), InventoryThemeConfig.textBright(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblDps5, valDps5, InventoryThemeConfig.textDim(), InventoryThemeConfig.textBright(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblMax, valMax, InventoryThemeConfig.textDim(), InventoryThemeConfig.textBright(), stats.maxHitCrit() ? critTag : null);
        cy += rowH;

        g.fill(lx, cy + 1, rx, cy + 2, divider);
        cy += 4;

        // Breakdown by category
        drawValueRow(g, font, lx, rx, cy, lblNormal, valNormal, InventoryThemeConfig.text(), InventoryThemeConfig.text(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblSpell, valSpell, InventoryThemeConfig.manaText(), InventoryThemeConfig.manaText(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblAbility, valAbility, InventoryThemeConfig.accent(), InventoryThemeConfig.accent(), null);
        cy += rowH;
        drawValueRow(g, font, lx, rx, cy, lblOther, valOther, InventoryThemeConfig.staminaText(), InventoryThemeConfig.staminaText(), null);
        cy += rowH;

        g.fill(lx, cy + 1, rx, cy + 2, divider);
        cy += 4;

        g.drawString(font, hint, lx, cy, InventoryThemeConfig.textMuted(), false);
        g.pose().popPose();
    }

    private static void drawValueRow(
        GuiGraphics g,
        Font font,
        int lx,
        int rx,
        int y,
        Component label,
        String value,
        int labelColor,
        int valueColor,
        Component critTag
    ) {
        g.drawString(font, label, lx, y, labelColor, false);
        int valW = font.width(value);
        int valX = rx - valW;
        if (critTag != null) {
            int cw = font.width(critTag);
            g.drawString(font, critTag, rx - cw, y, InventoryThemeConfig.statusWarning(), false);
            valX = rx - cw - 4 - valW;
        }
        g.drawString(font, value, valX, y, valueColor, false);
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
