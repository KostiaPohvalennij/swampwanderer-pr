package com.swampwanderer.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
            LOGGER.warn("Failed to load theme config {}: {}", path, e.getMessage());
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
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(obj), StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.warn("Failed to save theme config {}: {}", path, e.getMessage());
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
    public static int accent() { return 0xFF000000 | getAccentRgb(); }
    public static int accentSoft(int alpha) { return ((alpha & 0xFF) << 24) | getAccentRgb(); }
    public static int slotBg() { return 0xFF000000 | getSlotRgb(); }
    public static int slotBorder() { return 0xFF000000 | scaleRgb(getBorderRgb(), 0.88f); }
    public static int text() { return 0xFF000000 | getTextRgb(); }
    public static int textDim() { return 0xFF000000 | scaleRgb(getTextRgb(), 0.72f); }

    private static int scaleRgb(int rgb, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.min(255, Math.max(0, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }
}
