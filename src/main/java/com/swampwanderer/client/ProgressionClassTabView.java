package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.PlayerClassData;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.client.ProgressionScreen.HoverHint;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.progression.ProgressionCombatHudPayloads.SwitchClassSlotPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Class & Subclass right-hand slot panel, top mode banner, slot-eligibility checks,
 * and circle/ring drawing primitives for the Specialization tab.
 */
final class ProgressionClassTabView {
    private static final Map<String, ResourceLocation> SPEC_SUB_TEXTURES = new ConcurrentHashMap<>();
    private static final Map<String, ResourceLocation> SPEC_BASE_TEXTURES = new ConcurrentHashMap<>();

    private ProgressionClassTabView() {}

    private static ResourceLocation specSubTex(String id) {
        return SPEC_SUB_TEXTURES.computeIfAbsent(
            id, k -> ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_sub_" + k + ".png")
        );
    }

    private static ResourceLocation specBaseTex(String id) {
        return SPEC_BASE_TEXTURES.computeIfAbsent(
            id, k -> ResourceLocation.fromNamespaceAndPath("swampwanderer", "textures/gui/spec_base_" + k + ".png")
        );
    }

    static boolean isNodeEligibleForSlot(TreeNode node, byte slot) {
        if (node == null || slot < 0) {
            return false;
        }
        if (slot == SwitchClassSlotPayload.SLOT_CENTER) {
            return node.kind() == NodeKind.SPEC_BASE && ProgressionTreeLayout.specBase(node) != null;
        }
        if (node.kind() != NodeKind.SPEC_SUB) {
            return false;
        }
        SubclassType sub = ProgressionTreeLayout.specSubclass(node);
        if (sub == null) {
            return false;
        }
        return slot == SwitchClassSlotPayload.SLOT_WARRIOR ? sub.isWarriorGroup() : sub.isMageGroup();
    }

    static void renderClassModeOverlay(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        int ox = s.canvasX + 6;
        int oy = s.canvasY + 6;
        int h = 16;

        if (!"overview".equals(s.selectedClassTreeId)) {
            String lbl = "← До класів";
            int w = Math.max(76, s.font().width(lbl) + 12);
            boolean hov = ProgressionUi.contains(ox, oy, w, h, mouseX, mouseY);
            int bg = hov ? InventoryThemeConfig.buttonTop(true, false) : InventoryThemeConfig.buttonBottom(false, false);
            int border = hov ? InventoryThemeConfig.accent() : InventoryThemeConfig.border();
            g.fill(ox, oy, ox + w, oy + h, bg);
            g.fill(ox, oy, ox + w, oy + 1, border);
            g.fill(ox, oy + h - 1, ox + w, oy + h, border);
            g.fill(ox, oy, ox + 1, oy + h, border);
            g.fill(ox + w - 1, oy, ox + w, oy + h, border);
            g.drawString(s.font(), lbl, ox + (w - s.font().width(lbl)) / 2, oy + 4, hov ? InventoryThemeConfig.accent() : InventoryThemeConfig.text());
            s.customClicks.add(new UiClick(ox, oy, w, h, () -> {
                s.selectedClassTreeId = "overview";
                s.selectedNodeId = null;
                s.panX = 0.0f;
                s.panY = 0.0f;
                s.descScroll = 0;
                s.rebuildGraphAndSelection();
                ProgressionInspectorView.syncInspectorButtons(s);
            }));
            return;
        }

        if (s.editingClassSlot != -1) {
            String lbl = switch (s.editingClassSlot) {
                case SwitchClassSlotPayload.SLOT_CENTER -> "Оберіть клас для центру (ПКМ — скас.)";
                case SwitchClassSlotPayload.SLOT_WARRIOR -> "Оберіть підклас Воїна (ПКМ — скас.)";
                case SwitchClassSlotPayload.SLOT_MAGE -> "Оберіть підклас Мага (ПКМ — скас.)";
                default -> "Оберіть клас";
            };
            int maxW = Math.max(120, s.canvasW - 12);
            int w = Math.min(maxW, s.font().width(lbl) + 12);
            String shown = s.font().width(lbl) > w - 8 ? s.font().plainSubstrByWidth(lbl, w - 8) : lbl;
            g.fill(ox, oy, ox + w, oy + h, InventoryThemeConfig.panelTop());
            int border = InventoryThemeConfig.accent();
            g.fill(ox, oy, ox + w, oy + 1, border);
            g.fill(ox, oy + h - 1, ox + w, oy + h, border);
            g.fill(ox, oy, ox + 1, oy + h, border);
            g.fill(ox + w - 1, oy, ox + w, oy + h, border);
            g.drawString(s.font(), shown, ox + 6, oy + 4, InventoryThemeConfig.accent());
            s.customClicks.add(new UiClick(ox, oy, w, h, () -> s.editingClassSlot = -1));
        }
    }

