package com.swampwanderer.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.events.engine.RenderEngine;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

/**
 * True Blender-style 3D Animation Studio inside Minecraft:
 * - Fixes GL state / shader color leaks after 3D entity rendering so Timeline, Gizmos & Sliders are 100% vivid.
 * - Authentic Blender Octahedral Bones (clickable body & joints, orange selection, hover highlight).
 * - Authentic thick bright Blender 3D Gizmos: Move (RGB arrows), Rotate (RGB rings), Scale (RGB cube-bars),
 *   plus Blender modal hotkeys (G/R/S + X/Y/Z axis lock + Shift precision + Ctrl snap + LMB confirm / RMB cancel).
 * - Blender Outliner folder/animation tree (compact rows with folder & animation icons, NOT bulky menu buttons).
 * - Bright, crisp Blender Dope Sheet Timeline (blue playhead + frame badge, vivid orange/yellow diamonds ◆).
 * - Blender-style RGB axis-coded sliders + numeric inputs for all 20 Epic Fight BIPED joints & Weapon R/L.
 */
public class AnimationEditorScreen extends Screen {
    private enum ToolMode { SELECT, MOVE, ROTATE, SCALE }
    private enum AxisLock { NONE, X, Y, Z }
    private enum RightMode { TRANSFORM, ORIGIN, BONES }
    private enum EditMode { OBJECT, POSE }
    private enum GizmoSpace { ORIGIN, GLOBAL }

    private record SelectableOutline2D(
        String targetKey,
        String displayName,
        Vector3f center3D,
        List<float[]> hull2D,
        float minX2D, float minY2D, float maxX2D, float maxY2D,
        float area2D
    ) {}

    @FunctionalInterface private interface FloatGetter { float get(); }
    @FunctionalInterface private interface FloatSetter { void set(float v); }

    private record SliderRow(
        String label,
        int axisColor, // 0 = neutral, else RGB Blender axis accent
        int rowX, int rowY, int rowW, int rowH,
        int barX, int barY, int barW, int barH,
        int boxX, int boxY, int boxW, int boxH,
        float min, float max,
        EditBox box,
        FloatGetter getter,
        FloatSetter setter
    ) {}

    private record TreeRow(boolean isFolder, int folderIdx, int animIdx, String label, int count, boolean expanded, boolean selected, boolean edited) {}

    // Blender Dark Theme palette (high-contrast, crisp, readable even without screen brightening)
    private static final int COL_BG_WINDOW   = 0xFF181818;
    private static final int COL_BG_PANEL    = 0xFF232323;
    private static final int COL_BG_HEADER   = 0xFF2B2B2B;
    private static final int COL_BG_ROW_A    = 0xFF262626;
    private static final int COL_BG_ROW_B    = 0xFF212121;
    private static final int COL_ROW_SEL     = 0xFF3A5270;
    private static final int COL_ROW_HOVER   = 0xFF333333;
    private static final int COL_BORDER      = 0xFF3D3D3D;
    private static final int COL_BORDER_HI   = 0xFF5A5A5A;
    private static final int COL_TEXT        = 0xFFEDEDED;
    private static final int COL_TEXT_DIM    = 0xFFA8A8A8;
    private static final int COL_BLENDER_BLU = 0xFF478CBF;
    private static final int COL_BLENDER_ORG = 0xFFFF9900;
    private static final int COL_KEY_IDLE    = 0xFFE8D06B;
    private static final int COL_AXIS_X      = 0xFFE64555;
    private static final int COL_AXIS_Y      = 0xFF68C938;
    private static final int COL_AXIS_Z      = 0xFF3E90F0;
    private static final int COL_FOLDER_ICON = 0xFFE8B75B;
    private static final int COL_ANIM_ICON   = 0xFF56D49A;

    private static final String[][] BONE_CHAINS = {
        {"Root", "Torso"}, {"Torso", "Chest"}, {"Chest", "Head"},
        {"Chest", "Shoulder_R"}, {"Shoulder_R", "Arm_R"}, {"Arm_R", "Elbow_R"}, {"Elbow_R", "Hand_R"}, {"Hand_R", "Tool_R"},
        {"Chest", "Shoulder_L"}, {"Shoulder_L", "Arm_L"}, {"Arm_L", "Elbow_L"}, {"Elbow_L", "Hand_L"}, {"Hand_L", "Tool_L"},
        {"Root", "Thigh_R"}, {"Thigh_R", "Knee_R"}, {"Knee_R", "Leg_R"},
        {"Root", "Thigh_L"}, {"Thigh_L", "Knee_L"}, {"Knee_L", "Leg_L"}
    };

    private static final Map<String, String> BONE_PARENT = new HashMap<>();
    static {
        for (String[] c : BONE_CHAINS) {
            BONE_PARENT.put(c[1], c[0]);
        }
    }

    private static final int PAD = 4;
    private static final int TOP_BAR_H = 22;
    private static final int TOP_Y = 25;
    private static final int LEFT_W = 114;
    private static final int RIGHT_W = 150;
    private static final int TIMELINE_H = 78;
    private static final int CHANNEL_LABEL_W = 48;
    private static final int TREE_ROW_H = 14;
    private static final int BONE_ROW_H = 14;
    private static final float FPS = 30.0f;
    private static final float[] SPEEDS = {0.25f, 0.5f, 1.0f, 1.5f};

    // Catalog & selection
    private List<AnimationEditorRuntime.FolderNode> folders = new ArrayList<>();
    private final Set<String> expandedFolders = new HashSet<>();
    private final List<TreeRow> visibleTreeRows = new ArrayList<>();
    private final List<SliderRow> sliders = new ArrayList<>();

    private int selectedFolderIdx = 0;
    private int selectedAnimIdx = 0;
    private int treeScroll = 0;
    private int boneListScroll = 0;
    private int sliderScroll = 0;
    private int selectedKeyframeIdx = 0;
    private String selectedTarget = AnimationEditorConfig.WEAPON_R_KEY;

    // UI modes
    private ToolMode toolMode = ToolMode.SELECT;
    private RightMode rightMode = RightMode.TRANSFORM;
    private EditMode editMode = EditMode.OBJECT;
    private GizmoSpace gizmoSpace = GizmoSpace.GLOBAL;
    private boolean dummyMode = true;
    private boolean syncingBoxes = false;

    // Inline "+ Папка" / "+ Кліп" prompt
    private boolean creatingFolder = false;
    private boolean creatingClip = false;
    private EditBox namePromptBox = null;

    // 3D Viewport camera
    private float camYaw = 32.0f;
    private float camPitch = 14.0f;
    private float camZoom = 56.0f;
    private float camPanX = 0.0f;
    private float camPanY = 0.0f;

    // Projected 3D geometry cache
    private final Matrix4f lastViewMat = new Matrix4f();
    private final Map<String, Vector3f> joint3DPos = new HashMap<>();
    private final Map<String, float[]> jointScreenPos = new HashMap<>();
    private final Map<String, Matrix4f> jointPreScreenMat = new HashMap<>();
    private final Map<String, Matrix4f> jointPostScreenMat = new HashMap<>();
    private final float[][] gizmoTip2D = new float[3][2];
    private final float[][] gizmoAxisScreenPerUnit = new float[3][2];
    private final float[][] gizmoRotAxisScreen3D = new float[3][3];
    private final Matrix3f gizmoWorldToLocalMove = new Matrix3f();
    private final Matrix3f gizmoWorldToRotBase = new Matrix3f();
    private final Matrix3f gizmoPreWorldRot = new Matrix3f();
    @SuppressWarnings("unchecked")
    private final List<float[]>[] rotateRingPts = new ArrayList[]{ new ArrayList<>(), new ArrayList<>(), new ArrayList<>() };
    private boolean hasValidGizmoCenter = false;
    private final Vector3f gizmoCenter3D = new Vector3f();
    private final float[] gizmoCenter2D = new float[2];
    private int hoveredGizmoAxis = -1; // -1 none, 0 X, 1 Y, 2 Z
    private String hoveredBone = null;
    private String hoveredObject = null;
    private final List<SelectableOutline2D> selectableObjects3D = new ArrayList<>();
    private Vector3f lastThrownTridentPos = null;
    private final Vector3f charCenter3D = new Vector3f(0.0f, 0.95f, 0.0f);
    private boolean hasCharCenter3D = false;
    private float lastSyncedPlayhead = -1.0f;

    // Blender Modal Transform state (G / R / S + X / Y / Z)
    private ToolMode modalTool = ToolMode.SELECT;
    private AxisLock modalAxis = AxisLock.NONE;
    private double modalStartMouseX = 0.0;
    private double modalStartMouseY = 0.0;
    private final float[] modalCenter2D = new float[2];
    private final float[][] modalAxisPerUnit = new float[3][2];
    private final float[][] modalRotAxis3D = new float[3][3];
    private final Matrix3f modalWorldToLocalMove = new Matrix3f();
    private final Matrix3f modalWorldToRotBase = new Matrix3f();
    private double modalPrevAngle = 0.0;
    private double modalAccumDeg = 0.0;
    private AnimationEditorConfig.BoneTransform modalBackup = null;
    private boolean modalEditingOrigin = false;
    private GizmoSpace modalGizmoSpace = GizmoSpace.GLOBAL;
    private int topTabsEndX = 0;

    // Drag flags
    private int activeSliderIdx = -1;
    private boolean scrubbingTimeline = false;
    private int draggingKeyframeIdx = -1;
    private boolean orbitingViewport = false;
    private boolean panningViewport = false;
    private double lastMouseX = 0.0;
    private double lastMouseY = 0.0;
    private long lastTrackClickMs = 0L;

    // Layout geometry
    private int vpX, vpY, vpW, vpH;
    private int tlX, tlY, tlW, tlH;
    private int dopeX, dopeY, dopeW, dopeH;
    private int rulerY, rowSumY, rowWeapY, rowBoneY;
    private int leftListTopY, leftListBotY;
    private int rightPanelX, rightListTopY, rightListBotY;

    private String statusMsg = "";
    private long statusUntilMs = 0L;

    public AnimationEditorScreen() {
        super(Component.literal("Blender 3D Аніматор"));
        this.folders = AnimationEditorRuntime.buildFolderCatalog();
        if (!this.folders.isEmpty()) {
            expandedFolders.add(this.folders.get(0).id());
        }
    }

    private AnimationEditorRuntime.FolderNode currentFolder() {
        if (folders.isEmpty()) return null;
        selectedFolderIdx = Mth.clamp(selectedFolderIdx, 0, folders.size() - 1);
        return folders.get(selectedFolderIdx);
    }

    private AnimationEditorRuntime.AnimEntry currentEntry() {
        var f = currentFolder();
        if (f == null || f.animations().isEmpty()) return null;
        selectedAnimIdx = Mth.clamp(selectedAnimIdx, 0, f.animations().size() - 1);
        return f.animations().get(selectedAnimIdx);
    }

    private AnimationEditorConfig.AnimTrack currentTrack() {
        var entry = currentEntry();
        if (entry == null) return null;
        if (entry.importedPath() != null) {
            var existing = AnimationEditorConfig.get().getTrackIfPresent(entry.id());
            if (existing == null) {
                existing = AnimationEditorConfig.loadImportedTrack(entry.importedPath());
                AnimationEditorConfig.get().tracks.put(entry.id(), existing);
            }
            return existing;
        }
        float defaultDur = AnimationEditorRuntime.queryEpicFightDuration(entry);
        var tr = AnimationEditorConfig.get().getOrCreateTrack(entry.id(), defaultDur);
        if (tr.keyframes.isEmpty()) {
            for (float t : AnimationEditorRuntime.extractSourceKeyframeTimes(entry)) {
                tr.keyframes.add(new AnimationEditorConfig.Keyframe(t));
            }
            tr.sortKeyframes();
        }
        return tr;
    }

    private AnimationEditorConfig.Keyframe ensureSelectedKeyframe() {
        var tr = currentTrack();
        if (tr == null) return null;
        if (tr.keyframes.isEmpty()) {
            tr.keyframes.add(new AnimationEditorConfig.Keyframe(0.0f));
        }
        tr.sortKeyframes();
        selectedKeyframeIdx = Mth.clamp(selectedKeyframeIdx, 0, tr.keyframes.size() - 1);
        return tr.keyframes.get(selectedKeyframeIdx);
    }

    private AnimationEditorConfig.BoneTransform ensureSelectedTransform() {
        return ensureEditableTransformAtPlayhead();
    }

    /** Returns the live interpolated BoneTransform at the current playhead for display (never creates a keyframe). */
    private AnimationEditorConfig.BoneTransform getLiveTransformForDisplay() {
        var tr = currentTrack();
        if (tr != null) {
            var kf = tr.sample(AnimationEditorRuntime.getPlayheadSec());
            if (kf != null) {
                var bt = kf.getIfPresent(selectedTarget);
                if (bt != null) return bt;
            }
        }
        return new AnimationEditorConfig.BoneTransform();
    }

    /** Returns the custom Origin frame for the selected target without creating one in the config map. */
    private AnimationEditorConfig.BoneTransform getOriginForDisplay() {
        var tr = currentTrack();
        if (tr != null) {
            var o = tr.getOriginIfPresent(selectedTarget);
            if (o != null) return o;
        }
        return new AnimationEditorConfig.BoneTransform();
    }

    /** Returns (creating if needed) the editable custom Origin frame for the selected target. */
    private AnimationEditorConfig.BoneTransform ensureEditableOrigin() {
        var tr = currentTrack();
        if (tr == null) return null;
        return tr.getOrCreateOrigin(selectedTarget);
    }

    /** Aligns the selected target's Origin 0° axes strictly to the static world X/Y/Z axes in one click. */
    private void alignOriginToWorld() {
        var o = ensureEditableOrigin();
        if (o == null) return;
        Matrix3f rLocal = new Matrix3f(gizmoPreWorldRot).transpose();
        Quaternionf q = new Quaternionf().setFromNormalized(rLocal);
        Vector3f euler = decomposeYXZDegrees(q);
        o.rotX = Mth.clamp(euler.x, -180f, 180f);
        o.rotY = Mth.clamp(euler.y, -180f, 180f);
        o.rotZ = Mth.clamp(euler.z, -180f, 180f);
        gizmoSpace = GizmoSpace.ORIGIN;
        syncSliderBoxes();
        showStatus("Орігін вирівняно по світу (0°)");
        rebuildUi();
    }

