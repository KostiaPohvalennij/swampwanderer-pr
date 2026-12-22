package com.swampwanderer.client;

import com.swampwanderer.combat.GrabConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Dedicated Dev Menu (F9) for live-tuning Grab camera angle/position, hold distance,
 * timers, and punch animation pose angles, styled identically to the Inventory UI.
 */
public class GrabDevScreen extends Screen {
    @FunctionalInterface
    private interface FloatGetter { float get(); }
    @FunctionalInterface
    private interface FloatSetter { void set(float v); }

    private record SliderRow(
        String label,
        int rowX, int slotX, int slotY, int slotW, int slotH,
        int trackX, int trackY, int trackW, int trackH,
        float min, float max,
        EditBox box,
        FloatGetter getter,
        FloatSetter setter
    ) {}

    private int activeTab = 0; // 0 = Camera & Gameplay, 1 = Animation
    private boolean collapsed = false;
    private final List<SliderRow> rows = new ArrayList<>();
    private boolean syncing = false;
    private int activeSlider = -1;
    private long lastOrbitNano = 0L;

    private static final int PAD = 10;
    private static final int PANEL_W = 250;
    private static final int TOP_BAR_H = 26;
    private static final int TOP_Y = 30;

    public GrabDevScreen() {
        super(Component.literal("Захват (Dev)"));
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.rows.clear();

        // Top tab bar
        int tabX = PAD;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 4, 88, 20, "Камера", b -> { activeTab = 0; collapsed = false; rebuildWidgets(); }, activeTab == 0 && !collapsed));
        tabX += 92;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 4, 92, 20, "Анімація", b -> { activeTab = 1; collapsed = false; rebuildWidgets(); }, activeTab == 1 && !collapsed));
        tabX += 96;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 4, 92, 20, collapsed ? "Розгорнути" : "Згорнути", b -> { collapsed = !collapsed; rebuildWidgets(); }, collapsed));
        tabX += 96;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 4, 72, 20, "Закрити", b -> this.onClose(), false));

        if (collapsed) {
            return;
        }

        // Panel placed on the RIGHT edge so the center/left world view stays wide open for live tweaking!
        int px = this.width - PANEL_W - PAD;
        int panelBottom = this.height - 8;
        int bottomBtnY = panelBottom - 24;

        GrabConfig c = GrabConfig.get();
        int rowCount = (activeTab == 0) ? 10 : 10;
        int fy = TOP_Y + 24;
        int availH = (bottomBtnY - 6) - fy;
        int stepH = Mth.clamp(availH / rowCount, 17, 25);
        int slotH = Mth.clamp(stepH - 7, 11, 14);

        if (activeTab == 0) {
            fy = addRow("Назад (back)",    px + 6, fy, PANEL_W - 12, slotH, -1.0f, 5.0f, 0.05f, () -> c.backShift, v -> c.backShift = v) + stepH;
            fy = addRow("Збоку (side)",    px + 6, fy, PANEL_W - 12, slotH, -3.0f, 4.0f, 0.05f, () -> c.sideOffset, v -> c.sideOffset = v) + stepH;
            fy = addRow("Висота кам.",     px + 6, fy, PANEL_W - 12, slotH, -1.5f, 2.5f, 0.05f, () -> c.camHeightOffset, v -> c.camHeightOffset = v) + stepH;
            fy = addRow("Поворот Yaw",     px + 6, fy, PANEL_W - 12, slotH, -45.0f, 45.0f, 1.0f, () -> c.lookYawOffset, v -> c.lookYawOffset = v) + stepH;
            fy = addRow("Нахил Pitch",     px + 6, fy, PANEL_W - 12, slotH, -35.0f, 35.0f, 1.0f, () -> c.lookPitchOffset, v -> c.lookPitchOffset = v) + stepH;
            fy = addRow("Центр висоти",    px + 6, fy, PANEL_W - 12, slotH, 0.5f, 2.2f, 0.04f, () -> c.midHeight, v -> c.midHeight = v) + stepH;
            fy = addRow("Дист. цілі",      px + 6, fy, PANEL_W - 12, slotH, 0.5f, 2.5f, 0.05f, () -> c.holdDistance, v -> c.holdDistance = v) + stepH;
            fy = addRow("Макс. час (с)",   px + 6, fy, PANEL_W - 12, slotH, 1.0f, 20.0f, 0.5f, () -> c.maxGrabSeconds, v -> c.maxGrabSeconds = Math.max(1.0f, v)) + stepH;
            fy = addRow("Вікно уд. (с)",   px + 6, fy, PANEL_W - 12, slotH, 0.5f, 6.0f, 0.1f, () -> c.punchWindowSeconds, v -> c.punchWindowSeconds = Math.max(0.5f, v)) + stepH;
            addRow("Урон удару",           px + 6, fy, PANEL_W - 12, slotH, 0.0f, 40.0f, 0.5f, () -> c.punchDamage, v -> c.punchDamage = Math.max(0.0f, v));
        } else {
            fy = addRow("Трим. рука X",    px + 6, fy, PANEL_W - 12, slotH, -3.1f, 0.5f, 0.04f, () -> c.holdArmX, v -> c.holdArmX = v) + stepH;
            fy = addRow("Трим. рука Y",    px + 6, fy, PANEL_W - 12, slotH, -1.5f, 1.5f, 0.04f, () -> c.holdArmY, v -> c.holdArmY = v) + stepH;
            fy = addRow("Замах підйом",    px + 6, fy, PANEL_W - 12, slotH, -2.5f, 0.5f, 0.04f, () -> c.windupArmX, v -> c.windupArmX = v) + stepH;
            fy = addRow("Замах назад",     px + 6, fy, PANEL_W - 12, slotH, -2.2f, 2.2f, 0.04f, () -> c.windupArmY, v -> c.windupArmY = v) + stepH;
            fy = addRow("Поворот кулака",  px + 6, fy, PANEL_W - 12, slotH, -3.14f, 3.14f, 0.05f, () -> c.armRoll, v -> c.armRoll = v) + stepH;
            fy = addRow("Удар підйом",     px + 6, fy, PANEL_W - 12, slotH, -2.5f, 0.5f, 0.04f, () -> c.strikeArmX, v -> c.strikeArmX = v) + stepH;
            fy = addRow("Удар вперед",     px + 6, fy, PANEL_W - 12, slotH, -2.2f, 2.5f, 0.04f, () -> c.strikeArmY, v -> c.strikeArmY = v) + stepH;
            fy = addRow("Лікоть замах",    px + 6, fy, PANEL_W - 12, slotH, -2.5f, 2.5f, 0.05f, () -> c.elbowWindup, v -> c.elbowWindup = v) + stepH;
            fy = addRow("Лікоть удар",     px + 6, fy, PANEL_W - 12, slotH, -2.5f, 2.5f, 0.05f, () -> c.elbowStrike, v -> c.elbowStrike = v) + stepH;
            addRow("Тіків удару",          px + 6, fy, PANEL_W - 12, slotH, 4.0f, 40.0f, 1.0f, () -> (float) c.punchAnimTicks, v -> c.punchAnimTicks = Math.max(4, Math.round(v)));
        }

        int btnW = (PANEL_W - 16) / 2;
        addRenderableWidget(ThemedDevButton.create(px + 6, bottomBtnY, btnW, 19, "Зберегти", b -> {
            GrabConfig.save();
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.literal("§aНалаштування захвату збережено!"), true);
            }
        }, false));
        addRenderableWidget(ThemedDevButton.create(px + 10 + btnW, bottomBtnY, btnW, 19, "Скинути", b -> {
            GrabConfig.resetDefaults();
            syncBoxes();
        }, false));

        syncBoxes();
    }

    private int addRow(String label, int x, int y, int totalW, int slotH, float min, float max, float step, FloatGetter getter, FloatSetter setter) {
        int labelW = 84;
        int btnW = 15;
        int gap = 2;
        int slotX = x + labelW;
        int slotW = totalW - labelW - (btnW * 2 + gap * 2);

        EditBox box = new EditBox(this.font, slotX + 3, y + Math.max(1, (slotH - 8) / 2), slotW - 6, Math.max(9, slotH - 1), Component.literal(label));
        box.setBordered(false);
        box.setMaxLength(10);
        box.setTextColor(0xFFFFEA8A);
        box.setTextColorUneditable(0xFF9E9886);
        box.setResponder(txt -> {
            if (syncing) return;
            try {
                float v = Float.parseFloat(txt.replace(',', '.'));
                if (Float.isFinite(v)) setter.set(v);
            } catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(box);

        int bx = slotX + slotW + gap;
        addRenderableWidget(ThemedDevButton.create(bx, y, btnW, slotH, "-", b -> {
            setter.set(getter.get() - step);
            syncBoxes();
        }, false));
        addRenderableWidget(ThemedDevButton.create(bx + btnW + gap, y, btnW, slotH, "+", b -> {
            setter.set(getter.get() + step);
            syncBoxes();
        }, false));

        rows.add(new SliderRow(label, x, slotX, y, slotW, slotH, x, y + slotH + 1, totalW, 3, min, max, box, getter, setter));
        return y;
    }

    private void syncBoxes() {
        syncing = true;
        for (SliderRow r : rows) {
            r.box().setValue(String.format(Locale.ROOT, "%.2f", r.getter().get()));
        }
        syncing = false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Keep background transparent on the left so you can literally see the live camera & grab in real time!
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        updateOrbitControls(partialTick);
        int px = this.width - PANEL_W - PAD;
        int panelH = this.height - TOP_Y - 8;
        int accent = InventoryThemeConfig.accent();

        g.fill(0, 0, this.width, TOP_BAR_H, InventoryThemeConfig.panelBottom());
        g.hLine(0, this.width, TOP_BAR_H, InventoryThemeConfig.border());
        String hint = "WASD: коло/зум · Q/E: висота";
        g.drawString(this.font, hint, this.width - this.font.width(hint) - PAD, 9, InventoryThemeConfig.textDim(), false);

        if (!collapsed) {
            String title = activeTab == 0 ? "Камера та таймери" : "Позиція рук / удару";
            ThemedDevButton.drawPanel(g, this.font, px, TOP_Y, PANEL_W, panelH, title);

            for (int i = 0; i < rows.size(); i++) {
                SliderRow r = rows.get(i);
                int ly = r.slotY() + Math.max(1, (r.slotH() - 8) / 2);
                g.drawString(this.font, r.label(), r.rowX(), ly, 0xFFF2EBD8, true);

                int outline = r.box().isFocused() ? accent : InventoryThemeConfig.slotBorder();
                g.fill(r.slotX(), r.slotY(), r.slotX() + r.slotW(), r.slotY() + r.slotH(), InventoryThemeConfig.slotBg());
                g.renderOutline(r.slotX(), r.slotY(), r.slotW(), r.slotH(), outline);

                g.fill(r.trackX(), r.trackY(), r.trackX() + r.trackW(), r.trackY() + r.trackH(), 0xFF0A0A0F);
                float t = Mth.clamp((r.getter().get() - r.min()) / Math.max(0.0001f, r.max() - r.min()), 0.0f, 1.0f);
                int fw = Math.round(t * r.trackW());
                g.fill(r.trackX(), r.trackY(), r.trackX() + fw, r.trackY() + r.trackH(), 0xCC000000 | (accent & 0x00FFFFFF));
                int kx = r.trackX() + Mth.clamp(Math.round(t * (r.trackW() - 4)), 0, Math.max(0, r.trackW() - 4));
                g.fill(kx, r.trackY() - 1, kx + 4, r.trackY() + r.trackH() + 1, (activeSlider == i) ? 0xFFFFFFFF : accent);
            }
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private void applySlider(int idx, double mouseX) {
        SliderRow r = rows.get(idx);
        float t = (float) Mth.clamp((mouseX - r.trackX()) / Math.max(1.0, r.trackW()), 0.0, 1.0);
        r.setter().set(r.min() + t * (r.max() - r.min()));
        syncBoxes();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (int i = 0; i < rows.size(); i++) {
                SliderRow r = rows.get(i);
                if (mouseX >= r.trackX() - 2 && mouseX <= r.trackX() + r.trackW() + 2 && mouseY >= r.trackY() - 2 && mouseY <= r.trackY() + r.trackH() + 2) {
                    activeSlider = i;
                    applySlider(i, mouseX);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (activeSlider >= 0) {
            applySlider(activeSlider, mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        activeSlider = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void updateOrbitControls(float partialTick) {
        if (this.minecraft == null || this.getFocused() instanceof EditBox) {
            return;
        }
        long win = this.minecraft.getWindow().getWindow();
        boolean a = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_A) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        boolean d = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_D) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        boolean w = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_W) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        boolean s = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_S) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        boolean q = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_Q) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        boolean e = org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_E) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        long now = System.nanoTime();
        double dt = (lastOrbitNano == 0L) ? 0.016 : Math.min(0.1, (now - lastOrbitNano) / 1_000_000_000.0);
        lastOrbitNano = now;
        if (!a && !d && !w && !s && !q && !e) {
            return;
        }
        GrabConfig c = GrabConfig.get();
        double r = Math.max(0.6, Math.hypot(c.backShift, c.sideOffset));
        double angle = Math.atan2(c.sideOffset, c.backShift);
        if (a) angle -= dt * 1.9;
        if (d) angle += dt * 1.9;
        if (w) r = Math.max(0.8, r - dt * 2.2);
        if (s) r = Math.min(5.5, r + dt * 2.2);
        c.backShift = (float) (Math.cos(angle) * r);
        c.sideOffset = (float) (Math.sin(angle) * r);
        if (q) c.camHeightOffset = Mth.clamp(c.camHeightOffset - (float) (dt * 1.6), -1.5f, 2.5f);
        if (e) c.camHeightOffset = Mth.clamp(c.camHeightOffset + (float) (dt * 1.6), -1.5f, 2.5f);
        if (activeTab == 0) {
            syncBoxes();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