    static void renderSpecializationSlots(ProgressionScreen s, GuiGraphics g, int mouseX, int mouseY) {
        PlayerClassData cd = ProgressionClientState.getClassData();
        ClassType curBase = cd.getCenterClass();
        SubclassType storedMage = cd.getStoredMageSubclass();
        SubclassType storedWar = cd.getStoredWarriorSubclass();
        boolean mageLocked = cd.isMageSlotLocked();
        boolean warLocked = cd.isWarriorSlotLocked();
        boolean isMulticlass = curBase != null && curBase.isMulticlass();

        int panelW = 54;
        int px = s.width - ProgressionScreen.RAIL_W - panelW;
        int py = s.canvasY;
        int panelH = s.height - py;

        g.fill(px, py, px + panelW, py + panelH, InventoryThemeConfig.panelBottom());
        g.fill(px, py, px + 1, py + panelH, InventoryThemeConfig.border());

        int slotSize = 32;
        int radius = slotSize / 2;
        int cx = px + panelW / 2;
        int sx = cx - radius;

        int topPad = 24;
        int botPad = 24;
        int cy1 = py + topPad;
        int cy2 = py + panelH - botPad;
        int cyMid = (cy1 + cy2) / 2;

        int sy1 = cy1 - radius;
        int syMid = cyMid - radius;
        int sy2 = cy2 - radius;

        int topLineCol = !warLocked ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border();
        int botLineCol = !mageLocked ? InventoryThemeConfig.accentSoft(0xCC) : InventoryThemeConfig.border();
        g.fill(cx - 1, cy1 + radius + 2, cx + 1, cyMid - radius - 2, topLineCol);
        g.fill(cx - 1, cyMid + radius + 2, cx + 1, cy2 - radius - 2, botLineCol);

        renderSpecEquipSlot(
            s, g, sx, sy1, slotSize,
            storedWar != null ? specSubTex(storedWar.id()) : null,
            storedWar != null && !warLocked ? InventoryThemeConfig.hpText() : InventoryThemeConfig.border(),
            warLocked && storedWar != null ? "🔒" : "",
            warLocked,
            s.editingClassSlot == SwitchClassSlotPayload.SLOT_WARRIOR,
            warLocked
                ? Component.literal("Слот Воїна (заблоковано)\n" + (storedWar != null ? "Збережено: " + storedWar.displayName() + " (неактивний)" : "Оберіть Воїна / Мультиклас"))
                : (storedWar != null
                    ? Component.literal("Воїн: " + storedWar.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                    : Component.literal("Слот підкласу Воїна\nЛКМ: обрати слот для вставки")),
            mouseX, mouseY,
            () -> {
                if (!warLocked) {
                    s.editingClassSlot = s.editingClassSlot == SwitchClassSlotPayload.SLOT_WARRIOR
                        ? -1 : SwitchClassSlotPayload.SLOT_WARRIOR;
                    s.selectedClassTreeId = "overview";
                    s.selectedNodeId = null;
                    s.panX = 0.0f;
                    s.panY = 0.0f;
                    s.descScroll = 0;
                    s.rebuildGraphAndSelection();
                    ProgressionInspectorView.syncInspectorButtons(s);
                }
            },
            () -> {
                if (storedWar != null && !warLocked) {
                    s.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_WARRIOR, ""));
                }
            }
        );

