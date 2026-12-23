package com.swampwanderer.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Inventory-themed Dev Animation Editor with a Blender-style Dope Sheet timeline:
 * - Uses InventoryThemeConfig & ThemedDevButton.drawPanel to match the Inventory UI 100%.
 * - Auto-populates real keyframe timestamps from Epic Fight's AnimationClip.
 * - Multi-channel Blender Dope Sheet (Summary / Weapon / Bones) with draggable diamonds & frame playhead badge.
 * - Blender hotkeys: I (insert), X/Delete (remove), Space (play/pause), Left/Right (±1 frame @ 30fps).
 * - Clear "Скинути все" reset button right in the top bar + zero overlapping controls at any GUI scale.
 */
public class AnimationEditorScreen extends Screen {
    private enum InspectorTab {
        WEAPON("Зброя"),
        ARMS("Руки"),
        BODY("Тіло");

        final String label;
        InspectorTab(String label) { this.label = label; }
    }

    @FunctionalInterface private interface FloatGetter { float get(); }
    @FunctionalInterface private interface FloatSetter { void set(float v); }

    private record SliderRow(
        String label,
        int rowX, int rowY, int rowW,
        int slotX, int slotY, int slotW, int slotH,
        int trackX, int trackY, int trackW, int trackH,
        float min, float max,
        EditBox box,
        FloatGetter getter,
        FloatSetter setter
    ) {}

    private static final int PAD = 6;
    private static final int TOP_BAR_H = 24;
    private static final int TOP_Y = 28;
    private static final int LEFT_W = 138;
    private static final int RIGHT_W = 200;
    private static final int TIMELINE_H = 78;
    private static final int CHANNEL_LABEL_W = 48;
    private static final float FPS = 30.0f;
    private static final float[] SPEEDS = {0.25f, 0.5f, 1.0f, 1.5f};

    private List<AnimationEditorRuntime.WeaponCategory> catalog = new ArrayList<>();
    private final List<SliderRow> sliders = new ArrayList<>();

    private int selectedCatIdx = 0;
    private int selectedAnimIdx = 0;
    private int animScroll = 0;
    private int sliderScroll = 0;
    private int selectedKeyframeIdx = 0;
    private InspectorTab inspectorTab = InspectorTab.WEAPON;
    private boolean hideUi = false;
    private boolean syncingBoxes = false;

    // Interactive state
    private int activeSliderIdx = -1;
    private boolean scrubbingTimeline = false;
    private int draggingKeyframeIdx = -1;
    private boolean orbitingCamera = false;
    private double lastMouseX = 0.0;
    private double lastMouseY = 0.0;
    private long lastTrackClickMs = 0L;

    // Blender Dope Sheet geometry
    private int tlX, tlY, tlW, tlH;
    private int dopeX, dopeY, dopeW, dopeH;
    private int rulerY, rowSumY, rowWeapY, rowBoneY;
    private int rightPanelX, rightPanelBottom;

    private CameraType prevCameraType = null;
    private String statusMsg = "";
    private long statusUntilMs = 0L;

    public AnimationEditorScreen() {
        super(Component.literal("Редактор анімацій"));
        this.catalog = AnimationEditorRuntime.buildCatalog();
    }

    private AnimationEditorRuntime.WeaponCategory currentCategory() {
        if (catalog.isEmpty()) return null;
        selectedCatIdx = Mth.clamp(selectedCatIdx, 0, catalog.size() - 1);
        return catalog.get(selectedCatIdx);
    }

    private AnimationEditorRuntime.AnimEntry currentEntry() {
        var cat = currentCategory();
        if (cat == null || cat.animations().isEmpty()) return null;
        selectedAnimIdx = Mth.clamp(selectedAnimIdx, 0, cat.animations().size() - 1);
        return cat.animations().get(selectedAnimIdx);
    }

    private AnimationEditorConfig.AnimTrack currentTrack() {
        var entry = currentEntry();
        if (entry == null) return null;
        if ("imported".equals(entry.weaponId())) {
            var existing = AnimationEditorConfig.get().getTrackIfPresent(entry.id());
            if (existing == null) {
                existing = AnimationEditorConfig.loadImportedTrack(entry.label());
                AnimationEditorConfig.get().tracks.put(entry.id(), existing);
            }
            return existing;
        }
        float defaultDur = AnimationEditorRuntime.queryEpicFightDuration(entry);
        var tr = AnimationEditorConfig.get().getOrCreateTrack(entry.id(), defaultDur);
        if (tr.keyframes.isEmpty()) {
            // Auto-populate Blender Dope Sheet with the REAL keyframe timestamps from Epic Fight!
            for (float t : AnimationEditorRuntime.extractSourceKeyframeTimes(entry)) {
                tr.keyframes.add(new AnimationEditorConfig.Keyframe(t));
            }
            tr.sortKeyframes();
        }
        return tr;
    }

