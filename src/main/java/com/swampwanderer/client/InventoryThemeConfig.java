package com.swampwanderer.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Persistent client-side color theme configuration for Inventory, Crafting, and Progression UI.
 */
public final class InventoryThemeConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(InventoryThemeConfig.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "swampwanderer-theme.json";

    public static final int DEFAULT_PANEL = 0x14141B;
    public static final int DEFAULT_BUTTON = 0x1E1B24;
    public static final int DEFAULT_BORDER = 0x7D6129;
    public static final int DEFAULT_ACCENT = 0xE5C158;
    public static final int DEFAULT_SLOT = 0x0F0F14;
    public static final int DEFAULT_TEXT = 0xD4AF37;

    private static int panelRgb = DEFAULT_PANEL;
    private static int buttonRgb = DEFAULT_BUTTON;
    private static int borderRgb = DEFAULT_BORDER;
    private static int accentRgb = DEFAULT_ACCENT;
    private static int slotRgb = DEFAULT_SLOT;
    private static int textRgb = DEFAULT_TEXT;
    private static boolean loaded = false;

    private InventoryThemeConfig() {}

    public static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = configPath();
        if (!Files.exists(path)) {
            return;
        }
        try {
            String json = Files.readString(path, StandardCharsets.UTF_8);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has("panel")) panelRgb = obj.get("panel").getAsInt() & 0xFFFFFF;
            if (obj.has("button")) buttonRgb = obj.get("button").getAsInt() & 0xFFFFFF;
            if (obj.has("border")) borderRgb = obj.get("border").getAsInt() & 0xFFFFFF;
            if (obj.has("accent")) accentRgb = obj.get("accent").getAsInt() & 0xFFFFFF;
            if (obj.has("slot")) slotRgb = obj.get("slot").getAsInt() & 0xFFFFFF;
            if (obj.has("text")) textRgb = obj.get("text").getAsInt() & 0xFFFFFF;
        } catch (Exception e) {
            LOGGER.warn("[InventoryThemeConfig] Failed to load theme config from {}, using defaults", path, e);
        }
    }

    public static void setColors(int panel, int button, int border, int accent, int slot, int text) {
        panelRgb = panel & 0xFFFFFF;
        buttonRgb = button & 0xFFFFFF;
        borderRgb = border & 0xFFFFFF;
        accentRgb = accent & 0xFFFFFF;
        slotRgb = slot & 0xFFFFFF;
        textRgb = text & 0xFFFFFF;
        save();
    }

    public static void save() {
        loaded = true;
        JsonObject obj = new JsonObject();
        obj.addProperty("panel", panelRgb);
        obj.addProperty("button", buttonRgb);
        obj.addProperty("border", borderRgb);
        obj.addProperty("accent", accentRgb);
        obj.addProperty("slot", slotRgb);
        obj.addProperty("text", textRgb);
        Path path = configPath();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(obj), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[InventoryThemeConfig] Failed to save theme config to {}", path, e);
        }
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }

    public static int getPanelRgb() { ensureLoaded(); return panelRgb; }
    public static int getButtonRgb() { ensureLoaded(); return buttonRgb; }
    public static int getBorderRgb() { ensureLoaded(); return borderRgb; }
    public static int getAccentRgb() { ensureLoaded(); return accentRgb; }
    public static int getSlotRgb() { ensureLoaded(); return slotRgb; }
    public static int getTextRgb() { ensureLoaded(); return textRgb; }

    public static int panelTop() { return 0xFF000000 | getPanelRgb(); }
    public static int panelBottom() { return 0xFF000000 | scaleRgb(getPanelRgb(), 0.72f); }
    public static int headerTop() { return 0xFF000000 | scaleRgb(getPanelRgb(), 1.32f); }
    public static int headerBottom() { return 0xFF000000 | getPanelRgb(); }

    public static int buttonTop(boolean selected, boolean hovered) {
        float factor = selected ? 1.45f : (hovered ? 1.22f : 1.0f);
        return 0xFF000000 | scaleRgb(getButtonRgb(), factor);
    }

    public static int buttonBottom(boolean selected, boolean hovered) {
        float factor = selected ? 0.92f : (hovered ? 0.80f : 0.68f);
        return 0xFF000000 | scaleRgb(getButtonRgb(), factor);
    }

    public static int border() { return 0xFF000000 | getBorderRgb(); }
    public static int borderSoft(int alpha) { return ((alpha & 0xFF) << 24) | getBorderRgb(); }
    public static int borderDim() { return 0xFF000000 | scaleRgb(getBorderRgb(), 0.50f); }
    public static int divider() { return 0xCC000000 | getBorderRgb(); }
    public static int accent() { return 0xFF000000 | getAccentRgb(); }
    public static int accentSoft(int alpha) { return ((alpha & 0xFF) << 24) | getAccentRgb(); }
    public static int cornerSparkle() { return accentSoft(0x99); }
    public static int slotBg() { return 0xFF000000 | getSlotRgb(); }
    public static int slotBorder() { return 0xFF000000 | scaleRgb(getBorderRgb(), 0.88f); }
    public static int slotInnerShadow() { return 0xCC000000 | scaleRgb(getSlotRgb(), 0.18f); }
    public static int shadow(int alpha) { return ((alpha & 0xFF) << 24) | scaleRgb(getSlotRgb(), 0.25f); }
    public static int outlineDark() { return 0xFF000000 | scaleRgb(getSlotRgb(), 0.35f); }
    public static int panelAlt() { return 0xFF000000 | scaleRgb(getPanelRgb(), 0.86f); }
    public static int panelOverlay(int alpha) { return ((alpha & 0xFF) << 24) | getPanelRgb(); }
    public static int hoverFill() { return accentSoft(0x28); }
    public static int selectedFill() { return accentSoft(0x36); }
    public static int scrollbarTrack() { return 0xFF000000 | scaleRgb(getSlotRgb(), 0.72f); }
    public static int scrollbarThumb(boolean hovered) { return hovered ? accent() : border(); }
    public static int disabledBgTop() { return 0xFF000000 | scaleRgb(getPanelRgb(), 0.78f); }
    public static int disabledBgBottom() { return 0xFF000000 | scaleRgb(getPanelRgb(), 0.56f); }
    public static int disabledBorder() { return 0xFF000000 | scaleRgb(getBorderRgb(), 0.46f); }
    public static int disabledText() { return 0xFF000000 | scaleRgb(getTextRgb(), 0.45f); }
    public static int text() { return 0xFF000000 | getTextRgb(); }
    public static int textDim() { return 0xFF000000 | scaleRgb(getTextRgb(), 0.72f); }
    public static int textMuted() { return 0xFF000000 | scaleRgb(getTextRgb(), 0.58f); }
    public static int textBright() { return 0xFF000000 | brightenRgb(getTextRgb(), 42); }

    // Semantic theme-blended helpers (zero hardcoded colors outside InventoryThemeConfig)
    public static int hpBarTop() { return 0xFF000000 | blendRgb(getAccentRgb(), 0xD93848, 0.78f); }
    public static int hpBarBottom() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x8C1826, 0.76f); }
    public static int hpBarTrack() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x2E0A10, 0.65f); }
    public static int hpText() { return 0xFF000000 | blendRgb(getTextRgb(), 0xE67373, 0.65f); }
    public static int absorptionBar() { return 0xFF000000 | blendRgb(getAccentRgb(), 0xF2C94C, 0.60f); }

    public static int manaBarTop() { return 0xFF000000 | blendRgb(getAccentRgb(), 0x3D9DF2, 0.78f); }
    public static int manaBarBottom() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x1A4F96, 0.76f); }
    public static int manaBarTrack() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x0A1B33, 0.65f); }
    public static int manaText() { return 0xFF000000 | blendRgb(getTextRgb(), 0x74C0FC, 0.65f); }

    public static int faithBarTop() { return 0xFF000000 | blendRgb(getAccentRgb(), 0xF0C24B, 0.78f); }
    public static int faithBarBottom() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x9E6F16, 0.76f); }
    public static int faithBarTrack() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x2E2208, 0.65f); }
    public static int faithText() { return 0xFF000000 | blendRgb(getTextRgb(), 0xF6D87A, 0.65f); }

    public static int staminaText() { return 0xFF000000 | blendRgb(getTextRgb(), 0x72DB86, 0.65f); }
    public static int xpBarFill() { return 0xFF000000 | blendRgb(getAccentRgb(), 0xA874E6, 0.62f); }
    public static int xpBarTrack() { return 0xFF000000 | blendRgb(getSlotRgb(), 0x231936, 0.60f); }
    public static int xpText() { return 0xFF000000 | blendRgb(getTextRgb(), 0xCCB6EE, 0.58f); }

    public static int statusPositive() { return 0xFF000000 | blendRgb(getTextRgb(), 0x5FD47B, 0.70f); }
    public static int statusPositiveBg() { return 0xFF000000 | blendRgb(getPanelRgb(), 0x1D3B26, 0.65f); }
    public static int statusWarning() { return 0xFF000000 | blendRgb(getAccentRgb(), 0xF2C94C, 0.55f); }
    public static int statusNegative() { return 0xFF000000 | blendRgb(getTextRgb(), 0xD95C5C, 0.74f); }
    public static int statusNegativeBg() { return 0xFF000000 | blendRgb(getPanelRgb(), 0x421E22, 0.65f); }

    public static int curioVisibleDot() { return accent(); }
    public static int curioHiddenDot() { return 0xFF000000 | blendRgb(getBorderRgb(), 0xC43B3B, 0.78f); }

    public static int cooldownSweepFill() { return accentSoft(0x48); }
    public static int cooldownSweepDark() { return shadow(0xAA); }

    public static int withAlpha(int rgbOrArgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgbOrArgb & 0xFFFFFF);
    }

    public static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        return (a << 24) | brightenRgb(argb & 0xFFFFFF, delta);
    }

    public static int dim(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        return (a << 24) | scaleRgb(argb & 0xFFFFFF, factor);
    }

    private static int blendRgb(int baseRgb, int tintRgb, float tintRatio) {
        float t = Math.max(0.0f, Math.min(1.0f, tintRatio));
        float inv = 1.0f - t;
        int r = Math.round(((baseRgb >> 16) & 0xFF) * inv + ((tintRgb >> 16) & 0xFF) * t);
        int g = Math.round(((baseRgb >> 8) & 0xFF) * inv + ((tintRgb >> 8) & 0xFF) * t);
        int b = Math.round((baseRgb & 0xFF) * inv + (tintRgb & 0xFF) * t);
        return (Math.min(255, Math.max(0, r)) << 16)
            | (Math.min(255, Math.max(0, g)) << 8)
            | Math.min(255, Math.max(0, b));
    }

    private static int brightenRgb(int rgb, int delta) {
        int r = Math.min(255, Math.max(0, ((rgb >> 16) & 0xFF) + delta));
        int g = Math.min(255, Math.max(0, ((rgb >> 8) & 0xFF) + delta));
        int b = Math.min(255, Math.max(0, (rgb & 0xFF) + delta));
        return (r << 16) | (g << 8) | b;
    }

    private static int scaleRgb(int rgb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }
}