        renderSpecEquipSlot(
            s, g, sx, syMid, slotSize,
            curBase != null ? specBaseTex(curBase.id()) : null,
            curBase != null ? InventoryThemeConfig.accent() : InventoryThemeConfig.border(),
            "",
            false,
            s.editingClassSlot == SwitchClassSlotPayload.SLOT_CENTER,
            curBase != null
                ? Component.literal((isMulticlass ? "Мультиклас: " : "Клас: ") + curBase.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                : Component.literal("Центральний слот\nЛКМ: обрати слот для вставки"),
            mouseX, mouseY,
            () -> {
                s.editingClassSlot = s.editingClassSlot == SwitchClassSlotPayload.SLOT_CENTER
                    ? -1 : SwitchClassSlotPayload.SLOT_CENTER;
                s.selectedClassTreeId = "overview";
                s.selectedNodeId = null;
                s.panX = 0.0f;
                s.panY = 0.0f;
                s.descScroll = 0;
                s.rebuildGraphAndSelection();
                ProgressionInspectorView.syncInspectorButtons(s);
            },
            () -> {
                if (curBase != null) {
                    s.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_CENTER, ""));
                }
            }
        );

        renderSpecEquipSlot(
            s, g, sx, sy2, slotSize,
            storedMage != null ? specSubTex(storedMage.id()) : null,
            storedMage != null && !mageLocked ? InventoryThemeConfig.manaText() : InventoryThemeConfig.border(),
            mageLocked && storedMage != null ? "🔒" : "",
            mageLocked,
            s.editingClassSlot == SwitchClassSlotPayload.SLOT_MAGE,
            mageLocked
                ? Component.literal("Слот Мага (заблоковано)\n" + (storedMage != null ? "Збережено: " + storedMage.displayName() + " (неактивний)" : "Оберіть Мага / Мультиклас"))
                : (storedMage != null
                    ? Component.literal("Маг: " + storedMage.displayName() + "\nЛКМ: обрати слот для вставки • ПКМ: зняти")
                    : Component.literal("Слот підкласу Мага\nЛКМ: обрати слот для вставки")),
            mouseX, mouseY,
            () -> {
                if (!mageLocked) {
                    s.editingClassSlot = s.editingClassSlot == SwitchClassSlotPayload.SLOT_MAGE
                        ? -1 : SwitchClassSlotPayload.SLOT_MAGE;
                    s.selectedClassTreeId = "overview";
                    s.selectedNodeId = null;
                    s.panX = 0.0f;
                    s.panY = 0.0f;
                    s.descScroll = 0;
                    s.rebuildGraphAndSelection();
                    ProgressionInspectorView.syncInspectorButtons(s);
                }
            },
            () -> {
                if (storedMage != null && !mageLocked) {
                    s.editingClassSlot = -1;
                    PacketDistributor.sendToServer(new SwitchClassSlotPayload(SwitchClassSlotPayload.SLOT_MAGE, ""));
                }
            }
        );
    }

    private static void renderSpecEquipSlot(
        ProgressionScreen s, GuiGraphics g, int x, int y, int size,
        ResourceLocation tex, int borderColor, String rankLabel, boolean locked, boolean slotSelected,
        Component tip, int mouseX, int mouseY,
        Runnable onLeft, Runnable onRight
    ) {
        int cx = x + size / 2;
        int cy = y + size / 2;
        int radius = size / 2;
        boolean hovered = ProgressionUi.contains(x, y, size, size, mouseX, mouseY);
        int ringCol = locked ? InventoryThemeConfig.disabledBorder()
            : ((slotSelected || hovered) ? InventoryThemeConfig.accent() : borderColor);
        if (slotSelected && !locked) {
            drawCircleRing(g, cx, cy, radius + 4, 1.5f, InventoryThemeConfig.accentSoft(0x99));
            drawCircleRing(g, cx, cy, radius + 2, 1.3f, InventoryThemeConfig.accent());
        } else if (hovered && !locked) {
            drawCircleRing(g, cx, cy, radius + 2, 1.0f, InventoryThemeConfig.accentSoft(0x77));
        }
        drawCircleRing(g, cx, cy, radius, 1.4f, ringCol);

        if (tex != null && !locked) {
            int iconSize = Math.round(size * 0.68f);
            g.blit(tex, cx - iconSize / 2, cy - iconSize / 2, iconSize, iconSize, 0.0f, 0.0f, 64, 64, 64, 64);
            if (!rankLabel.isEmpty()) {
                g.drawCenteredString(s.font(), rankLabel, cx, y + size + 2, InventoryThemeConfig.textBright());
            }
        } else {
            g.drawCenteredString(s.font(), locked ? "🔒" : "+", cx, cy - 4, locked ? InventoryThemeConfig.textDim() : InventoryThemeConfig.text());
        }

        s.hoverHints.add(new HoverHint(x, y, size, size, tip));
        s.customClicks.add(new UiClick(x, y, size, size, onLeft));
        s.customRightClicks.add(new UiClick(x, y, size, size, onRight));
    }

    static void drawCircleRing(GuiGraphics g, int cx, int cy, int r, float thickness, int color) {
        if (r <= 0 || thickness <= 0.0f) {
            return;
        }
        float inner = Math.max(0.0f, r - thickness);
        float outer = r;
        int a = (color >>> 24) & 0xFF;
        int cr = (color >>> 16) & 0xFF;
        int cg = (color >>> 8) & 0xFF;
        int cb = color & 0xFF;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f pose = g.pose().last().pose();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = 48;
        for (int i = 0; i <= steps; i++) {
            double ang = (2.0 * Math.PI * i) / steps;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            buf.addVertex(pose, cx + cos * outer, cy + sin * outer, 0.0f).setColor(cr, cg, cb, a);
            buf.addVertex(pose, cx + cos * inner, cy + sin * inner, 0.0f).setColor(cr, cg, cb, a);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    static int dimArgb(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.round(((argb >> 16) & 0xFF) * factor);
        int g = Math.round(((argb >> 8) & 0xFF) * factor);
        int b = Math.round((argb & 0xFF) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