    private AnimationEditorConfig.Keyframe ensureSelectedKeyframe() {
        var track = currentTrack();
        if (track == null) return null;
        if (track.keyframes.isEmpty()) {
            track.keyframes.add(new AnimationEditorConfig.Keyframe(0.0f));
        }
        track.sortKeyframes();
        selectedKeyframeIdx = Mth.clamp(selectedKeyframeIdx, 0, track.keyframes.size() - 1);
        return track.keyframes.get(selectedKeyframeIdx);
    }

    private void showStatus(String msg) {
        this.statusMsg = msg;
        this.statusUntilMs = System.currentTimeMillis() + 3000L;
    }

    @Override
    protected void init() {
        if (minecraft != null && prevCameraType == null) {
            prevCameraType = minecraft.options.getCameraType();
            if (prevCameraType == CameraType.FIRST_PERSON) {
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
        }
        var entry = currentEntry();
        if (entry != null && (!AnimationEditorRuntime.isEditorOpen() || AnimationEditorRuntime.getActiveEntry() != entry)) {
            AnimationEditorRuntime.startEditor(entry);
        }
        rebuildUi();
    }

    private void rebuildUi() {
        this.clearWidgets();
        this.sliders.clear();

        // Top tab bar (compact, fits cleanly at any GUI scale, matches Inventory UI!)
        int tabX = PAD;
        int tabH = 18;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 76, tabH, "Конфіг", b -> {
            restoreCamera();
            AnimationEditorRuntime.stopEditor();
            if (minecraft != null) minecraft.setScreen(new SwampDevConfigScreen());
        }, false));
        tabX += 79;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 78, tabH, "Позиції", b -> {
            restoreCamera();
            AnimationEditorRuntime.stopEditor();
            if (minecraft != null) minecraft.setScreen(new WeaponPositionDevScreen());
        }, false));
        tabX += 81;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 82, tabH, "Анімації", b -> {}, true));
        tabX += 85;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 84, tabH, "Скинути все", b -> {
            AnimationEditorRuntime.resetAllTracks();
            selectedKeyframeIdx = 0;
            showStatus("Усі правки анімацій скинуто!");
            rebuildUi();
        }, false));
        tabX += 87;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 66, tabH, hideUi ? "Показ UI" : "Схов. UI", b -> {
            hideUi = !hideUi;
            rebuildUi();
        }, hideUi));
        tabX += 69;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 56, tabH, "Закрити", b -> this.onClose(), false));

        if (hideUi) {
            return;
        }

        // Bottom Blender Dope Sheet Timeline geometry
        tlX = PAD;
        tlW = this.width - PAD * 2;
        tlH = TIMELINE_H;
        tlY = this.height - tlH - PAD;
        dopeX = tlX + CHANNEL_LABEL_W + 6;
        dopeY = tlY + 25;
        dopeW = Math.max(80, tlW - CHANNEL_LABEL_W - 14);
        dopeH = tlH - 30;
        rulerY = dopeY;
        rowSumY = dopeY + 14;
        rowWeapY = dopeY + 26;
        rowBoneY = dopeY + 38;

        int panelBottom = tlY - 5;
        rightPanelX = this.width - RIGHT_W - PAD;
        rightPanelBottom = panelBottom;

        // === LEFT PANEL: Compact Weapon Cycle + Scrollable Animation List ===
        int lx = PAD;
        int ly = TOP_Y + 18;
        var cat = currentCategory();
        addRenderableWidget(ThemedDevButton.create(lx + 4, ly, 16, 16, "<", b -> {
            selectedCatIdx = (selectedCatIdx - 1 + catalog.size()) % catalog.size();
            selectedAnimIdx = 0;
            animScroll = 0;
            selectedKeyframeIdx = 0;
            var e = currentEntry();
            if (e != null) AnimationEditorRuntime.selectAnimation(e);
            rebuildUi();
        }, false));
        addRenderableWidget(ThemedDevButton.create(lx + LEFT_W - 20, ly, 16, 16, ">", b -> {
            selectedCatIdx = (selectedCatIdx + 1) % catalog.size();
            selectedAnimIdx = 0;
            animScroll = 0;
            selectedKeyframeIdx = 0;
            var e = currentEntry();
            if (e != null) AnimationEditorRuntime.selectAnimation(e);
            rebuildUi();
        }, false));
        ly += 21;

        if (cat != null) {
            if ("imported".equals(cat.id())) {
                addRenderableWidget(ThemedDevButton.create(lx + 4, ly, LEFT_W - 8, 15, "Оновити JSON", b -> {
                    catalog = AnimationEditorRuntime.buildCatalog();
                    showStatus("Оновлено папку JSON");
                    rebuildUi();
                }, false));
                ly += 18;
            }
            int availH = Math.max(18, panelBottom - ly - 4);
            int rowStep = 17;
            int maxRows = Math.max(1, availH / rowStep);
            int totalAnims = cat.animations().size();
            animScroll = Mth.clamp(animScroll, 0, Math.max(0, totalAnims - maxRows));
            for (int r = 0; r < maxRows && (animScroll + r) < totalAnims; r++) {
                final int aIdx = animScroll + r;
                var ae = cat.animations().get(aIdx);
                boolean sel = (aIdx == selectedAnimIdx);
                var tr = AnimationEditorConfig.get().getTrackIfPresent(ae.id());
                boolean hasEdits = false;
                if (tr != null) {
                    for (var k : tr.keyframes) {
                        if (k.hasWeaponOffset() || k.hasBoneOffset()) { hasEdits = true; break; }
                    }
                }
                String prefix = (sel ? "▸ " : "") + (hasEdits ? "◆ " : "");
                addRenderableWidget(ThemedDevButton.create(lx + 4, ly + r * rowStep, LEFT_W - 8, 15,
                    prefix + ae.label(), b -> {
                        selectedAnimIdx = aIdx;
                        selectedKeyframeIdx = 0;
                        sliderScroll = 0;
                        AnimationEditorRuntime.selectAnimation(ae);
                        rebuildUi();
                    }, sel));
            }
        }

        // === RIGHT PANEL: Inspector (Zero overlap guaranteed via scrolling!) ===
        int rx = rightPanelX;
        int ry = TOP_Y + 18;
        int thirdW = (RIGHT_W - 12) / 3;

        int stX = rx + 4;
        for (InspectorTab tab : InspectorTab.values()) {
            addRenderableWidget(ThemedDevButton.create(stX, ry, thirdW - 2, 15, tab.label, b -> {
                inspectorTab = tab;
                sliderScroll = 0;
                rebuildUi();
            }, inspectorTab == tab));
            stX += thirdW;
        }
        ry += 18;

        // Keyframe actions: [+ Точка] [- Точка] [Скинути]
        addRenderableWidget(ThemedDevButton.create(rx + 4, ry, thirdW - 2, 15, "+ (I)", b -> addKeyframeAtPlayhead(), false));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + thirdW, ry, thirdW - 2, 15, "- (X)", b -> deleteSelectedKeyframe(), false));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + thirdW * 2, ry, thirdW - 2, 15, "Скинути", b -> {
            AnimationEditorRuntime.resetCurrentTrack();
            selectedKeyframeIdx = 0;
            showStatus("Анімацію скинуто!");
            rebuildUi();
        }, false));
        ry += 19;

        int btnY = panelBottom - 20;
        int sliderAreaMaxY = btnY - 4;

        AnimationEditorConfig.Keyframe kf = ensureSelectedKeyframe();
        if (kf != null) {
            record Spec(String lbl, float min, float max, FloatGetter g, FloatSetter s) {}
            List<Spec> specs = new ArrayList<>();
            if (inspectorTab == InspectorTab.WEAPON) {
                specs.add(new Spec("Поз X", -1.5f, 1.5f, () -> kf.wPosX, v -> kf.wPosX = v));
                specs.add(new Spec("Поз Y", -1.5f, 1.5f, () -> kf.wPosY, v -> kf.wPosY = v));
                specs.add(new Spec("Поз Z", -1.5f, 1.5f, () -> kf.wPosZ, v -> kf.wPosZ = v));
                specs.add(new Spec("Пов X°", -180f, 180f, () -> kf.wRotX, v -> kf.wRotX = v));
                specs.add(new Spec("Пов Y°", -180f, 180f, () -> kf.wRotY, v -> kf.wRotY = v));
                specs.add(new Spec("Пов Z°", -180f, 180f, () -> kf.wRotZ, v -> kf.wRotZ = v));
                specs.add(new Spec("Масшт.", 0.2f, 2.5f, () -> kf.wScale, v -> kf.wScale = v));
            } else if (inspectorTab == InspectorTab.ARMS) {
                specs.add(new Spec("П.Рук X", -180f, 180f, () -> kf.armRX, v -> kf.armRX = v));
                specs.add(new Spec("П.Рук Y", -180f, 180f, () -> kf.armRY, v -> kf.armRY = v));
                specs.add(new Spec("П.Рук Z", -180f, 180f, () -> kf.armRZ, v -> kf.armRZ = v));
                specs.add(new Spec("П.Лік.", -150f, 150f, () -> kf.elbowR, v -> kf.elbowR = v));
                specs.add(new Spec("Л.Рук X", -180f, 180f, () -> kf.armLX, v -> kf.armLX = v));
                specs.add(new Spec("Л.Рук Y", -180f, 180f, () -> kf.armLY, v -> kf.armLY = v));
                specs.add(new Spec("Л.Рук Z", -180f, 180f, () -> kf.armLZ, v -> kf.armLZ = v));
                specs.add(new Spec("Л.Лік.", -150f, 150f, () -> kf.elbowL, v -> kf.elbowL = v));
            } else {
                specs.add(new Spec("Торс X°", -90f, 90f, () -> kf.chestX, v -> kf.chestX = v));
                specs.add(new Spec("Торс Y°", -120f, 120f, () -> kf.chestY, v -> kf.chestY = v));
                specs.add(new Spec("Торс Z°", -90f, 90f, () -> kf.chestZ, v -> kf.chestZ = v));
                specs.add(new Spec("Гол. X°", -80f, 80f, () -> kf.headX, v -> kf.headX = v));
                specs.add(new Spec("Гол. Y°", -90f, 90f, () -> kf.headY, v -> kf.headY = v));
            }
            int rowH = 17;
            int maxVisible = Math.max(1, (sliderAreaMaxY - ry) / rowH);
            sliderScroll = Mth.clamp(sliderScroll, 0, Math.max(0, specs.size() - maxVisible));
            for (int i = 0; i < maxVisible && (sliderScroll + i) < specs.size(); i++) {
                Spec sp = specs.get(sliderScroll + i);
                addSlider(rx, ry + i * rowH, sp.lbl(), sp.min(), sp.max(), sp.g(), sp.s());
            }
        }

        // Bottom of right panel: [Зберегти] [Експорт] (never overlaps sliders!)
        int halfW = (RIGHT_W - 10) / 2;
        addRenderableWidget(ThemedDevButton.create(rx + 4, btnY, halfW - 1, 16, "Зберегти", b -> {
            AnimationEditorConfig.save();
            showStatus("Збережено!");
        }, true));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + halfW + 2, btnY, halfW - 1, 16, "Експорт JSON", b -> {
            var e = currentEntry();
            var tr = currentTrack();
            if (e != null && tr != null) {
                try {
                    var out = AnimationEditorConfig.exportTrack(e.id(), tr);
                    showStatus("Експорт: " + out.getFileName());
                } catch (Exception ex) {
                    showStatus("Помилка експорту!");
                }
            }
        }, false));

        // === BOTTOM BLENDER TIMELINE TRANSPORT BAR ===
        int tx = tlX + 6;
        int ty = tlY + 5;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 20, 16, "⏮", b -> {
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(0.0f);
        }, false));
        tx += 22;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 20, 16, "◀", b -> jumpKeyframe(-1), false));
        tx += 22;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 26, 16, AnimationEditorRuntime.isPlaying() ? "⏸" : "▶", b -> {
            AnimationEditorRuntime.setPlaying(!AnimationEditorRuntime.isPlaying());
            rebuildUi();
        }, AnimationEditorRuntime.isPlaying()));
        tx += 28;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 20, 16, "▶|", b -> jumpKeyframe(1), false));
        tx += 23;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 38, 16, AnimationEditorRuntime.isLooping() ? "Loop ✓" : "Loop", b -> {
            AnimationEditorRuntime.setLooping(!AnimationEditorRuntime.isLooping());
            rebuildUi();
        }, AnimationEditorRuntime.isLooping()));
        tx += 41;
        String spdLabel = String.format(Locale.ROOT, "%.2fx", AnimationEditorRuntime.getPlaybackSpeed());
        addRenderableWidget(ThemedDevButton.create(tx, ty, 36, 16, spdLabel, b -> {
            float cur = AnimationEditorRuntime.getPlaybackSpeed();
            int next = 0;
            for (int i = 0; i < SPEEDS.length; i++) {
                if (Math.abs(SPEEDS[i] - cur) < 0.05f) {
                    next = (i + 1) % SPEEDS.length;
                    break;
                }
            }
            AnimationEditorRuntime.setPlaybackSpeed(SPEEDS[next]);
            rebuildUi();
        }, false));

        syncSliderBoxes();
    }

    private void addSlider(int panelX, int y, String label, float min, float max, FloatGetter getter, FloatSetter setter) {
        int rowX = panelX + 6;
        int rowW = RIGHT_W - 12;
        int slotW = 38;
        int slotH = 13;
        int slotX = rowX + rowW - slotW;
        int trackX = rowX + 46;
        int trackW = rowW - 46 - slotW - 4;
        int trackY = y + 3;
        int trackH = 8;

        EditBox box = new EditBox(this.font, slotX + 3, y + 3, slotW - 6, 10, Component.literal(label));
        box.setBordered(false);
        box.setMaxLength(9);
        box.setTextColor(0xFFFFEA8A);
        box.setTextColorUneditable(0xFF9E9886);
        box.setResponder(text -> {
            if (syncingBoxes) return;
            try {
                float val = Float.parseFloat(text.replace(',', '.').trim());
                if (Float.isFinite(val)) setter.set(Mth.clamp(val, min, max));
            } catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(box);
        sliders.add(new SliderRow(label, rowX, y, rowW, slotX, y + 1, slotW, slotH, trackX, trackY, trackW, trackH, min, max, box, getter, setter));
    }

    private void syncSliderBoxes() {
        syncingBoxes = true;
        for (SliderRow s : sliders) {
            s.box().setValue(String.format(Locale.ROOT, "%.2f", s.getter().get()));
        }
        syncingBoxes = false;
    }

    private void addKeyframeAtPlayhead() {
        var tr = currentTrack();
        if (tr == null) return;
        float t = AnimationEditorRuntime.getPlayheadSec();
        var sampled = tr.sample(t);
        AnimationEditorConfig.Keyframe nk = sampled != null ? sampled.copy(t) : new AnimationEditorConfig.Keyframe(t);
        tr.keyframes.add(nk);
        tr.sortKeyframes();
        selectedKeyframeIdx = tr.keyframes.indexOf(nk);
        showStatus(String.format(Locale.ROOT, "+ Точка (Кадр %d)", Math.round(t * FPS)));
        rebuildUi();
    }

    private void deleteSelectedKeyframe() {
        var tr = currentTrack();
        if (tr == null || tr.keyframes.size() <= 1) {
            showStatus("Має лишитись хоча б 1 точка");
            return;
        }
        tr.keyframes.remove(Mth.clamp(selectedKeyframeIdx, 0, tr.keyframes.size() - 1));
        selectedKeyframeIdx = Mth.clamp(selectedKeyframeIdx, 0, tr.keyframes.size() - 1);
        showStatus("Точку видалено");
        rebuildUi();
    }

    private void jumpKeyframe(int dir) {
        var tr = currentTrack();
        if (tr == null || tr.keyframes.isEmpty()) return;
        tr.sortKeyframes();
        selectedKeyframeIdx = Mth.clamp(selectedKeyframeIdx + dir, 0, tr.keyframes.size() - 1);
        AnimationEditorRuntime.setPlaying(false);
        AnimationEditorRuntime.scrubTo(tr.keyframes.get(selectedKeyframeIdx).time);
        rebuildUi();
    }

    private void restoreCamera() {
        if (minecraft != null && prevCameraType != null) {
            minecraft.options.setCameraType(prevCameraType);
            prevCameraType = null;
        }
    }

    @Override
    public void onClose() {
        AnimationEditorConfig.save();
        restoreCamera();
        AnimationEditorRuntime.stopEditor();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Transparent center viewport so the live 3D player character stays completely visible
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int border = InventoryThemeConfig.border();
        int accent = InventoryThemeConfig.accent();
        int panelBot = InventoryThemeConfig.panelBottom();
        int textDim = InventoryThemeConfig.textDim();

        // Top bar in Inventory theme
        g.fill(0, 0, this.width, TOP_BAR_H, panelBot);
        g.hLine(0, this.width, TOP_BAR_H, border);

        if (!hideUi) {
            int panelH = (tlY - 5) - TOP_Y;
            var cat = currentCategory();

            // Left panel (Inventory UI style)
            ThemedDevButton.drawPanel(g, this.font, PAD, TOP_Y, LEFT_W, panelH, "Зброя / Анімації");
            if (cat != null) {
                String wName = cat.label();
                int cx = PAD + LEFT_W / 2;
                g.drawCenteredString(this.font, wName, cx, TOP_Y + 22, 0xFFFFEA8A);
            }

            // Right panel (Inventory UI style)
            var tr = currentTrack();
            int kfCount = tr != null ? tr.keyframes.size() : 0;
            String rightTitle = String.format(Locale.ROOT, "Точка %d/%d", Math.min(selectedKeyframeIdx + 1, kfCount), kfCount);
            ThemedDevButton.drawPanel(g, this.font, rightPanelX, TOP_Y, RIGHT_W, panelH, rightTitle);

            // Render Inventory-themed sliders + recessed numeric boxes
            for (int i = 0; i < sliders.size(); i++) {
                SliderRow s = sliders.get(i);
                g.drawString(this.font, s.label(), s.rowX(), s.rowY() + 3, 0xFFE6DFCC, false);

                // Recessed Inventory numeric box
                g.fill(s.slotX(), s.slotY(), s.slotX() + s.slotW(), s.slotY() + s.slotH(), 0xEE12100E);
                g.renderOutline(s.slotX(), s.slotY(), s.slotW(), s.slotH(), border);

                // Warm gold/amber slider bar
                g.fill(s.trackX(), s.trackY() + 2, s.trackX() + s.trackW(), s.trackY() + 6, 0xFF1A1714);
                g.renderOutline(s.trackX(), s.trackY() + 1, s.trackW(), 6, border);
                float val = s.getter().get();
                float norm = Mth.clamp((val - s.min()) / Math.max(1e-4f, s.max() - s.min()), 0.0f, 1.0f);
                int fillW = Math.round(norm * s.trackW());
                g.fill(s.trackX(), s.trackY() + 2, s.trackX() + fillW, s.trackY() + 6, accent);
                int kx = s.trackX() + fillW;
                g.fill(kx - 2, s.trackY(), kx + 2, s.trackY() + s.trackH(), i == activeSliderIdx ? 0xFFFFF3B0 : 0xFFE6DFCC);
            }

            // === BOTTOM BLENDER-STYLE DOPE SHEET TIMELINE (Inventory Theme) ===
            g.fill(tlX, tlY, tlX + tlW, tlY + tlH, 0xEE151311);
            g.renderOutline(tlX, tlY, tlW, tlH, border);
            g.hLine(tlX + 1, tlX + tlW - 2, tlY + 23, border);

            float dur = AnimationEditorRuntime.getActiveDuration();
            float curT = AnimationEditorRuntime.getPlayheadSec();
            int curFrame = Math.round(curT * FPS);
            int maxFrame = Math.max(1, Math.round(dur * FPS));

            // Right-aligned single clean status / frame readout (NO overlap!)
            String rightInfo = (System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty())
                ? statusMsg
                : String.format(Locale.ROOT, "Кадр %d/%d  (%.2f/%.2fс)", curFrame, maxFrame, curT, dur);
            int infoColor = (System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty()) ? 0xFF8BE08A : 0xFFFFEA8A;
            g.drawString(this.font, rightInfo, tlX + tlW - this.font.width(rightInfo) - 8, tlY + 9, infoColor, false);

            // Blender Dope Sheet channel sidebar
            g.fill(tlX + 2, dopeY, tlX + CHANNEL_LABEL_W + 4, tlY + tlH - 2, 0xEE1C1916);
            g.vLine(tlX + CHANNEL_LABEL_W + 4, dopeY, tlY + tlH - 2, border);
            g.drawString(this.font, "Кадри", tlX + 6, rulerY + 3, textDim, false);
            g.drawString(this.font, "Усі", tlX + 6, rowSumY + 2, 0xFFFFEA8A, false);
            g.drawString(this.font, "Зброя", tlX + 6, rowWeapY + 2, 0xFFD8D0BE, false);
            g.drawString(this.font, "Кістки", tlX + 6, rowBoneY + 2, 0xFFD8D0BE, false);

            // Blender Dope Sheet track rows background (alternating dark rows)
            g.fill(dopeX, rulerY, dopeX + dopeW, rulerY + 13, 0xFF1F1C18);
            g.fill(dopeX, rowSumY, dopeX + dopeW, rowSumY + 11, 0xFF1A1815);
            g.fill(dopeX, rowWeapY, dopeX + dopeW, rowWeapY + 11, 0xFF151311);
            g.fill(dopeX, rowBoneY, dopeX + dopeW, rowBoneY + 11, 0xFF1A1815);

            // Horizontal row dividers
            g.hLine(tlX + 2, tlX + tlW - 3, rowSumY - 1, 0xFF3A342B);
            g.hLine(tlX + 2, tlX + tlW - 3, rowWeapY - 1, 0xFF2B2620);
            g.hLine(tlX + 2, tlX + tlW - 3, rowBoneY - 1, 0xFF2B2620);

            // Vertical frame gridlines + frame numbers on ruler (Blender style!)
            int frameStep = Math.max(1, maxFrame / 10);
            for (int f = 0; f <= maxFrame; f++) {
                float frac = f / (float) maxFrame;
                int x = dopeX + Math.round(frac * dopeW);
                boolean major = (f % frameStep == 0 || f == maxFrame);
                g.vLine(x, rowSumY, tlY + tlH - 3, major ? 0xFF2F2A24 : 0xFF201D19);
                if (major) {
                    g.vLine(x, rulerY + 8, rulerY + 13, border);
                    String flbl = String.valueOf(f);
                    int lx = Mth.clamp(x - this.font.width(flbl) / 2, dopeX + 1, dopeX + dopeW - this.font.width(flbl) - 1);
                    g.drawString(this.font, flbl, lx, rulerY + 2, textDim, false);
                }
            }

            // Keyframe diamonds ◆ across all 3 Blender Dope Sheet channels
            if (tr != null) {
                for (int i = 0; i < tr.keyframes.size(); i++) {
                    AnimationEditorConfig.Keyframe kf = tr.keyframes.get(i);
                    float frac = Mth.clamp(kf.time / Math.max(0.05f, dur), 0.0f, 1.0f);
                    int dx = dopeX + Math.round(frac * dopeW);
                    boolean sel = (i == selectedKeyframeIdx);

                    // Summary diamond (always shown)
                    drawDiamond(g, dx, rowSumY + 5, sel ? 4 : 3, sel ? 0xFFFFD166 : 0xFFD8D0BE);
                    // Weapon channel diamond (gold if edited, dim if untouched)
                    drawDiamond(g, dx, rowWeapY + 5, 3, kf.hasWeaponOffset() ? (sel ? 0xFFFFE57F : accent) : 0xFF4A4338);
                    // Bones channel diamond (gold if edited, dim if untouched)
                    drawDiamond(g, dx, rowBoneY + 5, 3, kf.hasBoneOffset() ? (sel ? 0xFFFFE57F : accent) : 0xFF4A4338);
                }
            }

            // Blender Playhead needle + top frame badge [ 4 ]
            float playFrac = Mth.clamp(curT / Math.max(0.05f, dur), 0.0f, 1.0f);
            int px = dopeX + Math.round(playFrac * dopeW);
            g.vLine(px, rulerY, tlY + tlH - 3, accent);
            g.vLine(px + 1, rulerY, tlY + tlH - 3, accent);
            String badge = String.valueOf(curFrame);
            int bw = Math.max(14, this.font.width(badge) + 6);
            int bx = Mth.clamp(px - bw / 2, dopeX, dopeX + dopeW - bw);
            g.fill(bx, rulerY, bx + bw, rulerY + 12, accent);
            g.drawCenteredString(this.font, badge, bx + bw / 2, rulerY + 2, 0xFF14110E);
        }

        super.render(g, mouseX, mouseY, partialTick);
    }

    private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int row = -r; row <= r; row++) {
            int span = r - Math.abs(row);
            g.fill(cx - span, cy + row, cx + span + 1, cy + row + 1, color);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            orbitingCamera = true;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }
        if (hideUi || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }

        // Check slider clicks
        for (int i = 0; i < sliders.size(); i++) {
            SliderRow s = sliders.get(i);
            if (mouseX >= s.trackX() - 4 && mouseX <= s.trackX() + s.trackW() + 4
                    && mouseY >= s.trackY() - 2 && mouseY <= s.trackY() + s.trackH() + 2) {
                activeSliderIdx = i;
                updateSliderFromMouse(s, mouseX);
                return true;
            }
        }

        // Check Blender Dope Sheet clicks (ruler = scrub, channel rows = select/drag keyframe or double-click insert)
        if (mouseX >= dopeX - 6 && mouseX <= dopeX + dopeW + 6
                && mouseY >= dopeY - 2 && mouseY <= dopeY + dopeH + 2) {
            float dur = AnimationEditorRuntime.getActiveDuration();
            var tr = currentTrack();
            if (mouseY >= rowSumY - 2 && tr != null) {
                for (int i = 0; i < tr.keyframes.size(); i++) {
                    float frac = Mth.clamp(tr.keyframes.get(i).time / Math.max(0.05f, dur), 0.0f, 1.0f);
                    int dx = dopeX + Math.round(frac * dopeW);
                    if (Math.abs(mouseX - dx) <= 6) {
                        selectedKeyframeIdx = i;
                        draggingKeyframeIdx = i;
                        AnimationEditorRuntime.setPlaying(false);
                        AnimationEditorRuntime.scrubTo(tr.keyframes.get(i).time);
                        syncSliderBoxes();
                        return true;
                    }
                }
            }
            long now = System.currentTimeMillis();
            scrubFromMouse(mouseX);
            if (now - lastTrackClickMs < 300L) {
                addKeyframeAtPlayhead();
                lastTrackClickMs = 0L;
            } else {
                lastTrackClickMs = now;
                scrubbingTimeline = true;
            }
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (orbitingCamera && minecraft != null && minecraft.player != null) {
            double dx = mouseX - lastMouseX;
            double dy = mouseY - lastMouseY;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            minecraft.player.setYRot(minecraft.player.getYRot() + (float) (dx * 0.45));
            minecraft.player.setXRot(Mth.clamp(minecraft.player.getXRot() + (float) (dy * 0.35), -80.0f, 80.0f));
            return true;
        }
        if (activeSliderIdx >= 0 && activeSliderIdx < sliders.size()) {
            updateSliderFromMouse(sliders.get(activeSliderIdx), mouseX);
            return true;
        }
        if (draggingKeyframeIdx >= 0) {
            var tr = currentTrack();
            if (tr != null && draggingKeyframeIdx < tr.keyframes.size()) {
                float dur = AnimationEditorRuntime.getActiveDuration();
                float frac = Mth.clamp((float) ((mouseX - dopeX) / Math.max(1, dopeW)), 0.0f, 1.0f);
                float newTime = frac * dur;
                AnimationEditorConfig.Keyframe dragged = tr.keyframes.get(draggingKeyframeIdx);
                dragged.time = newTime;
                tr.sortKeyframes();
                selectedKeyframeIdx = tr.keyframes.indexOf(dragged);
                draggingKeyframeIdx = selectedKeyframeIdx;
                AnimationEditorRuntime.scrubTo(newTime);
            }
            return true;
        }
        if (scrubbingTimeline) {
            scrubFromMouse(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        activeSliderIdx = -1;
        scrubbingTimeline = false;
        draggingKeyframeIdx = -1;
        orbitingCamera = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (hideUi) return false;
        if (mouseX >= PAD && mouseX <= PAD + LEFT_W && mouseY >= TOP_Y && mouseY < tlY) {
            animScroll -= (int) Math.signum(scrollY);
            rebuildUi();
            return true;
        }
        if (mouseX >= rightPanelX && mouseX <= rightPanelX + RIGHT_W && mouseY >= TOP_Y && mouseY < tlY) {
            sliderScroll -= (int) Math.signum(scrollY);
            rebuildUi();
            return true;
        }
        if (mouseY >= tlY) {
            // Scroll over timeline steps ±1 frame like Blender!
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() + (float) (Math.signum(scrollY) / FPS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean typing = (this.getFocused() instanceof EditBox);
        if (!typing) {
            if (keyCode == GLFW.GLFW_KEY_SPACE) {
                AnimationEditorRuntime.setPlaying(!AnimationEditorRuntime.isPlaying());
                rebuildUi();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_I) {
                addKeyframeAtPlayhead();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_X || keyCode == GLFW.GLFW_KEY_DELETE) {
                deleteSelectedKeyframe();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT) {
                AnimationEditorRuntime.setPlaying(false);
                AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() - (1.0f / FPS));
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT) {
                AnimationEditorRuntime.setPlaying(false);
                AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() + (1.0f / FPS));
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void updateSliderFromMouse(SliderRow s, double mouseX) {
        float frac = Mth.clamp((float) ((mouseX - s.trackX()) / Math.max(1, s.trackW())), 0.0f, 1.0f);
        float val = Mth.lerp(frac, s.min(), s.max());
        s.setter().set(val);
        syncingBoxes = true;
        s.box().setValue(String.format(Locale.ROOT, "%.2f", val));
        syncingBoxes = false;
    }

    private void scrubFromMouse(double mouseX) {
        float dur = AnimationEditorRuntime.getActiveDuration();
        float frac = Mth.clamp((float) ((mouseX - dopeX) / Math.max(1, dopeW)), 0.0f, 1.0f);
        AnimationEditorRuntime.setPlaying(false);
        AnimationEditorRuntime.scrubTo(frac * dur);
    }
}