    /**
     * Auto-keyframe helper (Blender F-Curve Auto-Keying):
     * - If editing selectedTarget for the first time at t > 0.03s, automatically anchors an explicit
     *   neutral 0° keyframe at t = 0.0s so the edit interpolates smoothly from 0° -> new value
     *   instead of locking the entire clip to the new value!
     * - Initializes the keyed transform from the current interpolated value so editing one axis
     *   (e.g. rotZ) never wipes another axis (e.g. posY).
     */
    private AnimationEditorConfig.BoneTransform ensureEditableTransformAtPlayhead() {
        var tr = currentTrack();
        if (tr == null) return null;
        float t = AnimationEditorRuntime.getPlayheadSec();

        if (!tr.hasTargetKeyAnywhere(selectedTarget) && t > 0.03f) {
            AnimationEditorConfig.Keyframe zeroKf = null;
            for (var kf : tr.keyframes) {
                if (Math.abs(kf.time) <= 0.025f) {
                    zeroKf = kf;
                    break;
                }
            }
            if (zeroKf == null) {
                zeroKf = new AnimationEditorConfig.Keyframe(0.0f);
                tr.keyframes.add(zeroKf);
            }
            zeroKf.bones.put(selectedTarget, new AnimationEditorConfig.BoneTransform());
        }

        if (tr.keyframes.isEmpty()) {
            var nk = new AnimationEditorConfig.Keyframe(t);
            tr.keyframes.add(nk);
            selectedKeyframeIdx = 0;
            return nk.getOrCreate(selectedTarget);
        }
        tr.sortKeyframes();
        int bestIdx = -1;
        float bestDist = 0.025f;
        for (int i = 0; i < tr.keyframes.size(); i++) {
            float d = Math.abs(tr.keyframes.get(i).time - t);
            if (d <= bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            selectedKeyframeIdx = bestIdx;
            var kf = tr.keyframes.get(bestIdx);
            if (!kf.hasTargetKey(selectedTarget)) {
                kf.bones.put(selectedTarget, getLiveTransformForDisplay().copy());
            }
            return kf.bones.get(selectedTarget);
        }
        var curVal = getLiveTransformForDisplay().copy();
        var nk = new AnimationEditorConfig.Keyframe(t);
        nk.bones.put(selectedTarget, curVal);
        tr.keyframes.add(nk);
        tr.sortKeyframes();
        selectedKeyframeIdx = tr.keyframes.indexOf(nk);
        return curVal;
    }

    /** Keeps selectedKeyframeIdx and slider boxes aligned with the current playhead time when scrubbing/playing. */
    private void syncNearestKeyframeSelection() {
        var tr = currentTrack();
        if (tr == null || tr.keyframes.isEmpty()) return;
        float t = AnimationEditorRuntime.getPlayheadSec();
        int bestIdx = 0;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < tr.keyframes.size(); i++) {
            float d = Math.abs(tr.keyframes.get(i).time - t);
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        selectedKeyframeIdx = bestIdx;
        lastSyncedPlayhead = t;
        syncSliderBoxes();
    }

    private List<String> getObjectModeTargets() {
        List<String> list = new ArrayList<>();
        list.add("Root");
        var f = currentFolder();
        if (f != null && f.mainHandPreview() != null && !f.mainHandPreview().get().isEmpty()) {
            list.add(AnimationEditorConfig.WEAPON_R_KEY);
        }
        if (f != null && f.offHandPreview() != null && !f.offHandPreview().get().isEmpty()) {
            list.add(AnimationEditorConfig.WEAPON_L_KEY);
        }
        return list;
    }

    private void toggleEditMode() {
        cancelModalTransform();
        editMode = (editMode == EditMode.OBJECT) ? EditMode.POSE : EditMode.OBJECT;
        if (editMode == EditMode.OBJECT) {
            List<String> objTargets = getObjectModeTargets();
            if (!objTargets.contains(selectedTarget)) {
                selectedTarget = "Root";
            }
            showStatus("Режим: Object Mode (Tab)");
        } else {
            showStatus("Режим: Pose Mode (Tab)");
        }
        sliderScroll = 0;
        boneListScroll = 0;
        rebuildUi();
    }

    private void showStatus(String msg) {
        this.statusMsg = msg;
        this.statusUntilMs = System.currentTimeMillis() + 3000L;
    }

    @Override
    protected void init() {
        var entry = currentEntry();
        if (entry != null && (!AnimationEditorRuntime.isEditorOpen() || AnimationEditorRuntime.getActiveEntry() != entry)) {
            AnimationEditorRuntime.startEditor(entry);
        }
        rebuildUi();
    }

    private void rebuildTreeModel() {
        visibleTreeRows.clear();
        for (int fi = 0; fi < folders.size(); fi++) {
            var folder = folders.get(fi);
            boolean exp = expandedFolders.contains(folder.id());
            visibleTreeRows.add(new TreeRow(true, fi, -1, folder.label(), folder.animations().size(), exp,
                fi == selectedFolderIdx && folder.animations().isEmpty(), false));
            if (exp) {
                for (int ai = 0; ai < folder.animations().size(); ai++) {
                    var anim = folder.animations().get(ai);
                    var tr = AnimationEditorConfig.get().getTrackIfPresent(anim.id());
                    boolean edited = tr != null && tr.hasAnyEdits();
                    boolean sel = (fi == selectedFolderIdx && ai == selectedAnimIdx);
                    visibleTreeRows.add(new TreeRow(false, fi, ai, anim.label(), 0, false, sel, edited));
                }
            }
        }
    }

    private void rebuildUi() {
        this.clearWidgets();
        this.sliders.clear();
        this.namePromptBox = null;

        // === TOP BAR ===
        int tabX = PAD;
        int tabH = 16;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 62, tabH, "Конфіг", b -> {
            AnimationEditorRuntime.stopEditor();
            if (minecraft != null) minecraft.setScreen(new SwampDevConfigScreen());
        }, false));
        tabX += 65;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 64, tabH, "Позиції", b -> {
            AnimationEditorRuntime.stopEditor();
            if (minecraft != null) minecraft.setScreen(new WeaponPositionDevScreen());
        }, false));
        tabX += 67;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 92, tabH, "3D Аніматор", b -> {}, true));
        tabX += 96;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 78, tabH, "Скинути все", b -> {
            cancelModalTransform();
            AnimationEditorRuntime.resetAllTracks();
            selectedKeyframeIdx = 0;
            showStatus("Усі правки анімацій скинуто!");
            rebuildUi();
        }, false));
        tabX += 81;
        addRenderableWidget(ThemedDevButton.createTab(tabX, 3, 52, tabH, "Закрити", b -> this.onClose(), false));
        topTabsEndX = tabX + 52;

        // === LAYOUT GEOMETRY ===
        tlX = PAD;
        tlW = this.width - PAD * 2;
        tlH = TIMELINE_H;
        tlY = this.height - tlH - PAD;
        dopeX = tlX + CHANNEL_LABEL_W + 6;
        dopeY = tlY + 23;
        dopeW = Math.max(80, tlW - CHANNEL_LABEL_W - 12);
        dopeH = tlH - 27;
        rulerY = dopeY;
        rowSumY = dopeY + 13;
        rowWeapY = dopeY + 25;
        rowBoneY = dopeY + 37;

        int panelBottom = tlY - 4;
        rightPanelX = this.width - RIGHT_W - PAD;
        vpX = PAD + LEFT_W + 4;
        vpY = TOP_Y;
        vpW = Math.max(100, rightPanelX - vpX - 4);
        vpH = Math.max(80, panelBottom - TOP_Y);

        // === LEFT PANEL: Blender Outliner Folder/Animation Tree ===
        rebuildTreeModel();
        int lx = PAD;
        int ly = TOP_Y + 17;
        int leftBtnY = panelBottom - 18;

        if (creatingFolder || creatingClip) {
            namePromptBox = new EditBox(this.font, lx + 5, ly + 2, LEFT_W - 10, 14, Component.literal("Назва"));
            namePromptBox.setMaxLength(28);
            namePromptBox.setValue(creatingFolder ? "my_anims" : "new_clip");
            namePromptBox.setFocused(true);
            addRenderableWidget(namePromptBox);
            int halfL = (LEFT_W - 10) / 2;
            addRenderableWidget(ThemedDevButton.create(lx + 4, ly + 19, halfL - 1, 15, "Створити", b -> confirmCreateItem(), true));
            addRenderableWidget(ThemedDevButton.create(lx + 4 + halfL + 2, ly + 19, halfL - 1, 15, "Скас.", b -> {
                creatingFolder = false;
                creatingClip = false;
                rebuildUi();
            }, false));
            ly += 38;
        }
        leftListTopY = ly;
        leftListBotY = leftBtnY - 3;

        int halfL = (LEFT_W - 10) / 2;
        addRenderableWidget(ThemedDevButton.create(lx + 4, leftBtnY, halfL - 1, 15, "+ Пап.", b -> {
            creatingFolder = true;
            creatingClip = false;
            rebuildUi();
        }, creatingFolder));
        addRenderableWidget(ThemedDevButton.create(lx + 4 + halfL + 2, leftBtnY, halfL - 1, 15, "+ Кліп", b -> {
            creatingClip = true;
            creatingFolder = false;
            rebuildUi();
        }, creatingClip));

        // === CENTER 3D VIEWPORT HEADER TOOLBAR ===
        int camW = 28;
        int camX = vpX + vpW - camW - 3;
        int vx = vpX + 3;
        int vy = vpY + 3;
        addRenderableWidget(ThemedDevButton.create(vx, vy, 16, 15, "↖", b -> setToolMode(ToolMode.SELECT), toolMode == ToolMode.SELECT));
        vx += 18;
        addRenderableWidget(ThemedDevButton.create(vx, vy, 22, 15, "✥G", b -> setToolMode(ToolMode.MOVE), toolMode == ToolMode.MOVE));
        vx += 24;
        addRenderableWidget(ThemedDevButton.create(vx, vy, 22, 15, "↻R", b -> setToolMode(ToolMode.ROTATE), toolMode == ToolMode.ROTATE));
        vx += 24;
        addRenderableWidget(ThemedDevButton.create(vx, vy, 22, 15, "⤢S", b -> setToolMode(ToolMode.SCALE), toolMode == ToolMode.SCALE));
        vx += 25;
        boolean poseMode = (editMode == EditMode.POSE);
        int rem = camX - 2 - vx;
        if (rem >= 108) {
            addRenderableWidget(ThemedDevButton.create(vx, vy, 62, 15, poseMode ? "Pose Mode" : "Obj Mode", b -> toggleEditMode(), poseMode));
            vx += 64;
            addRenderableWidget(ThemedDevButton.create(vx, vy, 42, 15, dummyMode ? "Болв." : "Грав.", b -> {
                dummyMode = !dummyMode;
                rebuildUi();
            }, dummyMode));
        } else if (rem >= 72) {
            addRenderableWidget(ThemedDevButton.create(vx, vy, 34, 15, poseMode ? "Pose" : "Obj", b -> toggleEditMode(), poseMode));
            vx += 36;
            addRenderableWidget(ThemedDevButton.create(vx, vy, 34, 15, dummyMode ? "Болв." : "Грав.", b -> {
                dummyMode = !dummyMode;
                rebuildUi();
            }, dummyMode));
        } else if (rem >= 28) {
            addRenderableWidget(ThemedDevButton.create(vx, vy, Math.min(44, rem), 15, poseMode ? "Pose" : "Obj", b -> toggleEditMode(), poseMode));
        }
        addRenderableWidget(ThemedDevButton.create(camX, vy, camW, 15, "Кам", b -> {
            camYaw = 32.0f; camPitch = 14.0f; camZoom = 56.0f; camPanX = 0.0f; camPanY = 0.0f;
        }, false));

        // === RIGHT PANEL: Blender Object / Bone Outliner / Transform & Origin Properties ===
        int rx = rightPanelX;
        int ry = TOP_Y + 17;
        int tabW = (RIGHT_W - 10) / 3;
        addRenderableWidget(ThemedDevButton.create(rx + 4, ry, tabW, 15, "Трансф.", b -> {
            cancelModalTransform();
            rightMode = RightMode.TRANSFORM;
            sliderScroll = 0;
            rebuildUi();
        }, rightMode == RightMode.TRANSFORM));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + tabW + 1, ry, tabW, 15, "Орігін", b -> {
            cancelModalTransform();
            rightMode = RightMode.ORIGIN;
            sliderScroll = 0;
            rebuildUi();
        }, rightMode == RightMode.ORIGIN));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + (tabW + 1) * 2, ry, tabW, 15,
            editMode == EditMode.OBJECT ? "Об'єкти" : "Кістки", b -> {
            cancelModalTransform();
            rightMode = RightMode.BONES;
            rebuildUi();
        }, rightMode == RightMode.BONES));
        ry += 18;

        int rightBtnY = panelBottom - 18;
        rightListTopY = ry;
        rightListBotY = rightBtnY - 3;

        if (rightMode == RightMode.TRANSFORM) {
            addRenderableWidget(ThemedDevButton.create(rx + 4, ry, 15, 14, "<", b -> cycleTarget(-1), false));
            addRenderableWidget(ThemedDevButton.create(rx + RIGHT_W - 19, ry, 15, 14, ">", b -> cycleTarget(1), false));
            ry += 17;

            String spaceLbl = (gizmoSpace == GizmoSpace.ORIGIN) ? "Осі: Орігін (0°)" : "Осі: Світ (Глоб.)";
            addRenderableWidget(ThemedDevButton.create(rx + 4, ry, RIGHT_W - 8, 14, spaceLbl, b -> {
                cancelModalTransform();
                gizmoSpace = (gizmoSpace == GizmoSpace.ORIGIN) ? GizmoSpace.GLOBAL : GizmoSpace.ORIGIN;
                showStatus(gizmoSpace == GizmoSpace.ORIGIN ? "Осі гізмо: Орігін (0°)" : "Осі гізмо: Світ (Глоб.)");
                rebuildUi();
            }, gizmoSpace == GizmoSpace.ORIGIN));
            ry += 16;

            if (currentTrack() != null) {
                record Spec(String lbl, int col, float min, float max, FloatGetter g, FloatSetter s) {}
                List<Spec> specs = new ArrayList<>();
                specs.add(new Spec("Поз X", COL_AXIS_X, -1.5f, 1.5f,
                    () -> getLiveTransformForDisplay().posX,
                    v -> ensureEditableTransformAtPlayhead().posX = v));
                specs.add(new Spec("Поз Y", COL_AXIS_Y, -1.5f, 1.5f,
                    () -> getLiveTransformForDisplay().posY,
                    v -> ensureEditableTransformAtPlayhead().posY = v));
                specs.add(new Spec("Поз Z", COL_AXIS_Z, -1.5f, 1.5f,
                    () -> getLiveTransformForDisplay().posZ,
                    v -> ensureEditableTransformAtPlayhead().posZ = v));
                specs.add(new Spec("Пов X°", COL_AXIS_X, -180f, 180f,
                    () -> getLiveTransformForDisplay().rotX,
                    v -> ensureEditableTransformAtPlayhead().rotX = v));
                specs.add(new Spec("Пов Y°", COL_AXIS_Y, -180f, 180f,
                    () -> getLiveTransformForDisplay().rotY,
                    v -> ensureEditableTransformAtPlayhead().rotY = v));
                specs.add(new Spec("Пов Z°", COL_AXIS_Z, -180f, 180f,
                    () -> getLiveTransformForDisplay().rotZ,
                    v -> ensureEditableTransformAtPlayhead().rotZ = v));
                specs.add(new Spec("Масшт.", COL_BLENDER_ORG, 0.2f, 2.5f,
                    () -> getLiveTransformForDisplay().scale,
                    v -> ensureEditableTransformAtPlayhead().scale = v));
                var curE = currentEntry();
                var curTr = currentTrack();
                if (curE != null && "bloodsand_bastion:throw".equals(curE.id()) && curTr != null) {
                    specs.add(new Spec("Виліт", COL_BLENDER_BLU, 0.0f, curTr.duration, () -> curTr.launchTime, v -> curTr.launchTime = v));
                }

                int rowH = 14;
                int maxVisible = Math.max(1, (rightBtnY - 3 - ry) / rowH);
                sliderScroll = Mth.clamp(sliderScroll, 0, Math.max(0, specs.size() - maxVisible));
                for (int i = 0; i < maxVisible && (sliderScroll + i) < specs.size(); i++) {
                    Spec sp = specs.get(sliderScroll + i);
                    addBlenderSlider(rx, ry + i * rowH, sp.lbl(), sp.col(), sp.min(), sp.max(), sp.g(), sp.s());
                }
            }
        } else if (rightMode == RightMode.ORIGIN) {
            addRenderableWidget(ThemedDevButton.create(rx + 4, ry, 15, 14, "<", b -> cycleTarget(-1), false));
            addRenderableWidget(ThemedDevButton.create(rx + RIGHT_W - 19, ry, 15, 14, ">", b -> cycleTarget(1), false));
            ry += 17;

            int halfR = (RIGHT_W - 10) / 2;
            addRenderableWidget(ThemedDevButton.create(rx + 4, ry, halfR - 1, 14, "По світу", b -> alignOriginToWorld(), true));
            addRenderableWidget(ThemedDevButton.create(rx + 4 + halfR + 2, ry, halfR - 1, 14, "Скид. ор.", b -> {
                var tr = currentTrack();
                if (tr != null && tr.origins != null) {
                    tr.origins.remove(selectedTarget);
                    syncSliderBoxes();
                    showStatus("Орігін скинуто: " + AnimationEditorConfig.targetLabel(selectedTarget));
                }
            }, false));
            ry += 16;

            if (currentTrack() != null) {
                record Spec(String lbl, int col, float min, float max, FloatGetter g, FloatSetter s) {}
                List<Spec> specs = new ArrayList<>();
                specs.add(new Spec("Ор. X", COL_AXIS_X, -1.0f, 1.0f,
                    () -> getOriginForDisplay().posX,
                    v -> ensureEditableOrigin().posX = v));
                specs.add(new Spec("Ор. Y", COL_AXIS_Y, -1.0f, 1.0f,
                    () -> getOriginForDisplay().posY,
                    v -> ensureEditableOrigin().posY = v));
                specs.add(new Spec("Ор. Z", COL_AXIS_Z, -1.0f, 1.0f,
                    () -> getOriginForDisplay().posZ,
                    v -> ensureEditableOrigin().posZ = v));
                specs.add(new Spec("Ор. X°", COL_AXIS_X, -180f, 180f,
                    () -> getOriginForDisplay().rotX,
                    v -> ensureEditableOrigin().rotX = v));
                specs.add(new Spec("Ор. Y°", COL_AXIS_Y, -180f, 180f,
                    () -> getOriginForDisplay().rotY,
                    v -> ensureEditableOrigin().rotY = v));
                specs.add(new Spec("Ор. Z°", COL_AXIS_Z, -180f, 180f,
                    () -> getOriginForDisplay().rotZ,
                    v -> ensureEditableOrigin().rotZ = v));

                int rowH = 14;
                int maxVisible = Math.max(1, (rightBtnY - 3 - ry) / rowH);
                sliderScroll = Mth.clamp(sliderScroll, 0, Math.max(0, specs.size() - maxVisible));
                for (int i = 0; i < maxVisible && (sliderScroll + i) < specs.size(); i++) {
                    Spec sp = specs.get(sliderScroll + i);
                    addBlenderSlider(rx, ry + i * rowH, sp.lbl(), sp.col(), sp.min(), sp.max(), sp.g(), sp.s());
                }
            }
        }

        int thirdR = (RIGHT_W - 10) / 3;
        addRenderableWidget(ThemedDevButton.create(rx + 4, rightBtnY, thirdR - 1, 15, "Скид.", b -> {
            if (rightMode == RightMode.ORIGIN) {
                var tr = currentTrack();
                if (tr != null && tr.origins != null) {
                    tr.origins.remove(selectedTarget);
                    syncSliderBoxes();
                    showStatus("Орігін скинуто: " + AnimationEditorConfig.targetLabel(selectedTarget));
                }
            } else {
                var bt = ensureEditableTransformAtPlayhead();
                if (bt != null) {
                    bt.reset();
                    syncSliderBoxes();
                    showStatus("Скинуто: " + AnimationEditorConfig.targetLabel(selectedTarget));
                }
            }
        }, false));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + thirdR, rightBtnY, thirdR - 1, 15, "Збер.", b -> {
            AnimationEditorConfig.save();
            showStatus("Збережено!");
        }, true));
        addRenderableWidget(ThemedDevButton.create(rx + 4 + thirdR * 2, rightBtnY, thirdR - 1, 15, "Експ.", b -> {
            var e = currentEntry();
            var f = currentFolder();
            var tr = currentTrack();
            if (e != null && tr != null) {
                try {
                    String folderName = (f != null && f.customFolder() && !"imported".equals(f.id())) ? f.label() : "";
                    var out = AnimationEditorConfig.exportTrack(folderName, e.id(), tr);
                    showStatus("Експорт: " + out.getFileName());
                } catch (Exception ex) {
                    showStatus("Помилка експорту!");
                }
            }
        }, false));

        // === BOTTOM BLENDER DOPE SHEET TRANSPORT BAR ===
        int tx = tlX + 5;
        int ty = tlY + 4;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 18, 15, "⏮", b -> {
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(0.0f);
        }, false));
        tx += 20;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 18, 15, "◀", b -> jumpKeyframe(-1), false));
        tx += 20;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 24, 15, AnimationEditorRuntime.isPlaying() ? "⏸" : "▶", b -> {
            AnimationEditorRuntime.setPlaying(!AnimationEditorRuntime.isPlaying());
            rebuildUi();
        }, AnimationEditorRuntime.isPlaying()));
        tx += 26;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 18, 15, "▶|", b -> jumpKeyframe(1), false));
        tx += 21;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 34, 15, AnimationEditorRuntime.isLooping() ? "Loop" : "Once", b -> {
            AnimationEditorRuntime.setLooping(!AnimationEditorRuntime.isLooping());
            rebuildUi();
        }, AnimationEditorRuntime.isLooping()));
        tx += 36;
        String spdLabel = String.format(Locale.ROOT, "%.2fx", AnimationEditorRuntime.getPlaybackSpeed());
        addRenderableWidget(ThemedDevButton.create(tx, ty, 34, 15, spdLabel, b -> {
            float cur = AnimationEditorRuntime.getPlaybackSpeed();
            int next = 0;
            for (int i = 0; i < SPEEDS.length; i++) {
                if (Math.abs(SPEEDS[i] - cur) < 0.05f) { next = (i + 1) % SPEEDS.length; break; }
            }
            AnimationEditorRuntime.setPlaybackSpeed(SPEEDS[next]);
            rebuildUi();
        }, false));
        tx += 38;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 28, 15, "+ I", b -> addKeyframeAtPlayhead(), false));
        tx += 30;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 28, 15, "- X", b -> deleteSelectedKeyframe(), false));
        tx += 30;
        addRenderableWidget(ThemedDevButton.create(tx, ty, 44, 15, "Скид.", b -> {
            cancelModalTransform();
            AnimationEditorRuntime.resetCurrentTrack();
            selectedKeyframeIdx = 0;
            showStatus("Кліп скинуто!");
            rebuildUi();
        }, false));

        syncSliderBoxes();
    }

    private void confirmCreateItem() {
        String name = namePromptBox != null ? namePromptBox.getValue().trim() : "";
        if (name.isEmpty()) {
            creatingFolder = false;
            creatingClip = false;
            rebuildUi();
            return;
        }
        try {
            if (creatingFolder) {
                var dir = AnimationEditorConfig.createCustomFolder(name);
                folders = AnimationEditorRuntime.buildFolderCatalog();
                expandedFolders.add("custom:" + dir.getFileName());
                showStatus("Папка: " + dir.getFileName());
            } else if (creatingClip) {
                var f = currentFolder();
                String sub = (f != null && f.customFolder() && !"imported".equals(f.id())) ? f.label() : "";
                var track = new AnimationEditorConfig.AnimTrack(0.60f);
                track.keyframes.add(new AnimationEditorConfig.Keyframe(0.0f));
                track.keyframes.add(new AnimationEditorConfig.Keyframe(0.30f));
                track.keyframes.add(new AnimationEditorConfig.Keyframe(0.60f));
                var out = AnimationEditorConfig.exportTrack(sub, name, track);
                folders = AnimationEditorRuntime.buildFolderCatalog();
                expandedFolders.add(sub.isEmpty() ? "imported" : "custom:" + sub);
                showStatus("Кліп: " + out.getFileName());
            }
        } catch (Exception ex) {
            showStatus("Помилка створення!");
        }
        creatingFolder = false;
        creatingClip = false;
        rebuildUi();
    }

    private void setToolMode(ToolMode mode) {
        cancelModalTransform();
        this.toolMode = mode;
        rebuildUi();
    }

    private void cycleTarget(int dir) {
        cancelModalTransform();
        List<String> pool = (editMode == EditMode.OBJECT) ? getObjectModeTargets() : AnimationEditorConfig.ALL_EDITABLE_TARGETS;
        int idx = pool.indexOf(selectedTarget);
        if (idx < 0) idx = 0;
        int n = pool.size();
        if (n > 0) {
            selectedTarget = pool.get((idx + dir + n) % n);
        }
        sliderScroll = 0;
        rebuildUi();
    }

    private void addBlenderSlider(int panelX, int y, String label, int axisColor, float min, float max, FloatGetter getter, FloatSetter setter) {
        int rowX = panelX + 5;
        int rowW = RIGHT_W - 10;
        int rowH = 13;
        int boxW = 34;
        int boxX = rowX + rowW - boxW;
        int barX = rowX + 4;
        int barW = rowW - boxW - 6;

        EditBox box = new EditBox(this.font, boxX + 2, y + 3, boxW - 3, 9, Component.literal(label));
        box.setBordered(false);
        box.setMaxLength(9);
        box.setTextColor(0xFFFFFFFF);
        box.setTextColorUneditable(0xFFAAAAAA);
        box.setResponder(text -> {
            if (syncingBoxes) return;
            try {
                float val = Float.parseFloat(text.replace(',', '.').trim());
                if (Float.isFinite(val)) setter.set(Mth.clamp(val, min, max));
            } catch (NumberFormatException ignored) {}
        });
        addRenderableWidget(box);
        sliders.add(new SliderRow(label, axisColor, rowX, y, rowW, rowH, barX, y + 1, barW, rowH - 2, boxX, y + 1, boxW, rowH - 2, min, max, box, getter, setter));
    }

    private void syncSliderBoxes() {
        syncingBoxes = true;
        var focused = this.getFocused();
        for (SliderRow s : sliders) {
            if (s.box() != focused) {
                s.box().setValue(String.format(Locale.ROOT, "%.2f", s.getter().get()));
            }
        }
        syncingBoxes = false;
    }

    private void addKeyframeAtPlayhead() {
        var tr = currentTrack();
        if (tr == null) return;
        float t = AnimationEditorRuntime.getPlayheadSec();
        AnimationEditorConfig.BoneTransform snap = getLiveTransformForDisplay().copy();
        AnimationEditorConfig.Keyframe targetKf = null;
        float bestDist = 0.025f;
        for (var kf : tr.keyframes) {
            float d = Math.abs(kf.time - t);
            if (d <= bestDist) {
                bestDist = d;
                targetKf = kf;
            }
        }
        if (targetKf == null) {
            targetKf = new AnimationEditorConfig.Keyframe(t);
            tr.keyframes.add(targetKf);
        }
        targetKf.bones.put(selectedTarget, snap);
        tr.sortKeyframes();
        selectedKeyframeIdx = tr.keyframes.indexOf(targetKf);
        showStatus(String.format(Locale.ROOT, "+ Ключ: %s (Кадр %d)", AnimationEditorConfig.targetLabel(selectedTarget), Math.round(t * FPS)));
        syncSliderBoxes();
    }

    private void deleteSelectedKeyframe() {
        var tr = currentTrack();
        if (tr == null || tr.keyframes.isEmpty()) return;
        tr.sortKeyframes();
        int idx = Mth.clamp(selectedKeyframeIdx, 0, tr.keyframes.size() - 1);
        float t = AnimationEditorRuntime.getPlayheadSec();
        float bestDist = 0.025f;
        for (int i = 0; i < tr.keyframes.size(); i++) {
            float d = Math.abs(tr.keyframes.get(i).time - t);
            if (d <= bestDist) {
                bestDist = d;
                idx = i;
            }
        }
        var kf = tr.keyframes.get(idx);
        if (kf.hasTargetKey(selectedTarget)) {
            kf.bones.remove(selectedTarget);
            if (!kf.hasAnyKey() && tr.keyframes.size() > 1) {
                tr.keyframes.remove(idx);
            }
            showStatus("Ключ видалено (" + AnimationEditorConfig.targetLabel(selectedTarget) + ")");
        } else if (tr.keyframes.size() > 1) {
            tr.keyframes.remove(idx);
            showStatus("Точку видалено");
        } else {
            showStatus("Потрібна хоча б 1 точка");
            return;
        }
        selectedKeyframeIdx = Mth.clamp(idx, 0, Math.max(0, tr.keyframes.size() - 1));
        syncNearestKeyframeSelection();
    }

    private void jumpKeyframe(int dir) {
        var tr = currentTrack();
        if (tr == null || tr.keyframes.isEmpty()) return;
        this.setFocused(null);
        tr.sortKeyframes();
        selectedKeyframeIdx = Mth.clamp(selectedKeyframeIdx + dir, 0, tr.keyframes.size() - 1);
        AnimationEditorRuntime.setPlaying(false);
        AnimationEditorRuntime.scrubTo(tr.keyframes.get(selectedKeyframeIdx).time);
        syncNearestKeyframeSelection();
        rebuildUi();
    }

    // === BLENDER MODAL TRANSFORM (Origin 0° Axes OR Static Global World Axes!) ===
    private void beginModalTransform(ToolMode mode, AxisLock axis, double mx, double my) {
        boolean editingOrigin = (rightMode == RightMode.ORIGIN);
        if (editingOrigin && mode == ToolMode.SCALE) {
            showStatus("Масштаб Орігіну не змінюється");
            return;
        }
        var bt = editingOrigin ? ensureEditableOrigin() : ensureSelectedTransform();
        if (bt == null) return;
        this.modalEditingOrigin = editingOrigin;
        this.modalGizmoSpace = editingOrigin ? GizmoSpace.GLOBAL : this.gizmoSpace;
        this.modalTool = mode;
        this.modalAxis = axis;
        this.modalStartMouseX = mx;
        this.modalStartMouseY = my;
        this.modalBackup = bt.copy();
        this.modalCenter2D[0] = gizmoCenter2D[0];
        this.modalCenter2D[1] = gizmoCenter2D[1];
        for (int a = 0; a < 3; a++) {
            this.modalAxisPerUnit[a][0] = gizmoAxisScreenPerUnit[a][0];
            this.modalAxisPerUnit[a][1] = gizmoAxisScreenPerUnit[a][1];
            this.modalRotAxis3D[a][0] = gizmoRotAxisScreen3D[a][0];
            this.modalRotAxis3D[a][1] = gizmoRotAxisScreen3D[a][1];
            this.modalRotAxis3D[a][2] = gizmoRotAxisScreen3D[a][2];
        }
        this.modalWorldToLocalMove.set(gizmoWorldToLocalMove);
        this.modalWorldToRotBase.set(gizmoWorldToRotBase);
        this.modalPrevAngle = Math.atan2(my - modalCenter2D[1], mx - modalCenter2D[0]);
        this.modalAccumDeg = 0.0;
    }

    private void applyModalDelta(double mx, double my) {
        if (modalTool == ToolMode.SELECT || modalBackup == null) return;
        var bt = modalEditingOrigin ? ensureEditableOrigin() : ensureSelectedTransform();
        if (bt == null) return;
        double dx = mx - modalStartMouseX;
        double dy = my - modalStartMouseY;
        boolean fine = hasShiftDown();
        boolean snap = hasControlDown();
        float sens = fine ? 0.2f : 1.0f;
        boolean directOriginAxes = (!modalEditingOrigin && modalGizmoSpace == GizmoSpace.ORIGIN);

        bt.posX = modalBackup.posX; bt.posY = modalBackup.posY; bt.posZ = modalBackup.posZ;
        bt.rotX = modalBackup.rotX; bt.rotY = modalBackup.rotY; bt.rotZ = modalBackup.rotZ;
        bt.scale = modalBackup.scale;

        if (modalTool == ToolMode.MOVE) {
            float wxDelta = 0.0f, wyDelta = 0.0f, wzDelta = 0.0f;
            if (modalAxis == AxisLock.NONE) {
                float g00 = 0.0f, g01 = 0.0f, g11 = 0.0f;
                for (int a = 0; a < 3; a++) {
                    float ux = modalAxisPerUnit[a][0], uy = modalAxisPerUnit[a][1];
                    g00 += ux * ux;
                    g01 += ux * uy;
                    g11 += uy * uy;
                }
                float det = g00 * g11 - g01 * g01;
                if (det > 16.0f) {
                    float wx = (float) ((g11 * dx - g01 * dy) / det);
                    float wy = (float) ((-g01 * dx + g00 * dy) / det);
                    wxDelta = (modalAxisPerUnit[0][0] * wx + modalAxisPerUnit[0][1] * wy) * sens;
                    wyDelta = (modalAxisPerUnit[1][0] * wx + modalAxisPerUnit[1][1] * wy) * sens;
                    wzDelta = (modalAxisPerUnit[2][0] * wx + modalAxisPerUnit[2][1] * wy) * sens;
                } else {
                    wxDelta = (float) (dx * 0.008f * sens);
                    wyDelta = (float) (-dy * 0.008f * sens);
                }
                if (snap) {
                    wxDelta = Math.round(wxDelta / 0.05f) * 0.05f;
                    wyDelta = Math.round(wyDelta / 0.05f) * 0.05f;
                    wzDelta = Math.round(wzDelta / 0.05f) * 0.05f;
                }
            } else {
                int a = modalAxis == AxisLock.X ? 0 : (modalAxis == AxisLock.Y ? 1 : 2);
                float ux = modalAxisPerUnit[a][0], uy = modalAxisPerUnit[a][1];
                float lenSq = ux * ux + uy * uy;
                float deltaAxis = (lenSq > 9.0f)
                    ? (float) ((dx * ux + dy * uy) / lenSq) * sens
                    : (float) ((dx - dy) * 0.008f * sens);
                if (snap) deltaAxis = Math.round(deltaAxis / 0.05f) * 0.05f;
                if (a == 0) wxDelta = deltaAxis;
                else if (a == 1) wyDelta = deltaAxis;
                else wzDelta = deltaAxis;
            }
            if (directOriginAxes) {
                bt.posX = Mth.clamp(modalBackup.posX + wxDelta, -1.5f, 1.5f);
                bt.posY = Mth.clamp(modalBackup.posY + wyDelta, -1.5f, 1.5f);
                bt.posZ = Mth.clamp(modalBackup.posZ + wzDelta, -1.5f, 1.5f);
            } else {
                float posLim = modalEditingOrigin ? 1.0f : 1.5f;
                Vector3f localDelta = modalWorldToLocalMove.transform(new Vector3f(wxDelta, wyDelta, wzDelta));
                bt.posX = Mth.clamp(modalBackup.posX + localDelta.x, -posLim, posLim);
                bt.posY = Mth.clamp(modalBackup.posY + localDelta.y, -posLim, posLim);
                bt.posZ = Mth.clamp(modalBackup.posZ + localDelta.z, -posLim, posLim);
            }
        } else if (modalTool == ToolMode.ROTATE) {
            if (directOriginAxes) {
                if (modalAxis == AxisLock.NONE) {
                    float dY = (float) (dx * 0.85f * sens);
                    float dX = (float) (dy * 0.85f * sens);
                    if (snap) {
                        dY = Math.round(dY / 5.0f) * 5.0f;
                        dX = Math.round(dX / 5.0f) * 5.0f;
                    }
                    bt.rotY = Mth.clamp(modalBackup.rotY + dY, -180f, 180f);
                    bt.rotX = Mth.clamp(modalBackup.rotX + dX, -180f, 180f);
                } else {
                    int a = modalAxis == AxisLock.X ? 0 : (modalAxis == AxisLock.Y ? 1 : 2);
                    float ax = modalRotAxis3D[a][0], ay = modalRotAxis3D[a][1], az = modalRotAxis3D[a][2];
                    float deltaDeg;
                    if (Math.abs(az) >= 0.18f) {
                        double curAng = Math.atan2(my - modalCenter2D[1], mx - modalCenter2D[0]);
                        double stepRad = curAng - modalPrevAngle;
                        while (stepRad > Math.PI) stepRad -= Math.PI * 2.0;
                        while (stepRad <= -Math.PI) stepRad += Math.PI * 2.0;
                        modalPrevAngle = curAng;
                        float sign = (az >= 0.0f) ? -1.0f : 1.0f;
                        modalAccumDeg += Math.toDegrees(stepRad) * sign * sens;
                        deltaDeg = (float) modalAccumDeg;
                    } else {
                        float tLen = (float) Math.hypot(ax, ay);
                        float tx = (tLen > 1e-3f) ? (-ay / tLen) : 1.0f;
                        float ty = (tLen > 1e-3f) ? (ax / tLen) : 0.0f;
                        deltaDeg = (float) ((dx * tx + dy * ty) * 1.15f * sens);
                    }
                    if (snap) deltaDeg = Math.round(deltaDeg / 5.0f) * 5.0f;
                    if (a == 0) bt.rotX = Mth.clamp(modalBackup.rotX + deltaDeg, -180f, 180f);
                    else if (a == 1) bt.rotY = Mth.clamp(modalBackup.rotY + deltaDeg, -180f, 180f);
                    else bt.rotZ = Mth.clamp(modalBackup.rotZ + deltaDeg, -180f, 180f);
                }
            } else {
                Quaternionf qBackup = new Quaternionf()
                    .rotateY((float) Math.toRadians(modalBackup.rotY))
                    .rotateX((float) Math.toRadians(modalBackup.rotX))
                    .rotateZ((float) Math.toRadians(modalBackup.rotZ));
                Quaternionf qNew;
                if (modalAxis == AxisLock.NONE) {
                    float dY = (float) (dx * 0.85f * sens);
                    float dX = (float) (dy * 0.85f * sens);
                    if (snap) {
                        dY = Math.round(dY / 5.0f) * 5.0f;
                        dX = Math.round(dX / 5.0f) * 5.0f;
                    }
                    Vector3f localY = safeNormalize(modalWorldToRotBase.transform(new Vector3f(0, 1, 0)), new Vector3f(0, 1, 0));
                    Vector3f localX = safeNormalize(modalWorldToRotBase.transform(new Vector3f(1, 0, 0)), new Vector3f(1, 0, 0));
                    qNew = new Quaternionf()
                        .fromAxisAngleDeg(localX.x, localX.y, localX.z, dX)
                        .mul(new Quaternionf().fromAxisAngleDeg(localY.x, localY.y, localY.z, dY))
                        .mul(qBackup);
                } else {
                    int a = modalAxis == AxisLock.X ? 0 : (modalAxis == AxisLock.Y ? 1 : 2);
                    float ax = modalRotAxis3D[a][0], ay = modalRotAxis3D[a][1], az = modalRotAxis3D[a][2];
                    float deltaDeg;
                    if (Math.abs(az) >= 0.18f) {
                        double curAng = Math.atan2(my - modalCenter2D[1], mx - modalCenter2D[0]);
                        double stepRad = curAng - modalPrevAngle;
                        while (stepRad > Math.PI) stepRad -= Math.PI * 2.0;
                        while (stepRad <= -Math.PI) stepRad += Math.PI * 2.0;
                        modalPrevAngle = curAng;
                        float sign = (az >= 0.0f) ? -1.0f : 1.0f;
                        modalAccumDeg += Math.toDegrees(stepRad) * sign * sens;
                        deltaDeg = (float) modalAccumDeg;
                    } else {
                        float tLen = (float) Math.hypot(ax, ay);
                        float tx = (tLen > 1e-3f) ? (-ay / tLen) : 1.0f;
                        float ty = (tLen > 1e-3f) ? (ax / tLen) : 0.0f;
                        deltaDeg = (float) ((dx * tx + dy * ty) * 1.15f * sens);
                    }
                    if (snap) deltaDeg = Math.round(deltaDeg / 5.0f) * 5.0f;
                    Vector3f worldAxis = switch (a) {
                        case 0 -> new Vector3f(1, 0, 0);
                        case 1 -> new Vector3f(0, 1, 0);
                        default -> new Vector3f(0, 0, 1);
                    };
                    Vector3f localAxis = safeNormalize(modalWorldToRotBase.transform(new Vector3f(worldAxis)), worldAxis);
                    qNew = new Quaternionf().fromAxisAngleDeg(localAxis.x, localAxis.y, localAxis.z, deltaDeg).mul(qBackup);
                }
                Vector3f euler = decomposeYXZDegrees(qNew);
                bt.rotX = Mth.clamp(euler.x, -180f, 180f);
                bt.rotY = Mth.clamp(euler.y, -180f, 180f);
                bt.rotZ = Mth.clamp(euler.z, -180f, 180f);
            }
        } else if (modalTool == ToolMode.SCALE && !modalEditingOrigin) {
            float ds;
            if (modalAxis != AxisLock.NONE) {
                int a = modalAxis == AxisLock.X ? 0 : (modalAxis == AxisLock.Y ? 1 : 2);
                float ux = modalAxisPerUnit[a][0], uy = modalAxisPerUnit[a][1];
                float len = (float) Math.hypot(ux, uy);
                ds = (len > 1e-3f)
                    ? (float) ((dx * (ux / len) + dy * (uy / len)) / 75.0) * sens
                    : (float) (dx * 0.008f * sens);
            } else {
                double r0 = Math.hypot(modalStartMouseX - modalCenter2D[0], modalStartMouseY - modalCenter2D[1]);
                double r1 = Math.hypot(mx - modalCenter2D[0], my - modalCenter2D[1]);
                ds = (r0 > 8.0) ? (float) ((r1 - r0) / 75.0) * sens : (float) (dx * 0.008f * sens);
            }
            if (snap) ds = Math.round(ds / 0.05f) * 0.05f;
            bt.scale = Mth.clamp(modalBackup.scale + ds, 0.2f, 2.5f);
        }
        syncSliderBoxes();
    }

    private void confirmModalTransform() {
        modalTool = ToolMode.SELECT;
        modalAxis = AxisLock.NONE;
        modalBackup = null;
        modalEditingOrigin = false;
    }

    private void cancelModalTransform() {
        if (modalTool != ToolMode.SELECT && modalBackup != null) {
            var bt = modalEditingOrigin ? ensureEditableOrigin() : ensureSelectedTransform();
            if (bt != null) {
                bt.posX = modalBackup.posX; bt.posY = modalBackup.posY; bt.posZ = modalBackup.posZ;
                bt.rotX = modalBackup.rotX; bt.rotY = modalBackup.rotY; bt.rotZ = modalBackup.rotZ;
                bt.scale = modalBackup.scale;
                syncSliderBoxes();
            }
        }
        modalTool = ToolMode.SELECT;
        modalAxis = AxisLock.NONE;
        modalBackup = null;
        modalEditingOrigin = false;
    }

    @Override
    public void onClose() {
        cancelModalTransform();
        AnimationEditorConfig.save();
        AnimationEditorRuntime.stopEditor();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // Intentionally empty: background is drawn at the start of render() so super.render() never paints over custom panels, folders, 3D view, or timeline!
    }

    /** CRITICAL: Reset OpenGL shader color & lighting cleanly after raw 3D rendering so GUI stays 100% vivid! */
    private static void resetGuiGlState(GuiGraphics g) {
        g.flush();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Lighting.setupFor3DItems();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (modalTool != ToolMode.SELECT) {
            applyModalDelta(mouseX, mouseY);
        } else if (Math.abs(AnimationEditorRuntime.getPlayheadSec() - lastSyncedPlayhead) > 0.005f) {
            syncNearestKeyframeSelection();
        }
        resetGuiGlState(g);
        g.fill(0, 0, this.width, this.height, COL_BG_WINDOW);

        // === TOP BAR ===
        g.fill(0, 0, this.width, TOP_BAR_H, COL_BG_HEADER);
        g.hLine(0, this.width, TOP_BAR_H, COL_BORDER);
        String fullHint = "Tab: Режим  G/R/S  X/Y/Z  ПКМ: Орбіта";
        String shortHint = "Tab  G/R/S  X/Y/Z  ПКМ";
        int availW = this.width - topTabsEndX - 12;
        String hotHint = this.font.width(fullHint) <= availW ? fullHint : (this.font.width(shortHint) <= availW ? shortHint : "");
        if (!hotHint.isEmpty()) {
            g.drawString(this.font, hotHint, this.width - this.font.width(hotHint) - 6, 7, COL_TEXT_DIM, false);
        }

        int panelH = (tlY - 4) - TOP_Y;

        // === 1. LEFT PANEL: Blender Outliner Folder Tree ===
        renderPanelFrame(g, PAD, TOP_Y, LEFT_W, panelH, "Анімації");
        renderLeftOutliner(g, mouseX, mouseY);

        // === 2. CENTER BLENDER 3D VIEWPORT ===
        g.fill(vpX, vpY, vpX + vpW, vpY + vpH, 0xFF1F1F1F);
        g.renderOutline(vpX, vpY, vpW, vpH, COL_BORDER);
        g.fill(vpX + 1, vpY + 1, vpX + vpW - 1, vpY + 20, COL_BG_HEADER);
        g.hLine(vpX + 1, vpX + vpW - 2, vpY + 20, COL_BORDER);

        // Flush GUI batch BEFORE raw 3D rendering, then RESTORE full bright GL state immediately after!
        g.flush();
        g.enableScissor(vpX + 2, vpY + 21, vpX + vpW - 2, vpY + vpH - 2);
        render3DViewportScene(g, partialTick);
        resetGuiGlState(g);
        updateHoverStates(mouseX, mouseY);
        renderViewport2DOverlays(g, mouseX, mouseY);
        g.flush();
        g.disableScissor();
        resetGuiGlState(g);

        // === 3. RIGHT PANEL: Blender Properties / Origin / Bone Outliner ===
        var tr = currentTrack();
        int kfCount = tr != null ? tr.keyframes.size() : 0;
        String rightHdr = switch (rightMode) {
            case BONES -> (editMode == EditMode.OBJECT ? "Об'єкти сцени" : "Ріг Epic Fight (20)");
            case ORIGIN -> "Налашт. Орігіну";
            case TRANSFORM -> String.format(Locale.ROOT, "Точка %d/%d", Math.min(selectedKeyframeIdx + 1, Math.max(1, kfCount)), kfCount);
        };
        renderPanelFrame(g, rightPanelX, TOP_Y, RIGHT_W, panelH, rightHdr);

        if (rightMode == RightMode.BONES) {
            renderRightBoneOutliner(g, mouseX, mouseY);
        } else {
            String tName = AnimationEditorConfig.targetLabel(selectedTarget);
            if (this.font.width(tName) > RIGHT_W - 44) tName = selectedTarget;
            g.drawCenteredString(this.font, tName, rightPanelX + RIGHT_W / 2, TOP_Y + 38,
                rightMode == RightMode.ORIGIN ? 0xFFFFD15C : COL_BLENDER_ORG);
            renderBlenderSliders(g, mouseX, mouseY);
        }

        // === 4. BOTTOM BLENDER DOPE SHEET TIMELINE (100% Bright & Vivid!) ===
        renderDopeSheetTimeline(g, tr);

        resetGuiGlState(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void renderPanelFrame(GuiGraphics g, int x, int y, int w, int h, String title) {
        g.fill(x, y, x + w, y + h, COL_BG_PANEL);
        g.fill(x + 1, y + 1, x + w - 1, y + 15, COL_BG_HEADER);
        g.hLine(x + 1, x + w - 2, y + 15, COL_BORDER);
        g.renderOutline(x, y, w, h, COL_BORDER);
        g.drawString(this.font, title, x + 6, y + 4, COL_TEXT, false);
    }

    /** Blender Outliner-style Folder & Animation list with crisp drawn Folder + Animation icons (NO bulky buttons!). */
    private void renderLeftOutliner(GuiGraphics g, int mouseX, int mouseY) {
        int maxRows = Math.max(1, (leftListBotY - leftListTopY) / TREE_ROW_H);
        treeScroll = Mth.clamp(treeScroll, 0, Math.max(0, visibleTreeRows.size() - maxRows));

        g.enableScissor(PAD + 2, leftListTopY, PAD + LEFT_W - 2, leftListBotY);
        for (int r = 0; r < maxRows && (treeScroll + r) < visibleTreeRows.size(); r++) {
            TreeRow row = visibleTreeRows.get(treeScroll + r);
            int ry = leftListTopY + r * TREE_ROW_H;
            boolean hovered = mouseX >= PAD + 2 && mouseX <= PAD + LEFT_W - 2 && mouseY >= ry && mouseY < ry + TREE_ROW_H;
            int bg = row.selected() ? COL_ROW_SEL : (hovered ? COL_ROW_HOVER : ((r % 2 == 0) ? COL_BG_ROW_A : COL_BG_ROW_B));
            g.fill(PAD + 2, ry, PAD + LEFT_W - 2, ry + TREE_ROW_H, bg);
            if (row.selected()) {
                g.fill(PAD + 2, ry, PAD + 4, ry + TREE_ROW_H, COL_BLENDER_ORG);
            }

            if (row.isFolder()) {
                g.drawString(this.font, row.expanded() ? "▾" : "▸", PAD + 6, ry + 3, COL_TEXT_DIM, false);
                drawFolderIcon(g, PAD + 15, ry + 3, row.expanded());
                String text = trimToWidth(row.label(), LEFT_W - 40);
                g.drawString(this.font, text, PAD + 27, ry + 3, COL_TEXT, false);
                String cnt = String.valueOf(row.count());
                g.drawString(this.font, cnt, PAD + LEFT_W - this.font.width(cnt) - 6, ry + 3, COL_TEXT_DIM, false);
            } else {
                g.vLine(PAD + 11, ry, ry + TREE_ROW_H, 0xFF424242);
                g.hLine(PAD + 11, PAD + 16, ry + TREE_ROW_H / 2, 0xFF424242);
                drawAnimIcon(g, PAD + 18, ry + 3, row.edited());
                String text = trimToWidth(row.label(), LEFT_W - 34);
                g.drawString(this.font, text, PAD + 29, ry + 3, row.selected() ? 0xFFFFFFFF : 0xFFD8D8D8, false);
            }
        }
        g.disableScissor();
    }

    /** Blender Outliner-style Object / Bone list with crisp mini icons! */
    private void renderRightBoneOutliner(GuiGraphics g, int mouseX, int mouseY) {
        var kf = ensureSelectedKeyframe();
        List<String> pool = (editMode == EditMode.OBJECT) ? getObjectModeTargets() : AnimationEditorConfig.ALL_EDITABLE_TARGETS;
        int totalItems = pool.size();
        int maxRows = Math.max(1, (rightListBotY - rightListTopY) / BONE_ROW_H);
        boneListScroll = Mth.clamp(boneListScroll, 0, Math.max(0, totalItems - maxRows));

        g.enableScissor(rightPanelX + 2, rightListTopY, rightPanelX + RIGHT_W - 2, rightListBotY);
        for (int r = 0; r < maxRows && (boneListScroll + r) < totalItems; r++) {
            String key = pool.get(boneListScroll + r);
            int ry = rightListTopY + r * BONE_ROW_H;
            boolean sel = key.equals(selectedTarget);
            boolean edited = kf != null && kf.hasTargetKey(key);
            boolean hovered = mouseX >= rightPanelX + 2 && mouseX <= rightPanelX + RIGHT_W - 2 && mouseY >= ry && mouseY < ry + BONE_ROW_H;
            int bg = sel ? COL_ROW_SEL : (hovered ? COL_ROW_HOVER : ((r % 2 == 0) ? COL_BG_ROW_A : COL_BG_ROW_B));
            g.fill(rightPanelX + 2, ry, rightPanelX + RIGHT_W - 2, ry + BONE_ROW_H, bg);
            if (sel) {
                g.fill(rightPanelX + 2, ry, rightPanelX + 4, ry + BONE_ROW_H, COL_BLENDER_ORG);
            }
            boolean isWeapon = AnimationEditorConfig.WEAPON_R_KEY.equals(key) || AnimationEditorConfig.WEAPON_L_KEY.equals(key);
            boolean isRoot = "Root".equals(key);
            if (editMode == EditMode.OBJECT || isRoot) {
                drawObjectCubeIcon(g, rightPanelX + 7, ry + 3, sel ? COL_BLENDER_ORG : (isWeapon ? COL_BLENDER_BLU : 0xFFE8B75B));
            } else {
                drawBoneIcon(g, rightPanelX + 7, ry + 3, isWeapon ? COL_BLENDER_BLU : (sel ? 0xFF00F0FF : 0xFF7AE582));
            }
            String displayName = (editMode == EditMode.OBJECT && isRoot)
                ? (dummyMode ? "Персонаж (Болванка)" : "Персонаж (Гравець)")
                : AnimationEditorConfig.targetLabel(key);
            String lbl = trimToWidth(displayName, RIGHT_W - 30);
            g.drawString(this.font, lbl, rightPanelX + 19, ry + 3, sel ? 0xFFFFFFFF : COL_TEXT, false);
            if (edited) {
                drawDiamond(g, rightPanelX + RIGHT_W - 9, ry + BONE_ROW_H / 2, 3, COL_BLENDER_ORG);
            }
        }
        g.disableScissor();
    }

    private static void drawObjectCubeIcon(GuiGraphics g, int x, int y, int col) {
        g.renderOutline(x + 1, y + 1, 7, 7, col);
        g.fill(x + 3, y + 3, x + 6, y + 6, col);
    }

    /** Clean Blender-style RGB axis-coded horizontal sliders (high visibility, crisp value bars!). */
    private void renderBlenderSliders(GuiGraphics g, int mouseX, int mouseY) {
        for (int i = 0; i < sliders.size(); i++) {
            SliderRow s = sliders.get(i);
            boolean hovered = mouseX >= s.barX() && mouseX <= s.barX() + s.barW() && mouseY >= s.barY() && mouseY <= s.barY() + s.barH();
            boolean active = (i == activeSliderIdx);

            // Left RGB axis stripe (Red X / Green Y / Blue Z just like Blender!)
            g.fill(s.rowX(), s.barY(), s.rowX() + 3, s.barY() + s.barH(), s.axisColor());

            // Slider pill backdrop
            g.fill(s.barX(), s.barY(), s.barX() + s.barW(), s.barY() + s.barH(), active ? 0xFF3E3E3E : (hovered ? 0xFF363636 : 0xFF2D2D2D));

            // Bright Blender value fill bar
            float val = s.getter().get();
            float norm = Mth.clamp((val - s.min()) / Math.max(1e-4f, s.max() - s.min()), 0.0f, 1.0f);
            int fillW = Math.round(norm * (s.barW() - 2));
            int fillCol = (0xAA000000 | (s.axisColor() & 0x00FFFFFF));
            g.fill(s.barX() + 1, s.barY() + 1, s.barX() + 1 + fillW, s.barY() + s.barH() - 1, fillCol);

            // Subtle white knob line drawn BEFORE label so text is always crisp and readable
            int kx = s.barX() + 1 + fillW;
            g.fill(kx - 1, s.barY(), kx + 1, s.barY() + s.barH(), active ? 0xFFFFFFFF : 0xCCFFFFFF);
            g.renderOutline(s.barX(), s.barY(), s.barW(), s.barH(), active ? COL_BLENDER_ORG : COL_BORDER_HI);

            // Crisp white label right inside the slider bar (exact Blender style!)
            g.drawString(this.font, s.label(), s.barX() + 4, s.barY() + 2, 0xFFFFFFFF, true);

            // Crisp dark numeric EditBox slot
            g.fill(s.boxX(), s.boxY(), s.boxX() + s.boxW(), s.boxY() + s.boxH(), 0xFF1A1A1A);
            g.renderOutline(s.boxX(), s.boxY(), s.boxW(), s.boxH(), COL_BORDER_HI);
        }
    }

    private static void drawFolderIcon(GuiGraphics g, int x, int y, boolean open) {
        g.fill(x, y, x + 4, y + 2, COL_FOLDER_ICON);
        g.fill(x, y + 1, x + 9, y + 8, open ? 0xFFF2C96B : COL_FOLDER_ICON);
        g.fill(x + 1, y + 3, x + 8, y + 7, open ? 0xFFCC993D : 0xFFB88732);
    }

    private static void drawAnimIcon(GuiGraphics g, int x, int y, boolean edited) {
        int c = edited ? COL_BLENDER_ORG : COL_ANIM_ICON;
        drawDiamond(g, x + 4, y + 4, 3, c);
        g.fill(x + 3, y + 3, x + 6, y + 6, 0xFFFFFFFF);
    }

    private static void drawBoneIcon(GuiGraphics g, int x, int y, int col) {
        g.fill(x + 1, y + 5, x + 4, y + 8, col);
        g.fill(x + 3, y + 3, x + 6, y + 6, col);
        g.fill(x + 5, y + 1, x + 8, y + 4, col);
    }

    private String trimToWidth(String s, int maxW) {
        if (this.font.width(s) <= maxW) return s;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            sb.append(s.charAt(i));
            if (this.font.width(sb + "…") > maxW) {
                sb.setLength(Math.max(0, sb.length() - 1));
                break;
            }
        }
        return sb + "…";
    }

    private void render3DViewportScene(GuiGraphics g, float partialTick) {
        g.fillGradient(vpX + 2, vpY + 21, vpX + vpW - 2, vpY + vpH - 2, 0xFF333333, 0xFF222222);
        g.flush();
        if (minecraft == null || minecraft.player == null) return;

        float cx = vpX + vpW * 0.5f + camPanX;
        float cy = vpY + 21 + (vpH - 23) * 0.78f + camPanY;

        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(cx, cy, 200.0f);
        ps.scale(camZoom, -camZoom, camZoom);
        ps.mulPose(Axis.XP.rotationDegrees(camPitch));
        ps.mulPose(Axis.YP.rotationDegrees(camYaw));

        lastViewMat.set(ps.last().pose());

        renderBlenderFloorGrid(ps);

        var p = minecraft.player;
        ItemStack oldMain = p.getItemBySlot(EquipmentSlot.MAINHAND);
        ItemStack oldOff = p.getItemBySlot(EquipmentSlot.OFFHAND);
        ItemStack oldHead = p.getItemBySlot(EquipmentSlot.HEAD);
        ItemStack oldChest = p.getItemBySlot(EquipmentSlot.CHEST);
        ItemStack oldLegs = p.getItemBySlot(EquipmentSlot.LEGS);
        ItemStack oldFeet = p.getItemBySlot(EquipmentSlot.FEET);
        float oldYBody = p.yBodyRot, oldYBodyO = p.yBodyRotO;
        float oldYRot = p.getYRot(), oldYRotO = p.yRotO;
        float oldHeadY = p.yHeadRot, oldHeadYO = p.yHeadRotO;
        float oldXRot = p.getXRot(), oldXRotO = p.xRotO;

        joint3DPos.clear();
        jointScreenPos.clear();
        jointPreScreenMat.clear();
        jointPostScreenMat.clear();
        selectableObjects3D.clear();
        AnimationEditorRuntime.clearCapturedViewportWeapons();
        lastThrownTridentPos = null;
        hasCharCenter3D = false;
        hasValidGizmoCenter = false;

        LocalPlayerPatch savedPatch = null;
        float oldPatchYRot = 0.0f, oldPatchYRotO = 0.0f;
        boolean hadPatch = false;

        try {
            var folder = currentFolder();
            ItemStack previewMain = folder != null && folder.mainHandPreview() != null ? folder.mainHandPreview().get() : ItemStack.EMPTY;
            ItemStack previewOff = folder != null && folder.offHandPreview() != null ? folder.offHandPreview().get() : ItemStack.EMPTY;
            p.setItemSlot(EquipmentSlot.MAINHAND, previewMain);
            p.setItemSlot(EquipmentSlot.OFFHAND, previewOff);
            if (dummyMode) {
                p.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
            }
            p.yBodyRot = 0.0f; p.yBodyRotO = 0.0f;
            p.setYRot(0.0f); p.yRotO = 0.0f;
            p.yHeadRot = 0.0f; p.yHeadRotO = 0.0f;
            p.setXRot(0.0f); p.xRotO = 0.0f;

            AnimationEditorRuntime.setRenderingViewport(true);
            Lighting.setupForEntityInInventory();
            RenderSystem.enableDepthTest();
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            MultiBufferSource.BufferSource buf = minecraft.renderBuffers().bufferSource();

            boolean renderedEf = false;
            if (ModList.get().isLoaded("epicfight")) {
                try {
                    var patch = EpicFightCapabilities.getEntityPatch(p, LocalPlayerPatch.class);
                    var vanillaRenderer = minecraft.getEntityRenderDispatcher().getRenderer(p);
                    if (patch != null && vanillaRenderer != null) {
                        savedPatch = patch;
                        oldPatchYRot = patch.getYRot();
                        oldPatchYRotO = patch.getYRotO();
                        hadPatch = true;
                        patch.setYRot(0.0f);
                        patch.setYRotO(0.0f);

                        RenderEngine.getInstance().renderEntityArmatureModel(p, patch, vanillaRenderer, buf, ps, LightTexture.FULL_BRIGHT, 1.0f);
                        renderedEf = true;

                        Armature arm = patch.getArmature();
                        Pose pose = patch.getClientAnimator().getPose(1.0f, true);
                        OpenMatrix4f modelMat = patch.getModelMatrix(1.0f);
                        if (arm != null && pose != null && modelMat != null) {
                            Map<String, OpenMatrix4f> rawBound = new HashMap<>();
                            Map<String, Joint> jointObjs = new HashMap<>();
                            for (String jName : AnimationEditorConfig.ALL_EDITABLE_TARGETS) {
                                if (AnimationEditorConfig.WEAPON_R_KEY.equals(jName) || AnimationEditorConfig.WEAPON_L_KEY.equals(jName)) continue;
                                Joint j = arm.searchJointByName(jName);
                                if (j != null) {
                                    OpenMatrix4f jm = arm.getBoundTransformFor(pose, j);
                                    rawBound.put(jName, jm);
                                    jointObjs.put(jName, j);
                                    OpenMatrix4f wm = OpenMatrix4f.mul(modelMat, jm, null);
                                    // Match PatchedEntityRenderer's 180-deg Y rotation before modelMat
                                    Vector3f v3 = new Vector3f(-wm.m30, wm.m31, -wm.m32);
                                    joint3DPos.put(jName, v3);
                                    jointScreenPos.put(jName, project3D(v3));
                                    jointPostScreenMat.put(jName, new Matrix4f(lastViewMat).mul(toJoml180Y(wm)));
                                }
                            }
                            for (var je : jointObjs.entrySet()) {
                                String jName = je.getKey();
                                String pName = BONE_PARENT.get(jName);
                                OpenMatrix4f parentBound = (pName != null && rawBound.containsKey(pName)) ? rawBound.get(pName) : new OpenMatrix4f();
                                OpenMatrix4f preLocal = OpenMatrix4f.mul(parentBound, je.getValue().getLocalTransform(), null);
                                OpenMatrix4f preWm = OpenMatrix4f.mul(modelMat, preLocal, null);
                                jointPreScreenMat.put(jName, new Matrix4f(lastViewMat).mul(toJoml180Y(preWm)));
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            if (!renderedEf) {
                minecraft.getEntityRenderDispatcher().render(p, 0.0, 0.0, 0.0, 0.0f, 1.0f, ps, buf, LightTexture.FULL_BRIGHT);
            }

            if (AnimationEditorRuntime.isPreviewTridentLaunched()) {
                renderSynchronizedThrownTrident(ps, buf);
            }

            buf.endBatch();

            // True pixel-exact GPU silhouette outlines (hugs the real trident / weapon / character mesh 1:1!)
            if (editMode == EditMode.OBJECT && hoveredObject != null && !hoveredObject.equals(selectedTarget)) {
                renderPixelSilhouetteForTarget(hoveredObject, buf, savedPatch, p, 1.2f, 0xFF70E0FF);
            }
            if (editMode == EditMode.OBJECT) {
                renderPixelSilhouetteForTarget(selectedTarget, buf, savedPatch, p, 1.8f, COL_BLENDER_ORG);
            } else {
                // In Pose Mode, outline hovered/selected weapons (bones already have octahedral outlines)
                if (hoveredObject != null && !hoveredObject.equals(selectedTarget) && !"Root".equals(hoveredObject)) {
                    renderPixelSilhouetteForTarget(hoveredObject, buf, savedPatch, p, 1.2f, 0xFF70E0FF);
                }
                if (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget)
                        || AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget)) {
                    renderPixelSilhouetteForTarget(selectedTarget, buf, savedPatch, p, 1.8f, COL_BLENDER_ORG);
                }
            }

            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        } finally {
            AnimationEditorRuntime.setRenderingViewport(false);
            if (hadPatch && savedPatch != null) {
                savedPatch.setYRot(oldPatchYRot);
                savedPatch.setYRotO(oldPatchYRotO);
            }
            p.setItemSlot(EquipmentSlot.MAINHAND, oldMain);
            p.setItemSlot(EquipmentSlot.OFFHAND, oldOff);
            if (dummyMode) {
                p.setItemSlot(EquipmentSlot.HEAD, oldHead);
                p.setItemSlot(EquipmentSlot.CHEST, oldChest);
                p.setItemSlot(EquipmentSlot.LEGS, oldLegs);
                p.setItemSlot(EquipmentSlot.FEET, oldFeet);
            }
            p.yBodyRot = oldYBody; p.yBodyRotO = oldYBodyO;
            p.setYRot(oldYRot); p.yRotO = oldYRotO;
            p.yHeadRot = oldHeadY; p.yHeadRotO = oldHeadYO;
            p.setXRot(oldXRot); p.xRotO = oldXRotO;
        }

        buildSelectableObjects3D();
        ps.popPose();
    }

    private void buildSelectableObjects3D() {
        // 1) Character / Dummy clean 2D silhouette convex hull ("Root")
        List<float[]> charPts = new ArrayList<>();
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        int count = 0;
        for (var e : joint3DPos.entrySet()) {
            String k = e.getKey();
            if ("Tool_R".equals(k) || "Tool_L".equals(k)) continue;
            Vector3f v = e.getValue();
            if (v.x < minX) minX = v.x;
            if (v.y < minY) minY = v.y;
            if (v.z < minZ) minZ = v.z;
            if (v.x > maxX) maxX = v.x;
            if (v.y > maxY) maxY = v.y;
            if (v.z > maxZ) maxZ = v.z;
            count++;
            float r = "Head".equals(k) ? 0.24f : (("Chest".equals(k) || "Torso".equals(k)) ? 0.24f : 0.14f);
            float yTop = "Head".equals(k) ? 0.42f : r;
            float yBot = ("Leg_R".equals(k) || "Leg_L".equals(k) || "Knee_R".equals(k) || "Knee_L".equals(k)) ? 0.24f : r;
            charPts.add(project3D(new Vector3f(v.x - r, v.y - yBot, v.z)));
            charPts.add(project3D(new Vector3f(v.x + r, v.y - yBot, v.z)));
            charPts.add(project3D(new Vector3f(v.x - r, v.y + yTop, v.z)));
            charPts.add(project3D(new Vector3f(v.x + r, v.y + yTop, v.z)));
            charPts.add(project3D(new Vector3f(v.x, v.y - yBot, v.z - r)));
            charPts.add(project3D(new Vector3f(v.x, v.y - yBot, v.z + r)));
            charPts.add(project3D(new Vector3f(v.x, v.y + yTop, v.z - r)));
            charPts.add(project3D(new Vector3f(v.x, v.y + yTop, v.z + r)));
        }
        Vector3f cCenter;
        if (count > 0) {
            cCenter = new Vector3f((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f);
        } else {
            cCenter = new Vector3f(0.0f, 0.95f, 0.0f);
            float[] fallbackXs = {-0.38f, 0.38f};
            float[] fallbackYs = {0.0f, 1.88f};
            float[] fallbackZs = {-0.24f, 0.24f};
            for (float fx : fallbackXs) for (float fy : fallbackYs) for (float fz : fallbackZs) {
                charPts.add(project3D(new Vector3f(fx, fy, fz)));
            }
        }
        charCenter3D.set(cCenter);
        hasCharCenter3D = true;
        selectableObjects3D.add(createOutline2D("Root", dummyMode ? "Персонаж (Болванка)" : "Персонаж (Гравець)", cCenter, charPts, 3.0f));

        // 2) Right-hand weapon hit-test box (projected through real captured weapon matrix when available!)
        var folder = currentFolder();
        var tr = currentTrack();
        var liveKf = tr != null ? tr.sample(AnimationEditorRuntime.getPlayheadSec()) : null;
        if (folder != null && folder.mainHandPreview() != null && !folder.mainHandPreview().get().isEmpty()) {
            var capR = AnimationEditorRuntime.getCapturedViewportWeapon(InteractionHand.MAIN_HAND);
            List<float[]> wPts = new ArrayList<>();
            Vector3f wp = lastThrownTridentPos != null
                ? new Vector3f(lastThrownTridentPos)
                : new Vector3f(joint3DPos.getOrDefault("Tool_R", new Vector3f(0.38f, 1.05f, 0.20f)));
            if (capR != null) {
                Matrix4f wm = capR.screenPoseMatrix();
                for (float lx : new float[]{-0.35f, 0.35f}) {
                    for (float ly : new float[]{-0.85f, 1.15f}) {
                        for (float lz : new float[]{-0.25f, 0.25f}) {
                            Vector4f q = wm.transform(new Vector4f(lx, ly, lz, 1.0f));
                            wPts.add(new float[]{q.x, q.y});
                        }
                    }
                }
            } else {
                var wBt = liveKf != null ? liveKf.getIfPresent(AnimationEditorConfig.WEAPON_R_KEY) : null;
                float sc = wBt != null ? Mth.clamp(wBt.scale, 0.5f, 2.2f) : 1.0f;
                float r = 0.28f * sc;
                wPts.add(project3D(new Vector3f(wp.x - r, wp.y - r, wp.z - r)));
                wPts.add(project3D(new Vector3f(wp.x + r, wp.y + r, wp.z + r)));
            }
            selectableObjects3D.add(createOutline2D(AnimationEditorConfig.WEAPON_R_KEY, "Зброя (Права)", wp, wPts, 2.0f));
        }

        // 3) Left-hand weapon hit-test box
        if (folder != null && folder.offHandPreview() != null && !folder.offHandPreview().get().isEmpty()) {
            var capL = AnimationEditorRuntime.getCapturedViewportWeapon(InteractionHand.OFF_HAND);
            List<float[]> wPts = new ArrayList<>();
            Vector3f wp = new Vector3f(joint3DPos.getOrDefault("Tool_L", new Vector3f(-0.38f, 1.05f, 0.20f)));
            if (capL != null) {
                Matrix4f wm = capL.screenPoseMatrix();
                for (float lx : new float[]{-0.35f, 0.35f}) {
                    for (float ly : new float[]{-0.85f, 1.15f}) {
                        for (float lz : new float[]{-0.25f, 0.25f}) {
                            Vector4f q = wm.transform(new Vector4f(lx, ly, lz, 1.0f));
                            wPts.add(new float[]{q.x, q.y});
                        }
                    }
                }
            } else {
                var wBt = liveKf != null ? liveKf.getIfPresent(AnimationEditorConfig.WEAPON_L_KEY) : null;
                float sc = wBt != null ? Mth.clamp(wBt.scale, 0.5f, 2.2f) : 1.0f;
                float r = 0.24f * sc;
                wPts.add(project3D(new Vector3f(wp.x - r, wp.y - r, wp.z - r)));
                wPts.add(project3D(new Vector3f(wp.x + r, wp.y + r, wp.z + r)));
            }
            selectableObjects3D.add(createOutline2D(AnimationEditorConfig.WEAPON_L_KEY, "Зброя (Ліва)", wp, wPts, 2.0f));
        }
    }

    private void renderPixelSilhouetteForTarget(
        String targetKey,
        MultiBufferSource.BufferSource buf,
        LocalPlayerPatch patch,
        net.minecraft.world.entity.player.Player p,
        float radiusPx,
        int argb
    ) {
        if (minecraft == null || targetKey == null) return;
        if ("Root".equals(targetKey) && patch != null) {
            ItemStack curMain = p.getItemBySlot(EquipmentSlot.MAINHAND);
            ItemStack curOff = p.getItemBySlot(EquipmentSlot.OFFHAND);
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            try {
                ViewportSilhouetteRenderer.renderCharacterSilhouette(minecraft, buf, patch, lastViewMat, radiusPx, argb);
            } finally {
                p.setItemSlot(EquipmentSlot.MAINHAND, curMain);
                p.setItemSlot(EquipmentSlot.OFFHAND, curOff);
            }
        } else if (AnimationEditorConfig.WEAPON_R_KEY.equals(targetKey)) {
            var cap = AnimationEditorRuntime.getCapturedViewportWeapon(InteractionHand.MAIN_HAND);
            if (cap != null) {
                ViewportSilhouetteRenderer.renderWeaponSilhouette(minecraft, buf, cap, radiusPx, argb);
            }
        } else if (AnimationEditorConfig.WEAPON_L_KEY.equals(targetKey)) {
            var cap = AnimationEditorRuntime.getCapturedViewportWeapon(InteractionHand.OFF_HAND);
            if (cap != null) {
                ViewportSilhouetteRenderer.renderWeaponSilhouette(minecraft, buf, cap, radiusPx, argb);
            }
        }
    }

    private SelectableOutline2D createOutline2D(String key, String name, Vector3f center, List<float[]> rawPts, float padPx) {
        List<float[]> hull = expandPolygonOutward(computeConvexHull(rawPts), padPx);
        float minX2 = Float.MAX_VALUE, minY2 = Float.MAX_VALUE, maxX2 = -Float.MAX_VALUE, maxY2 = -Float.MAX_VALUE;
        for (float[] p : hull) {
            if (p[0] < minX2) minX2 = p[0];
            if (p[1] < minY2) minY2 = p[1];
            if (p[0] > maxX2) maxX2 = p[0];
            if (p[1] > maxY2) maxY2 = p[1];
        }
        float area = Math.max(1.0f, (maxX2 - minX2) * (maxY2 - minY2));
        return new SelectableOutline2D(key, name, center, hull, minX2, minY2, maxX2, maxY2, area);
    }

    private static List<float[]> computeConvexHull(List<float[]> input) {
        if (input.size() <= 3) return new ArrayList<>(input);
        List<float[]> pts = new ArrayList<>(input);
        pts.sort((a, b) -> {
            int cx = Float.compare(a[0], b[0]);
            return cx != 0 ? cx : Float.compare(a[1], b[1]);
        });
        List<float[]> lower = new ArrayList<>();
        for (float[] p : pts) {
            while (lower.size() >= 2 && cross2D(lower.get(lower.size() - 2), lower.get(lower.size() - 1), p) <= 0.0f) {
                lower.remove(lower.size() - 1);
            }
            lower.add(p);
        }
        List<float[]> upper = new ArrayList<>();
        for (int i = pts.size() - 1; i >= 0; i--) {
            float[] p = pts.get(i);
            while (upper.size() >= 2 && cross2D(upper.get(upper.size() - 2), upper.get(upper.size() - 1), p) <= 0.0f) {
                upper.remove(upper.size() - 1);
            }
            upper.add(p);
        }
        lower.remove(lower.size() - 1);
        upper.remove(upper.size() - 1);
        lower.addAll(upper);
        return lower;
    }

    private static float cross2D(float[] o, float[] a, float[] b) {
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
    }

    private static List<float[]> expandPolygonOutward(List<float[]> poly, float padPx) {
        if (poly.isEmpty() || padPx <= 0.0f) return poly;
        float cx = 0.0f, cy = 0.0f;
        for (float[] p : poly) { cx += p[0]; cy += p[1]; }
        cx /= poly.size();
        cy /= poly.size();
        List<float[]> out = new ArrayList<>(poly.size());
        for (float[] p : poly) {
            float dx = p[0] - cx, dy = p[1] - cy;
            float len = (float) Math.hypot(dx, dy);
            if (len > 1e-3f) out.add(new float[]{p[0] + (dx / len) * padPx, p[1] + (dy / len) * padPx});
            else out.add(new float[]{p[0], p[1]});
        }
        return out;
    }

    private void drawPolygonOutline2D(GuiGraphics g, List<float[]> poly, float thickness, int argb) {
        int n = poly.size();
        if (n < 2) return;
        for (int i = 0; i < n; i++) {
            float[] a = poly.get(i);
            float[] b = poly.get((i + 1) % n);
            drawThickLine2D(g, a[0], a[1], b[0], b[1], thickness, argb);
        }
    }

    private void renderSynchronizedThrownTrident(PoseStack ps, MultiBufferSource.BufferSource buf) {
        if (minecraft == null) return;
        float flightT = Math.max(0.0f, AnimationEditorRuntime.getPlayheadSec() - AnimationEditorRuntime.getTridentLaunchTime());
        Vector3f hand = joint3DPos.getOrDefault("Tool_R", new Vector3f(-0.35f, 1.35f, 0.25f));
        float dist = Math.min(4.2f, 0.35f + flightT * 7.2f);
        Vector3f triPos = new Vector3f(hand.x, hand.y, hand.z + dist);
        lastThrownTridentPos = new Vector3f(triPos);

        ps.pushPose();
        ps.translate(triPos.x, triPos.y, triPos.z);
        ps.mulPose(Axis.XP.rotationDegrees(-90.0f));
        AnimationEditorRuntime.captureWeaponPreOverride(InteractionHand.MAIN_HAND, ps);
        var tr = currentTrack();
        if (tr != null) {
            var kf = tr.sample(AnimationEditorRuntime.getPlayheadSec());
            var bt = kf != null ? kf.getIfPresent(AnimationEditorConfig.WEAPON_R_KEY) : null;
            if (bt != null && bt.isNonZero()) {
                bt.applyToPoseStackWithOrigin(ps, tr.getOriginIfPresent(AnimationEditorConfig.WEAPON_R_KEY));
            }
        }
        ItemStack thrownStack = new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get());
        AnimationEditorRuntime.captureViewportWeapon(InteractionHand.MAIN_HAND, thrownStack, ItemDisplayContext.NONE, ps);
        minecraft.getItemRenderer().renderStatic(
            thrownStack,
            ItemDisplayContext.NONE,
            LightTexture.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY,
            ps,
            buf,
            minecraft.level,
            0
        );
        ps.popPose();

        // Translucent blue-cyan slime tether
        Vector3f butt = new Vector3f(triPos.x, triPos.y, triPos.z - 0.85f);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = ps.last().pose();
        float hw = 0.045f;
        int segs = 8;
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            float ax = Mth.lerp(t0, hand.x, butt.x);
            float ay = Mth.lerp(t0, hand.y, butt.y) - (float) Math.sin(t0 * Math.PI) * 0.12f;
            float az = Mth.lerp(t0, hand.z, butt.z);
            float bx = Mth.lerp(t1, hand.x, butt.x);
            float by = Mth.lerp(t1, hand.y, butt.y) - (float) Math.sin(t1 * Math.PI) * 0.12f;
            float bz = Mth.lerp(t1, hand.z, butt.z);
            bb.addVertex(m, ax - hw, ay, az).setColor(70, 200, 255, 220);
            bb.addVertex(m, ax + hw, ay, az).setColor(70, 200, 255, 220);
            bb.addVertex(m, bx + hw, by, bz).setColor(70, 200, 255, 220);
            bb.addVertex(m, bx - hw, by, bz).setColor(70, 200, 255, 220);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void renderBlenderFloorGrid(PoseStack ps) {
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = ps.last().pose();
        int half = 5;
        float step = 0.5f;
        float span = half * step;
        for (int i = -half; i <= half; i++) {
            float p = i * step;
            boolean isAxis = (i == 0);
            int rx = isAxis ? 240 : 105, gx = isAxis ? 75 : 105, bx = isAxis ? 85 : 105, ax = isAxis ? 235 : 120;
            bb.addVertex(m, -span, 0.0f, p).setColor(rx, gx, bx, ax);
            bb.addVertex(m, span, 0.0f, p).setColor(rx, gx, bx, ax);
            int rz = isAxis ? 75 : 105, gz = isAxis ? 165 : 105, bz = isAxis ? 255 : 105, az = isAxis ? 235 : 120;
            bb.addVertex(m, p, 0.0f, -span).setColor(rz, gz, bz, az);
            bb.addVertex(m, p, 0.0f, span).setColor(rz, gz, bz, az);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private float[] project3D(Vector3f v) {
        Vector4f p = lastViewMat.transform(new Vector4f(v.x, v.y, v.z, 1.0f));
        return new float[]{p.x, p.y};
    }

    private void updateHoverStates(int mouseX, int mouseY) {
        hoveredGizmoAxis = -1;
        hoveredBone = null;
        hoveredObject = null;
        if (!isInsideViewport(mouseX, mouseY)) return;

        // 1) Check gizmo hover first (tips + shafts/rings!)
        if (hasValidGizmoCenter && toolMode != ToolMode.SELECT && !(rightMode == RightMode.ORIGIN && toolMode == ToolMode.SCALE)) {
            if (toolMode == ToolMode.ROTATE) {
                double bestD = 7.5;
                for (int a = 0; a < 3; a++) {
                    var pts = rotateRingPts[a];
                    for (int s = 0; s + 1 < pts.size(); s++) {
                        double d = distToSegment(mouseX, mouseY, pts.get(s)[0], pts.get(s)[1], pts.get(s + 1)[0], pts.get(s + 1)[1]);
                        if (d < bestD) { bestD = d; hoveredGizmoAxis = a; }
                    }
                }
            } else {
                double bestD = 9.0;
                for (int a = 0; a < 3; a++) {
                    double dt = Math.hypot(mouseX - gizmoTip2D[a][0], mouseY - gizmoTip2D[a][1]);
                    double ds = distToSegment(mouseX, mouseY, gizmoCenter2D[0], gizmoCenter2D[1], gizmoTip2D[a][0], gizmoTip2D[a][1]);
                    double d = Math.min(dt, ds);
                    if (d < bestD) { bestD = d; hoveredGizmoAxis = a; }
                }
            }
        }
        if (hoveredGizmoAxis >= 0) return;

        if (editMode == EditMode.POSE) {
            // 2a) Check octahedral bone body & joint hover
            double bestD = 10.0;
            for (String[] chain : BONE_CHAINS) {
                float[] a = jointScreenPos.get(chain[0]);
                float[] b = jointScreenPos.get(chain[1]);
                if (a != null && b != null) {
                    double d = distToSegment(mouseX, mouseY, a[0], a[1], b[0], b[1]);
                    if (d < bestD) { bestD = d; hoveredBone = chain[1]; }
                }
            }
            for (var e : jointScreenPos.entrySet()) {
                double d = Math.hypot(mouseX - e.getValue()[0], mouseY - e.getValue()[1]);
                if (d < bestD) { bestD = d; hoveredBone = e.getKey(); }
            }
            if (hoveredBone != null) return;

            // 2b) Allow clicking 3D weapon outlines even while in Pose Mode
            float bestArea = Float.MAX_VALUE;
            for (SelectableOutline2D obj : selectableObjects3D) {
                if ("Root".equals(obj.targetKey())) continue;
                if (mouseX >= obj.minX2D() - 4 && mouseX <= obj.maxX2D() + 4
                        && mouseY >= obj.minY2D() - 4 && mouseY <= obj.maxY2D() + 4
                        && obj.area2D() < bestArea) {
                    bestArea = obj.area2D();
                    hoveredObject = obj.targetKey();
                }
            }
        } else {
            // Object Mode: pick smallest silhouette outline under cursor (weapons before character body)
            float bestArea = Float.MAX_VALUE;
            for (SelectableOutline2D obj : selectableObjects3D) {
                if (mouseX >= obj.minX2D() - 3 && mouseX <= obj.maxX2D() + 3
                        && mouseY >= obj.minY2D() - 3 && mouseY <= obj.maxY2D() + 3
                        && obj.area2D() < bestArea) {
                    bestArea = obj.area2D();
                    hoveredObject = obj.targetKey();
                }
            }
        }
    }

    private SelectableOutline2D findSelectableBox(String key) {
        for (SelectableOutline2D obj : selectableObjects3D) {
            if (obj.targetKey().equals(key)) return obj;
        }
        return null;
    }

    private void renderViewport2DOverlays(GuiGraphics g, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableDepthTest();
        var kf = ensureSelectedKeyframe();

        // 1) Pixel-exact GPU silhouette outlines are rendered directly in render3DViewportScene()!
        //    In POSE mode, overlay clean Blender Octahedral Bones on top.
        if (editMode == EditMode.POSE) {
            if (!jointScreenPos.isEmpty()) {
                for (String[] chain : BONE_CHAINS) {
                    float[] head = jointScreenPos.get(chain[0]);
                    float[] tail = jointScreenPos.get(chain[1]);
                    if (head == null || tail == null) continue;
                    String boneName = chain[1];
                    boolean sel = boneName.equals(selectedTarget)
                        || (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) && "Tool_R".equals(boneName))
                        || (AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget) && "Tool_L".equals(boneName));
                    boolean hov = boneName.equals(hoveredBone);
                    boolean keyed = kf != null && kf.hasTargetOffset(boneName);

                    if (sel) {
                        drawBlenderOctahedralBoneOutline(g, head[0], head[1], tail[0], tail[1], 2.2f, COL_BLENDER_ORG);
                        drawBlenderOctahedralBone(g, head[0], head[1], tail[0], tail[1], 0x88FF9900, 0xFFFFB74D);
                    } else if (hov) {
                        drawBlenderOctahedralBone(g, head[0], head[1], tail[0], tail[1], 0x6666D9FF, 0xFF9CEEFF);
                    } else {
                        int fillCol = keyed ? 0x66E8C24A : 0x44B8C4D0;
                        int edgeCol = keyed ? 0xDDFFDF73 : 0xBBF0F4F8;
                        drawBlenderOctahedralBone(g, head[0], head[1], tail[0], tail[1], fillCol, edgeCol);
                    }
                }
                for (var e : jointScreenPos.entrySet()) {
                    String jName = e.getKey();
                    float[] p = e.getValue();
                    boolean sel = jName.equals(selectedTarget)
                        || (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) && "Tool_R".equals(jName))
                        || (AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget) && "Tool_L".equals(jName));
                    boolean hov = jName.equals(hoveredBone);
                    int r = sel ? 3 : (hov ? 3 : 2);
                    int fill = sel ? COL_BLENDER_ORG : (hov ? 0xFF8CEEFF : 0xFFE6ECF2);
                    if (sel) {
                        drawCircleOutline2D(g, p[0], p[1], r + 2.0f, 1.2f, COL_BLENDER_ORG);
                    }
                    drawFilledCircle2D(g, p[0], p[1], r + 0.8f, 0xAA181818);
                    drawFilledCircle2D(g, p[0], p[1], r, fill);
                }
            }
        }

        // 2) Configurable Origin (0°) & Gizmo (Origin Axes OR Static Global World Axes!)
        Matrix4f gizPre = new Matrix4f();
        Matrix4f gizPost = new Matrix4f();
        float[] c2 = new float[2];
        if (resolveGizmoMatrices(gizPre, gizPost, c2)) {
            hasValidGizmoCenter = true;

            var originBt = getOriginForDisplay();
            boolean hasCustomOrigin = originBt.isNonZero();
            var liveBt = getLiveTransformForDisplay();

            Matrix4f invView = new Matrix4f(lastViewMat).invert();
            Matrix4f preWorld = new Matrix4f(invView).mul(gizPre);
            gizmoPreWorldRot.set(extractOrthonormal3x3(preWorld));

            Matrix4f effPre = new Matrix4f(gizPre);
            if (hasCustomOrigin) {
                originBt.applyOriginForwardToMatrix(effPre);
            }

            // Pivot placement: Origin frame itself in ORIGIN mode, or animated Origin pivot in TRANSFORM mode
            boolean editingOriginNow = (rightMode == RightMode.ORIGIN);
            if (editingOriginNow) {
                gizmoCenter2D[0] = effPre.m30();
                gizmoCenter2D[1] = effPre.m31();
            } else if ("Root".equals(selectedTarget) && editMode == EditMode.OBJECT) {
                gizmoCenter2D[0] = c2[0];
                gizmoCenter2D[1] = c2[1];
            } else {
                Matrix4f animPivot = new Matrix4f(effPre).translate(liveBt.posX, liveBt.posY, liveBt.posZ);
                gizmoCenter2D[0] = animPivot.m30();
                gizmoCenter2D[1] = animPivot.m31();
            }
            c2[0] = gizmoCenter2D[0];
            c2[1] = gizmoCenter2D[1];

            int[] cols = { COL_AXIS_X, COL_AXIS_Y, COL_AXIS_Z };
            String[] names = { "X", "Y", "Z" };
            Vector3f[] fallbacks = { new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1) };

            // Visual Origin 0° Reference Triad (always crisp & live in ORIGIN mode; subtle dot+axes in TRANSFORM SELECT mode)
            float originPx = editingOriginNow ? 28.0f : 12.0f;
            if (editingOriginNow || (hasCustomOrigin && toolMode == ToolMode.SELECT)) {
                float ox = effPre.m30(), oy = effPre.m31();
                if (editingOriginNow) {
                    drawThickLine2D(g, ox - 6, oy, ox + 6, oy, 1.4f, 0xFFFFD15C);
                    drawThickLine2D(g, ox, oy - 6, ox, oy + 6, 1.4f, 0xFFFFD15C);
                    drawCircleOutline2D(g, ox, oy, 5.5f, 1.3f, 0xFFFFD15C);
                } else {
                    drawFilledCircle2D(g, ox, oy, 2.2f, 0xFFFFD15C);
                }
                for (int a = 0; a < 3; a++) {
                    Vector3f oAxis = safeNormalize(getMatrixCol(effPre, a), fallbacks[a]);
                    float tx = ox + oAxis.x * originPx;
                    float ty = oy + oAxis.y * originPx;
                    int oCol = editingOriginNow ? cols[a] : (0xAA000000 | (cols[a] & 0x00FFFFFF));
                    drawThickLine2D(g, ox, oy, tx, ty, editingOriginNow ? 2.0f : 1.1f, oCol);
                    if (editingOriginNow) {
                        drawArrowHead2D(g, ox, oy, tx, ty, 5.5f, 2.8f, oCol);
                        g.drawString(this.font, names[a] + "₀", Math.round(tx) + 3, Math.round(ty) - 4, oCol, true);
                    }
                }
            }

            // Gizmo axes matrix: static global axes when editing Origin or in GLOBAL space; custom Origin axes otherwise
            boolean useGlobalGizmo = editingOriginNow || (gizmoSpace == GizmoSpace.GLOBAL);
            Matrix4f gizmoBasis = useGlobalGizmo ? lastViewMat : effPre;
            Vector3f[] rotAxes = new Vector3f[3];
            for (int a = 0; a < 3; a++) {
                Vector3f wCol = getMatrixCol(gizmoBasis, a);
                gizmoAxisScreenPerUnit[a][0] = wCol.x;
                gizmoAxisScreenPerUnit[a][1] = wCol.y;
                rotAxes[a] = safeNormalize(wCol, fallbacks[a]);
                gizmoRotAxisScreen3D[a][0] = rotAxes[a].x;
                gizmoRotAxisScreen3D[a][1] = rotAxes[a].y;
                gizmoRotAxisScreen3D[a][2] = rotAxes[a].z;
            }

            // Compute exact world-to-local inverse matrices for Move & Rotate
            if (editingOriginNow) {
                Matrix3f localToWorldMove = new Matrix3f(preWorld);
                if (Math.abs(localToWorldMove.determinant()) > 1e-5f) {
                    gizmoWorldToLocalMove.set(localToWorldMove).invert();
                } else {
                    gizmoWorldToLocalMove.identity();
                }
                gizmoWorldToRotBase.set(gizmoPreWorldRot).transpose();
            } else if (gizmoSpace == GizmoSpace.GLOBAL) {
                Matrix4f effPreWorld = new Matrix4f(invView).mul(effPre);
                Matrix3f localToWorldMove = new Matrix3f(effPreWorld);
                if (Math.abs(localToWorldMove.determinant()) > 1e-5f) {
                    gizmoWorldToLocalMove.set(localToWorldMove).invert();
                } else {
                    gizmoWorldToLocalMove.identity();
                }

                Matrix4f postWorld = new Matrix4f(invView).mul(gizPost);
                Matrix3f postWorldRot = extractOrthonormal3x3(postWorld);
                Quaternionf qO = new Quaternionf()
                    .rotateY((float) Math.toRadians(originBt.rotY))
                    .rotateX((float) Math.toRadians(originBt.rotX))
                    .rotateZ((float) Math.toRadians(originBt.rotZ));
                Quaternionf qK = new Quaternionf()
                    .rotateY((float) Math.toRadians(liveBt.rotY))
                    .rotateX((float) Math.toRadians(liveBt.rotX))
                    .rotateZ((float) Math.toRadians(liveBt.rotZ));
                Matrix3f rotBaseWorld = new Matrix3f(postWorldRot)
                    .mul(new Matrix3f().rotation(qO))
                    .mul(new Matrix3f().rotation(qK).transpose());
                gizmoWorldToRotBase.set(rotBaseWorld).transpose();
            } else {
                gizmoWorldToLocalMove.identity();
                gizmoWorldToRotBase.identity();
            }

            float arrowLenPx = Mth.clamp(camZoom * 0.50f, 22.0f, 44.0f);

            if (toolMode == ToolMode.MOVE) {
                drawCircleOutline2D(g, c2[0], c2[1], 5.5f, 1.0f, editingOriginNow ? 0xCCFFD15C : 0x88FFFFFF);
                for (int a = 0; a < 3; a++) {
                    Vector3f u = rotAxes[a];
                    float tipX = c2[0] + u.x * arrowLenPx;
                    float tipY = c2[1] + u.y * arrowLenPx;
                    gizmoTip2D[a][0] = tipX;
                    gizmoTip2D[a][1] = tipY;
                    boolean hi = (hoveredGizmoAxis == a || isModalAxis(a));
                    int col = hi ? 0xFFFFFF99 : cols[a];
                    drawThickLine2D(g, c2[0], c2[1], tipX, tipY, hi ? 2.3f : 1.6f, col);
                    drawArrowHead2D(g, c2[0], c2[1], tipX, tipY, 6.5f, 3.5f, col);
                    g.drawString(this.font, names[a], Math.round(tipX) + 4, Math.round(tipY) - 4, col, true);
                }
            } else if (toolMode == ToolMode.SCALE && !editingOriginNow) {
                drawCircleOutline2D(g, c2[0], c2[1], 5.5f, 1.0f, 0x88FFFFFF);
                for (int a = 0; a < 3; a++) {
                    Vector3f u = rotAxes[a];
                    float tipX = c2[0] + u.x * arrowLenPx;
                    float tipY = c2[1] + u.y * arrowLenPx;
                    gizmoTip2D[a][0] = tipX;
                    gizmoTip2D[a][1] = tipY;
                    boolean hi = (hoveredGizmoAxis == a || isModalAxis(a));
                    int col = hi ? 0xFFFFFF99 : cols[a];
                    drawThickLine2D(g, c2[0], c2[1], tipX, tipY, hi ? 2.3f : 1.6f, col);
                    int tx = Math.round(tipX), ty = Math.round(tipY);
                    g.fill(tx - 2, ty - 2, tx + 3, ty + 3, col);
                    g.drawString(this.font, names[a], tx + 5, ty - 4, col, true);
                }
            } else if (toolMode == ToolMode.ROTATE) {
                float radPx = Mth.clamp(camZoom * 0.40f, 18.0f, 44.0f);
                int segs = 28;
                drawCircleOutline2D(g, c2[0], c2[1], radPx * 1.08f, 1.0f, editingOriginNow ? 0x88FFD15C : 0x44FFFFFF);
                for (int a = 0; a < 3; a++) {
                    rotateRingPts[a].clear();
                    boolean hi = (hoveredGizmoAxis == a || isModalAxis(a));
                    int col = hi ? 0xFFFFFF99 : cols[a];
                    float thickness = hi ? 2.3f : 1.5f;
                    Vector3f u = rotAxes[a];
                    Vector3f ref = Math.abs(u.z) < 0.9f ? new Vector3f(0, 0, 1) : new Vector3f(1, 0, 0);
                    Vector3f b1 = new Vector3f(u).cross(ref).normalize();
                    Vector3f b2 = new Vector3f(u).cross(b1).normalize();
                    float[] prev = null;
                    for (int s = 0; s <= segs; s++) {
                        double ang = (Math.PI * 2.0 * s) / segs;
                        float ca = (float) Math.cos(ang) * radPx;
                        float sa = (float) Math.sin(ang) * radPx;
                        float px = c2[0] + b1.x * ca + b2.x * sa;
                        float py = c2[1] + b1.y * ca + b2.y * sa;
                        float[] p2 = { px, py };
                        rotateRingPts[a].add(p2);
                        if (s == 0) {
                            gizmoTip2D[a][0] = px;
                            gizmoTip2D[a][1] = py;
                        }
                        if (prev != null) {
                            drawThickLine2D(g, prev[0], prev[1], px, py, thickness, col);
                        }
                        prev = p2;
                    }
                    int hx = Math.round(gizmoTip2D[a][0]), hy = Math.round(gizmoTip2D[a][1]);
                    drawFilledCircle2D(g, hx, hy, 2.8f, col);
                    g.drawString(this.font, names[a], hx + 4, hy - 4, col, true);
                }
            }

            if (modalTool != ToolMode.SELECT && modalAxis != AxisLock.NONE) {
                int ai = modalAxis == AxisLock.X ? 0 : (modalAxis == AxisLock.Y ? 1 : 2);
                float ux = modalAxisPerUnit[ai][0], uy = modalAxisPerUnit[ai][1];
                float len = (float) Math.hypot(ux, uy);
                if (len > 1e-3f) {
                    float dx = (ux / len) * 180.0f;
                    float dy = (uy / len) * 180.0f;
                    drawThickLine2D(g, c2[0] - dx, c2[1] - dy, c2[0] + dx, c2[1] + dy, 1.4f, cols[ai]);
                }
            }
        }

        // 3) Top-right Blender 3D Orientation Triad Compass (bright thick sticks + colored balls!)
        int triX = vpX + vpW - 24;
        int triY = vpY + 42;
        Matrix4f rotOnly = new Matrix4f().rotateX((float) Math.toRadians(camPitch)).rotateY((float) Math.toRadians(camYaw));
        Vector3f[] triad = { new Vector3f(15, 0, 0), new Vector3f(0, -15, 0), new Vector3f(0, 0, 15) };
        int[] tCols = { COL_AXIS_X, COL_AXIS_Y, COL_AXIS_Z };
        String[] tLbls = { "X", "Y", "Z" };
        for (int a = 0; a < 3; a++) {
            Vector4f v = rotOnly.transform(new Vector4f(triad[a].x, triad[a].y, triad[a].z, 1.0f));
            drawThickLine2D(g, triX, triY, triX + v.x, triY + v.y, 2.0f, tCols[a]);
            drawFilledCircle2D(g, triX + v.x, triY + v.y, 5.0f, tCols[a]);
            g.drawString(this.font, tLbls[a], Math.round(triX + v.x) - 2, Math.round(triY + v.y) - 4, 0xFF101010, false);
        }

        // 4) Bottom status / modal transform HUD inside 3D Viewport
        if (modalTool != ToolMode.SELECT) {
            String modeStr = modalTool == ToolMode.MOVE ? "ПЕРЕМІЩЕННЯ (G)" : (modalTool == ToolMode.ROTATE ? "ПОВОРОТ (R)" : "МАСШТАБ (S)");
            String axisStr = modalAxis == AxisLock.NONE ? "Вільна" : ("Вісь " + modalAxis.name());
            String scopeStr = modalEditingOrigin ? " [ОРІГІН]" : (modalGizmoSpace == GizmoSpace.ORIGIN ? " [Оріг.]" : " [Світ]");
            String msg = modeStr + scopeStr + " • " + AnimationEditorConfig.targetLabel(selectedTarget) + " [" + axisStr + "]  ЛКМ: ОК  ПКМ: Скас.";
            g.fill(vpX + 4, vpY + vpH - 18, vpX + vpW - 4, vpY + vpH - 4, 0xEE1A1A1A);
            g.renderOutline(vpX + 4, vpY + vpH - 18, vpW - 8, 14, modalEditingOrigin ? 0xFFFFD15C : COL_BLENDER_ORG);
            g.drawCenteredString(this.font, msg, vpX + vpW / 2, vpY + vpH - 15, modalEditingOrigin ? 0xFFFFD15C : COL_BLENDER_ORG);
        } else {
            String modeTag = rightMode == RightMode.ORIGIN
                ? "ОРІГІН (0°)"
                : ((editMode == EditMode.OBJECT ? "Object Mode" : "Pose Mode")
                    + (gizmoSpace == GizmoSpace.ORIGIN ? " (Оріг.)" : " (Світ)"));
            String badge = modeTag + " • " + AnimationEditorConfig.targetLabel(selectedTarget);
            int badgeCol = rightMode == RightMode.ORIGIN ? 0xFFFFD15C : (editMode == EditMode.POSE ? 0xFF00F0FF : COL_BLENDER_ORG);
            g.drawString(this.font, badge, vpX + 6, vpY + vpH - 13, badgeCol, true);
        }
    }

    private void drawBlenderOctahedralBoneOutline(GuiGraphics g, float x0, float y0, float x1, float y1, float thickness, int argb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 2.0f) return;
        float ux = dx / len, uy = dy / len;
        float px = -uy, py = ux;
        float midDist = len * 0.22f;
        float halfW = Mth.clamp(len * 0.14f, 2.5f, 7.5f) + 1.5f;
        float mx = x0 + ux * midDist;
        float my = y0 + uy * midDist;
        float lx = mx + px * halfW, ly = my + py * halfW;
        float rx = mx - px * halfW, ry = my - py * halfW;
        drawThickLine2D(g, x0, y0, lx, ly, thickness, argb);
        drawThickLine2D(g, lx, ly, x1, y1, thickness, argb);
        drawThickLine2D(g, x1, y1, rx, ry, thickness, argb);
        drawThickLine2D(g, rx, ry, x0, y0, thickness, argb);
    }

    private static Matrix4f toJoml180Y(OpenMatrix4f wm) {
        return new Matrix4f().rotateY((float) Math.PI).mul(OpenMatrix4f.exportToMojangMatrix(wm));
    }

    private static Vector3f getMatrixCol(Matrix4f m, int col) {
        return switch (col) {
            case 0 -> new Vector3f(m.m00(), m.m01(), m.m02());
            case 1 -> new Vector3f(m.m10(), m.m11(), m.m12());
            default -> new Vector3f(m.m20(), m.m21(), m.m22());
        };
    }

    private static Vector3f safeNormalize(Vector3f v, Vector3f fallback) {
        float l2 = v.lengthSquared();
        return (l2 > 1e-6f) ? new Vector3f(v).mul(1.0f / (float) Math.sqrt(l2)) : new Vector3f(fallback);
    }

    private static Matrix3f extractOrthonormal3x3(Matrix4f m) {
        Vector3f c0 = safeNormalize(getMatrixCol(m, 0), new Vector3f(1, 0, 0));
        Vector3f c1 = safeNormalize(getMatrixCol(m, 1), new Vector3f(0, 1, 0));
        Vector3f c2 = safeNormalize(getMatrixCol(m, 2), new Vector3f(0, 0, 1));
        return new Matrix3f(
            c0.x, c0.y, c0.z,
            c1.x, c1.y, c1.z,
            c2.x, c2.y, c2.z
        );
    }

    private static Vector3f decomposeYXZDegrees(Quaternionf q) {
        Matrix3f r = new Matrix3f().rotation(q);
        float sinX = Mth.clamp(-r.m21(), -1.0f, 1.0f);
        float rx = (float) Math.asin(sinX);
        float ry, rz;
        if (Math.abs(sinX) < 0.9999f) {
            ry = (float) Math.atan2(r.m20(), r.m22());
            rz = (float) Math.atan2(r.m01(), r.m11());
        } else {
            ry = (float) Math.atan2(-r.m02(), r.m00());
            rz = 0.0f;
        }
        return new Vector3f(
            (float) Math.toDegrees(rx),
            (float) Math.toDegrees(ry),
            (float) Math.toDegrees(rz)
        );
    }

    private boolean resolveGizmoMatrices(Matrix4f outPre, Matrix4f outPost, float[] outOrigin2D) {
        if (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) || AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget)) {
            InteractionHand hand = AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            var cap = AnimationEditorRuntime.getCapturedViewportWeapon(hand);
            Matrix4f pre = AnimationEditorRuntime.getCapturedWeaponPreOverride(hand);
            if (cap != null) {
                outPost.set(cap.screenPoseMatrix());
                outPre.set(pre != null ? pre : outPost);
                outOrigin2D[0] = outPost.m30();
                outOrigin2D[1] = outPost.m31();
                return true;
            }
        } else if ("Root".equals(selectedTarget) && editMode == EditMode.OBJECT) {
            Matrix4f pre = jointPreScreenMat.get("Root");
            Matrix4f post = jointPostScreenMat.get("Root");
            if (pre != null && post != null) {
                outPre.set(pre);
                outPost.set(post);
                float[] c2 = hasCharCenter3D ? project3D(charCenter3D) : new float[]{ post.m30(), post.m31() };
                outOrigin2D[0] = c2[0];
                outOrigin2D[1] = c2[1];
                return true;
            }
        } else {
            Matrix4f pre = jointPreScreenMat.get(selectedTarget);
            Matrix4f post = jointPostScreenMat.get(selectedTarget);
            if (pre != null && post != null) {
                outPre.set(pre);
                outPost.set(post);
                outOrigin2D[0] = post.m30();
                outOrigin2D[1] = post.m31();
                return true;
            }
        }

        Vector3f fallback = null;
        if (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) && lastThrownTridentPos != null) {
            fallback = lastThrownTridentPos;
        } else if ("Root".equals(selectedTarget) && editMode == EditMode.OBJECT && hasCharCenter3D) {
            fallback = charCenter3D;
        } else {
            String anchor = AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) ? "Tool_R"
                : AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget) ? "Tool_L"
                : selectedTarget;
            fallback = joint3DPos.get(anchor);
            if (fallback == null) {
                SelectableOutline2D sb = findSelectableBox(selectedTarget);
                if (sb != null) fallback = sb.center3D();
            }
        }
        if (fallback != null) {
            outPre.set(lastViewMat);
            outPost.set(lastViewMat);
            float[] p2 = project3D(fallback);
            outOrigin2D[0] = p2[0];
            outOrigin2D[1] = p2[1];
            return true;
        }
        return false;
    }

    private boolean isModalAxis(int a) {
        return (a == 0 && modalAxis == AxisLock.X)
            || (a == 1 && modalAxis == AxisLock.Y)
            || (a == 2 && modalAxis == AxisLock.Z);
    }

    /** Draws an authentic Blender Octahedral Bone (filled kite quad + bright crisp outline). */
    private void drawBlenderOctahedralBone(GuiGraphics g, float x0, float y0, float x1, float y1, int fillArgb, int edgeArgb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 2.0f) return;
        float ux = dx / len, uy = dy / len;
        float px = -uy, py = ux;
        float midDist = len * 0.22f;
        float halfW = Mth.clamp(len * 0.14f, 2.5f, 7.5f);

        float mx = x0 + ux * midDist;
        float my = y0 + uy * midDist;
        float lx = mx + px * halfW, ly = my + py * halfW;
        float rx = mx - px * halfW, ry = my - py * halfW;

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int fa = (fillArgb >>> 24) & 0xFF, fr = (fillArgb >>> 16) & 0xFF, fg = (fillArgb >>> 8) & 0xFF, fb = fillArgb & 0xFF;
        bb.addVertex(m, x0, y0, 0.0f).setColor(fr, fg, fb, fa);
        bb.addVertex(m, lx, ly, 0.0f).setColor(fr, fg, fb, fa);
        bb.addVertex(m, x1, y1, 0.0f).setColor(fr, fg, fb, fa);
        bb.addVertex(m, rx, ry, 0.0f).setColor(fr, fg, fb, fa);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();

        drawThickLine2D(g, x0, y0, lx, ly, 1.3f, edgeArgb);
        drawThickLine2D(g, lx, ly, x1, y1, 1.3f, edgeArgb);
        drawThickLine2D(g, x1, y1, rx, ry, 1.3f, edgeArgb);
        drawThickLine2D(g, rx, ry, x0, y0, 1.3f, edgeArgb);
    }

    /** Thick crisp anti-flicker 2D line drawn as a filled quad (always visible on every GPU!). */
    private void drawThickLine2D(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.2f) return;
        float hw = width * 0.5f;
        float nx = (-dy / len) * hw;
        float ny = (dx / len) * hw;

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, gr = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        bb.addVertex(m, x0 + nx, y0 + ny, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, x0 - nx, y0 - ny, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, x1 - nx, y1 - ny, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, x1 + nx, y1 + ny, 0.0f).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();
    }

    private void drawArrowHead2D(GuiGraphics g, float x0, float y0, float x1, float y1, float headLen, float halfW, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0f) return;
        float ux = dx / len, uy = dy / len;
        float px = -uy * halfW, py = ux * halfW;
        float bx = x1 - ux * headLen, by = y1 - uy * headLen;
        float tipX = x1 + ux * 2.0f, tipY = y1 + uy * 2.0f;

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int a = (argb >>> 24) & 0xFF, r = (argb >>> 16) & 0xFF, gr = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        bb.addVertex(m, tipX, tipY, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, bx + px, by + py, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, bx - px, by - py, 0.0f).setColor(r, gr, b, a);
        bb.addVertex(m, tipX, tipY, 0.0f).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();
    }

    private void drawFilledCircle2D(GuiGraphics g, float cx, float cy, float r, int argb) {
        int segs = 12;
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = g.pose().last().pose();
        int a = (argb >>> 24) & 0xFF, red = (argb >>> 16) & 0xFF, gr = (argb >>> 8) & 0xFF, b = argb & 0xFF;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2.0 * i / segs;
            double a1 = Math.PI * 2.0 * (i + 1) / segs;
            bb.addVertex(m, cx, cy, 0.0f).setColor(red, gr, b, a);
            bb.addVertex(m, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, 0.0f).setColor(red, gr, b, a);
            bb.addVertex(m, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, 0.0f).setColor(red, gr, b, a);
            bb.addVertex(m, cx, cy, 0.0f).setColor(red, gr, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.enableCull();
    }

    private void drawCircleOutline2D(GuiGraphics g, float cx, float cy, float r, float thickness, int argb) {
        int segs = 24;
        float px = cx + r, py = cy;
        for (int i = 1; i <= segs; i++) {
            double ang = Math.PI * 2.0 * i / segs;
            float nx = cx + (float) Math.cos(ang) * r;
            float ny = cy + (float) Math.sin(ang) * r;
            drawThickLine2D(g, px, py, nx, ny, thickness, argb);
            px = nx; py = ny;
        }
    }

    private void renderDopeSheetTimeline(GuiGraphics g, AnimationEditorConfig.AnimTrack tr) {
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.fill(tlX, tlY, tlX + tlW, tlY + tlH, COL_BG_PANEL);
        g.fill(tlX + 1, tlY + 1, tlX + tlW - 1, tlY + 21, COL_BG_HEADER);
        g.renderOutline(tlX, tlY, tlW, tlH, COL_BORDER);
        g.hLine(tlX + 1, tlX + tlW - 2, tlY + 21, COL_BORDER);

        float dur = AnimationEditorRuntime.getActiveDuration();
        float curT = AnimationEditorRuntime.getPlayheadSec();
        int curFrame = Math.round(curT * FPS);
        int maxFrame = Math.max(1, Math.round(dur * FPS));

        String rightInfo = (System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty())
            ? statusMsg
            : String.format(Locale.ROOT, "Кадр %d/%d  (%.2f/%.2fс)", curFrame, maxFrame, curT, dur);
        int infoCol = (System.currentTimeMillis() < statusUntilMs && !statusMsg.isEmpty()) ? 0xFF7BE882 : 0xFFFFFFFF;
        g.drawString(this.font, rightInfo, tlX + tlW - this.font.width(rightInfo) - 6, tlY + 7, infoCol, false);

        g.fill(tlX + 2, dopeY, tlX + CHANNEL_LABEL_W + 4, tlY + tlH - 2, 0xFF2B2B2B);
        g.vLine(tlX + CHANNEL_LABEL_W + 4, dopeY, tlY + tlH - 2, COL_BORDER_HI);
        g.drawString(this.font, "Кадри", tlX + 5, rulerY + 2, 0xFFCFCFCF, false);
        g.drawString(this.font, "Усі", tlX + 5, rowSumY + 2, COL_BLENDER_ORG, false);
        g.drawString(this.font, "Зброя", tlX + 5, rowWeapY + 2, COL_TEXT, false);
        g.drawString(this.font, "Кістки", tlX + 5, rowBoneY + 2, COL_TEXT, false);

        g.fill(dopeX, rulerY, dopeX + dopeW, rulerY + 12, 0xFF282828);
        g.hLine(dopeX, dopeX + dopeW - 1, rulerY + 12, 0xFF141414);
        g.fill(dopeX, rowSumY, dopeX + dopeW, rowSumY + 12, 0xFF333333);
        g.fill(dopeX, rowWeapY, dopeX + dopeW, rowWeapY + 12, 0xFF2D2D2D);
        g.fill(dopeX, rowBoneY, dopeX + dopeW, rowBoneY + 12, 0xFF333333);

        // Alternating vertical column shading between major frame ticks (Blender's iconic striped timeline grid texture)
        int frameStep = Math.max(1, maxFrame / 10);
        int stripeIdx = 0;
        for (int f = 0; f < maxFrame; f += frameStep) {
            int nextF = Math.min(maxFrame, f + frameStep);
            if ((stripeIdx++ & 1) == 0) {
                int sx0 = dopeX + Math.round((f / (float) maxFrame) * dopeW);
                int sx1 = dopeX + Math.round((nextF / (float) maxFrame) * dopeW);
                g.fill(sx0, rowSumY, sx1, tlY + tlH - 3, 0x0DFFFFFF);
            }
        }

        g.hLine(tlX + 2, tlX + tlW - 3, rowSumY - 1, 0xFF141414);
        g.hLine(tlX + 2, tlX + tlW - 3, rowWeapY - 1, 0xFF222222);
        g.hLine(tlX + 2, tlX + tlW - 3, rowBoneY - 1, 0xFF222222);

        for (int f = 0; f <= maxFrame; f++) {
            float frac = f / (float) maxFrame;
            int x = dopeX + Math.round(frac * dopeW);
            boolean major = (f % frameStep == 0 || f == maxFrame);
            g.vLine(x, rowSumY, tlY + tlH - 3, major ? 0xFF474747 : 0xFF363636);
            if (major) {
                g.vLine(x, rulerY + 5, rulerY + 12, 0xFFAAAAAA);
                String flbl = String.valueOf(f);
                int lx = Mth.clamp(x - this.font.width(flbl) / 2, dopeX + 1, dopeX + dopeW - this.font.width(flbl) - 1);
                g.drawString(this.font, flbl, lx, rulerY + 2, 0xFFE6E6E6, false);
            } else {
                g.vLine(x, rulerY + 9, rulerY + 12, 0xFF666666);
            }
        }

        var curE = currentEntry();
        if (curE != null && "bloodsand_bastion:throw".equals(curE.id())) {
            float lFrac = Mth.clamp(AnimationEditorRuntime.getTridentLaunchTime() / Math.max(0.05f, dur), 0.0f, 1.0f);
            int lx = dopeX + Math.round(lFrac * dopeW);
            g.vLine(lx, rowSumY, tlY + tlH - 3, 0xFF3CE0FF);
            g.vLine(lx + 1, rowSumY, tlY + tlH - 3, 0xFF3CE0FF);
        }

        if (tr != null) {
            // Subtle horizontal dark-gold summary bar connecting consecutive keyframes in "Усі" (Blender Dope Sheet style)
            if (tr.keyframes.size() >= 2) {
                int firstX = dopeX + Math.round(Mth.clamp(tr.keyframes.get(0).time / Math.max(0.05f, dur), 0.0f, 1.0f) * dopeW);
                int lastX = dopeX + Math.round(Mth.clamp(tr.keyframes.get(tr.keyframes.size() - 1).time / Math.max(0.05f, dur), 0.0f, 1.0f) * dopeW);
                g.fill(firstX, rowSumY + 4, lastX, rowSumY + 7, 0x669E7E2E);
            }
            for (int i = 0; i < tr.keyframes.size(); i++) {
                var kf = tr.keyframes.get(i);
                float frac = Mth.clamp(kf.time / Math.max(0.05f, dur), 0.0f, 1.0f);
                int dx = dopeX + Math.round(frac * dopeW);
                boolean sel = (i == selectedKeyframeIdx);
                boolean targetKeyed = kf.hasTargetKey(selectedTarget);
                int sumCol = kf.hasAnyKey()
                    ? ((sel && targetKeyed) ? COL_BLENDER_ORG : 0xFFEED878)
                    : (sel ? 0xFFB0B0B0 : 0xFF6B6B6B);
                int weapCol = kf.hasWeaponKey()
                    ? ((sel && targetKeyed && (AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) || AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget))) ? COL_BLENDER_ORG : 0xFFEED878)
                    : 0xFF6B6B6B;
                int boneCol = kf.hasBoneKey()
                    ? ((sel && targetKeyed && !AnimationEditorConfig.WEAPON_R_KEY.equals(selectedTarget) && !AnimationEditorConfig.WEAPON_L_KEY.equals(selectedTarget)) ? COL_BLENDER_ORG : 0xFFEED878)
                    : 0xFF6B6B6B;
                drawOutlinedDiamond(g, dx, rowSumY + 5, sel ? 4 : 3, sumCol);
                drawOutlinedDiamond(g, dx, rowWeapY + 5, 3, weapCol);
                drawOutlinedDiamond(g, dx, rowBoneY + 5, 3, boneCol);
            }
        }

        // Blender's iconic blue playhead needle + outlined top frame pill
        float playFrac = Mth.clamp(curT / Math.max(0.05f, dur), 0.0f, 1.0f);
        int px = dopeX + Math.round(playFrac * dopeW);
        g.vLine(px, rulerY, tlY + tlH - 3, 0xFF4772B3);
        g.vLine(px + 1, rulerY, tlY + tlH - 3, 0xFF5680C2);
        String badge = String.valueOf(curFrame);
        int bw = Math.max(15, this.font.width(badge) + 6);
        int bx = Mth.clamp(px - bw / 2, dopeX, dopeX + dopeW - bw);
        g.fill(bx, rulerY, bx + bw, rulerY + 12, 0xFF4772B3);
        g.renderOutline(bx, rulerY, bw, 12, 0xFF7FA8E0);
        g.drawCenteredString(this.font, badge, bx + bw / 2, rulerY + 2, 0xFFFFFFFF);
    }

    private static void drawOutlinedDiamond(GuiGraphics g, int cx, int cy, int r, int color) {
        drawDiamond(g, cx, cy, r + 1, 0xFF141414);
        drawDiamond(g, cx, cy, r, color);
    }

    private static void drawDiamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int row = -r; row <= r; row++) {
            int span = r - Math.abs(row);
            g.fill(cx - span, cy + row, cx + span + 1, cy + row + 1, color);
        }
    }

    private static double distToSegment(double px, double py, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1, dy = y2 - y1;
        double len2 = dx * dx + dy * dy;
        if (len2 < 1e-4) return Math.hypot(px - x1, py - y1);
        double t = Mth.clamp(((px - x1) * dx + (py - y1) * dy) / len2, 0.0, 1.0);
        return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
    }

    private boolean isInsideViewport(double mx, double my) {
        return mx >= vpX + 2 && mx <= vpX + vpW - 2 && my >= vpY + 21 && my <= vpY + vpH - 2;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (modalTool != ToolMode.SELECT) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) { confirmModalTransform(); return true; }
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) { cancelModalTransform(); return true; }
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (isInsideViewport(mouseX, mouseY) && (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE)) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            if (hasShiftDown()) panningViewport = true;
            else orbitingViewport = true;
            return true;
        }

        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }

        // 1) Left Panel Blender Outliner clicks
        if (mouseX >= PAD + 2 && mouseX <= PAD + LEFT_W - 2 && mouseY >= leftListTopY && mouseY < leftListBotY) {
            int rowIdx = treeScroll + (int) ((mouseY - leftListTopY) / TREE_ROW_H);
            if (rowIdx >= 0 && rowIdx < visibleTreeRows.size()) {
                TreeRow row = visibleTreeRows.get(rowIdx);
                if (row.isFolder()) {
                    var f = folders.get(row.folderIdx());
                    if (expandedFolders.contains(f.id())) expandedFolders.remove(f.id());
                    else expandedFolders.add(f.id());
                    selectedFolderIdx = row.folderIdx();
                    rebuildUi();
                } else {
                    cancelModalTransform();
                    this.setFocused(null);
                    selectedFolderIdx = row.folderIdx();
                    selectedAnimIdx = row.animIdx();
                    selectedKeyframeIdx = 0;
                    sliderScroll = 0;
                    var e = currentEntry();
                    if (e != null) AnimationEditorRuntime.selectAnimation(e);
                    rebuildUi();
                }
                return true;
            }
        }

        // 2) Right Panel Object / Bone Outliner clicks
        if (rightMode == RightMode.BONES && mouseX >= rightPanelX + 2 && mouseX <= rightPanelX + RIGHT_W - 2
                && mouseY >= rightListTopY && mouseY < rightListBotY) {
            List<String> pool = (editMode == EditMode.OBJECT) ? getObjectModeTargets() : AnimationEditorConfig.ALL_EDITABLE_TARGETS;
            int idx = boneListScroll + (int) ((mouseY - rightListTopY) / BONE_ROW_H);
            if (idx >= 0 && idx < pool.size()) {
                cancelModalTransform();
                selectedTarget = pool.get(idx);
                rightMode = RightMode.TRANSFORM;
                sliderScroll = 0;
                rebuildUi();
                return true;
            }
        }

        // 3) 3D Viewport clicks: Gizmo axes -> Bones (Pose Mode) -> 3D Objects (Object & Pose Mode) -> Orbit
        if (isInsideViewport(mouseX, mouseY)) {
            updateHoverStates((int) mouseX, (int) mouseY);
            if (hoveredGizmoAxis >= 0 && toolMode != ToolMode.SELECT && !(rightMode == RightMode.ORIGIN && toolMode == ToolMode.SCALE)) {
                AxisLock[] axisMap = { AxisLock.X, AxisLock.Y, AxisLock.Z };
                beginModalTransform(toolMode, axisMap[hoveredGizmoAxis], mouseX, mouseY);
                return true;
            }
            if (editMode == EditMode.POSE && hoveredBone != null) {
                selectedTarget = hoveredBone;
                sliderScroll = 0;
                showStatus("Кістка: " + AnimationEditorConfig.targetLabel(hoveredBone));
                rebuildUi();
                return true;
            }
            if (hoveredObject != null) {
                selectedTarget = hoveredObject;
                sliderScroll = 0;
                showStatus("Об'єкт: " + AnimationEditorConfig.targetLabel(hoveredObject));
                rebuildUi();
                return true;
            }
            orbitingViewport = true;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return true;
        }

        // 4) Right Panel Blender sliders
        for (int i = 0; i < sliders.size(); i++) {
            SliderRow s = sliders.get(i);
            if (mouseX >= s.barX() && mouseX <= s.barX() + s.barW() && mouseY >= s.barY() && mouseY <= s.barY() + s.barH()) {
                activeSliderIdx = i;
                updateSliderFromMouse(s, mouseX);
                return true;
            }
        }

        // 5) Blender Dope Sheet Timeline clicks
        if (mouseX >= dopeX - 6 && mouseX <= dopeX + dopeW + 6 && mouseY >= dopeY - 2 && mouseY <= dopeY + dopeH + 2) {
            float dur = AnimationEditorRuntime.getActiveDuration();
            var tr = currentTrack();
            if (mouseY >= rowSumY - 2 && tr != null) {
                for (int i = 0; i < tr.keyframes.size(); i++) {
                    float frac = Mth.clamp(tr.keyframes.get(i).time / Math.max(0.05f, dur), 0.0f, 1.0f);
                    int dx = dopeX + Math.round(frac * dopeW);
                    if (Math.abs(mouseX - dx) <= 6) {
                        this.setFocused(null);
                        selectedKeyframeIdx = i;
                        draggingKeyframeIdx = i;
                        AnimationEditorRuntime.setPlaying(false);
                        AnimationEditorRuntime.scrubTo(tr.keyframes.get(i).time);
                        syncNearestKeyframeSelection();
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
        if (modalTool != ToolMode.SELECT) {
            applyModalDelta(mouseX, mouseY);
            return true;
        }
        if (orbitingViewport) {
            double dx = mouseX - lastMouseX;
            double dy = mouseY - lastMouseY;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            camYaw += (float) (dx * 0.75);
            camPitch = Mth.clamp(camPitch + (float) (dy * 0.55), -75.0f, 85.0f);
            return true;
        }
        if (panningViewport) {
            camPanX = Mth.clamp(camPanX + (float) (mouseX - lastMouseX), -120.0f, 120.0f);
            camPanY = Mth.clamp(camPanY + (float) (mouseY - lastMouseY), -100.0f, 100.0f);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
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
                var dragged = tr.keyframes.get(draggingKeyframeIdx);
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
        orbitingViewport = false;
        panningViewport = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (isInsideViewport(mouseX, mouseY)) {
            camZoom = Mth.clamp(camZoom + (float) (scrollY * 5.0), 20.0f, 145.0f);
            return true;
        }
        if (mouseX >= PAD && mouseX <= PAD + LEFT_W && mouseY >= TOP_Y && mouseY < tlY) {
            treeScroll -= (int) Math.signum(scrollY);
            return true;
        }
        if (mouseX >= rightPanelX && mouseX <= rightPanelX + RIGHT_W && mouseY >= TOP_Y && mouseY < tlY) {
            if (rightMode == RightMode.BONES) boneListScroll -= (int) Math.signum(scrollY);
            else { sliderScroll -= (int) Math.signum(scrollY); rebuildUi(); }
            return true;
        }
        if (mouseY >= tlY) {
            this.setFocused(null);
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() + (float) (Math.signum(scrollY) / FPS));
            syncNearestKeyframeSelection();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean typing = (this.getFocused() instanceof EditBox);
        if (typing) {
            if (keyCode == GLFW.GLFW_KEY_ENTER && (creatingFolder || creatingClip)) {
                confirmCreateItem();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        if (modalTool != ToolMode.SELECT) {
            double mxNow = minecraft != null ? minecraft.mouseHandler.xpos() * this.width / Math.max(1, minecraft.getWindow().getScreenWidth()) : this.width * 0.5;
            double myNow = minecraft != null ? minecraft.mouseHandler.ypos() * this.height / Math.max(1, minecraft.getWindow().getScreenHeight()) : this.height * 0.5;
            if (keyCode == GLFW.GLFW_KEY_X) {
                modalAxis = (modalAxis == AxisLock.X) ? AxisLock.NONE : AxisLock.X;
                modalAccumDeg = 0.0;
                modalPrevAngle = Math.atan2(myNow - modalCenter2D[1], mxNow - modalCenter2D[0]);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Y) {
                modalAxis = (modalAxis == AxisLock.Y) ? AxisLock.NONE : AxisLock.Y;
                modalAccumDeg = 0.0;
                modalPrevAngle = Math.atan2(myNow - modalCenter2D[1], mxNow - modalCenter2D[0]);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Z) {
                modalAxis = (modalAxis == AxisLock.Z) ? AxisLock.NONE : AxisLock.Z;
                modalAccumDeg = 0.0;
                modalPrevAngle = Math.atan2(myNow - modalCenter2D[1], mxNow - modalCenter2D[0]);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) { confirmModalTransform(); return true; }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) { cancelModalTransform(); return true; }
            return true;
        }

        double mx = minecraft != null ? minecraft.mouseHandler.xpos() * this.width / Math.max(1, minecraft.getWindow().getScreenWidth()) : this.width * 0.5;
        double my = minecraft != null ? minecraft.mouseHandler.ypos() * this.height / Math.max(1, minecraft.getWindow().getScreenHeight()) : this.height * 0.5;

        if (keyCode == GLFW.GLFW_KEY_G) {
            toolMode = ToolMode.MOVE;
            beginModalTransform(ToolMode.MOVE, AxisLock.NONE, mx, my);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            toolMode = ToolMode.ROTATE;
            beginModalTransform(ToolMode.ROTATE, AxisLock.NONE, mx, my);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_S) {
            if (rightMode == RightMode.ORIGIN) {
                showStatus("Масштаб Орігіну не змінюється");
                return true;
            }
            toolMode = ToolMode.SCALE;
            beginModalTransform(ToolMode.SCALE, AxisLock.NONE, mx, my);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            this.setFocused(null);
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
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            toggleEditMode();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT) {
            this.setFocused(null);
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() - (1.0f / FPS));
            syncNearestKeyframeSelection();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT) {
            this.setFocused(null);
            AnimationEditorRuntime.setPlaying(false);
            AnimationEditorRuntime.scrubTo(AnimationEditorRuntime.getPlayheadSec() + (1.0f / FPS));
            syncNearestKeyframeSelection();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void updateSliderFromMouse(SliderRow s, double mouseX) {
        float frac = Mth.clamp((float) ((mouseX - s.barX()) / Math.max(1, s.barW())), 0.0f, 1.0f);
        float val = Mth.lerp(frac, s.min(), s.max());
        s.setter().set(val);
        syncingBoxes = true;
        s.box().setValue(String.format(Locale.ROOT, "%.2f", val));
        syncingBoxes = false;
    }

    private void scrubFromMouse(double mouseX) {
        this.setFocused(null);
        float dur = AnimationEditorRuntime.getActiveDuration();
        float frac = Mth.clamp((float) ((mouseX - dopeX) / Math.max(1, dopeW)), 0.0f, 1.0f);
        AnimationEditorRuntime.setPlaying(false);
        AnimationEditorRuntime.scrubTo(frac * dur);
        syncNearestKeyframeSelection();
    }
}
