package com.swampwanderer.client;

import com.swampwanderer.classes.ClassType;
import com.swampwanderer.classes.SubclassType;
import com.swampwanderer.client.ProgressionScreen.Tab;
import com.swampwanderer.client.ProgressionScreen.UiClick;
import com.swampwanderer.client.ProgressionTreeLayout.NodeKind;
import com.swampwanderer.client.ProgressionTreeLayout.TreeNode;
import com.swampwanderer.progression.ProgressionCombatHudPayloads.SwitchClassSlotPayload;
import com.swampwanderer.progression.ProgressionConfig.ActiveNodeLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Mouse, drag, zoom/pan, node hit-testing, and keyboard input handling for {@link ProgressionScreen}.
 */
final class ProgressionInputController {
    private ProgressionInputController() {}

    static float screenToWorldX(ProgressionScreen s, double mouseX) {
        float centerX = s.canvasX + s.canvasW * 0.5f + s.panX * s.zoom;
        return (float) ((mouseX - centerX) / s.zoom);
    }

    static float screenToWorldY(ProgressionScreen s, double mouseY) {
        float centerY = s.canvasY + s.canvasH * 0.5f + s.panY * s.zoom;
        return (float) ((mouseY - centerY) / s.zoom);
    }

    private static void clampAndSetPan(ProgressionScreen s, float targetX, float targetY) {
        float minX = 0.0f;
        float maxX = 0.0f;
        float minY = 0.0f;
        float maxY = 0.0f;
        for (TreeNode node : s.currentGraph.nodes()) {
            minX = Math.min(minX, node.x());
            maxX = Math.max(maxX, node.x());
            minY = Math.min(minY, node.y());
            maxY = Math.max(maxY, node.y());
        }
        float loX = Math.min(-420.0f, -maxX - 90.0f);
        float hiX = Math.max(420.0f, -minX + 90.0f);
        float loY = Math.min(-420.0f, -maxY - 90.0f);
        float hiY = Math.max(420.0f, -minY + 90.0f);
        s.panX = Math.max(loX, Math.min(hiX, targetX));
        s.panY = Math.max(loY, Math.min(hiY, targetY));
    }

    static TreeNode findNodeAt(ProgressionScreen s, double mouseX, double mouseY) {
        float centerX = s.canvasX + s.canvasW * 0.5f + s.panX * s.zoom;
        float centerY = s.canvasY + s.canvasH * 0.5f + s.panY * s.zoom;
        for (int i = s.currentGraph.nodes().size() - 1; i >= 0; i--) {
            TreeNode node = s.currentGraph.nodes().get(i);
            float nx = centerX + node.x() * s.zoom;
            float ny = centerY + node.y() * s.zoom;
            int half = Math.max(8, Math.round(node.size() * 0.5f * s.zoom));
            if (ProgressionUi.contains(Math.round(nx) - half, Math.round(ny) - half, half * 2, half * 2, mouseX, mouseY)) {
                return node;
            }
        }
        return null;
    }

    static boolean mouseClicked(ProgressionScreen s, double mouseX, double mouseY, int button) {
        if (s.pickerOpen) {
            if (s.pickerSearchBox != null && s.pickerSearchBox.mouseClicked(mouseX, mouseY, button)) {
                s.setFocused(s.pickerSearchBox);
                return true;
            }
            if (button == 0) {
                for (UiClick click : s.customClicks) {
                    if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                        s.playClick();
                        click.action().run();
                        return true;
                    }
                }
            }
            return true;
        }

        if (s.ctxOpen) {
            if (button == 0) {
                for (UiClick click : s.customClicks) {
                    if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                        s.playClick();
                        click.action().run();
                        return true;
                    }
                }
            }
            s.ctxOpen = false;
            return true;
        }

        if (button == 0) {
            for (int i = s.customClicks.size() - 1; i >= 0; i--) {
                UiClick click = s.customClicks.get(i);
                if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                    s.playClick();
                    click.action().run();
                    return true;
                }
            }
        } else if (button == 1) {
            for (int i = s.customRightClicks.size() - 1; i >= 0; i--) {
                UiClick click = s.customRightClicks.get(i);
                if (ProgressionUi.contains(click.x(), click.y(), click.w(), click.h(), mouseX, mouseY)) {
                    s.playClick();
                    click.action().run();
                    return true;
                }
            }
        }

        if (s.superMouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (ProgressionUi.contains(s.canvasX, s.canvasY, s.canvasW, s.canvasH, mouseX, mouseY)) {
            TreeNode hit = findNodeAt(s, mouseX, mouseY);
            if (s.editMode && s.isTreeTab()) {
                if (button == 1) {
                    s.playClick();
                    ProgressionEditTreeController.openContextMenu(s, (int) mouseX, (int) mouseY, hit);
                    return true;
                }
                if (button == 0 && s.isEditableNode(hit)) {
                    ResourceLocation hitId = s.nodeEntryId(hit);
                    if (s.incompatibleSourceSkillId != null && s.editDraft != null && s.activeTab == Tab.ACTIVE) {
                        s.playClick();
                        s.editDraft.toggleIncompatiblePair(s.incompatibleSourceSkillId, hitId);
                        s.incompatibleSourceSkillId = null;
                        return true;
                    }
                    if (s.linkingChildSkillId != null) {
                        s.playClick();
                        ProgressionEditTreeController.toggleDependency(s, s.linkingChildSkillId, hitId);
                        s.linkingChildSkillId = null;
                        return true;
                    }
                    if (Screen.hasShiftDown() && s.isEditableNode(s.getSelectedNode())) {
                        s.playClick();
                        ProgressionEditTreeController.toggleDependency(s, s.nodeEntryId(s.getSelectedNode()), hitId);
                        return true;
                    }
                    s.draggingSkillId = hitId;
                    s.selectedNodeId = hit.nodeId();
                    s.totalDragDistance = 0.0;
                    return true;
                }
            }
            if (s.activeTab == Tab.SPECIALIZATION && button == 1) {
                if (s.editingClassSlot != -1) {
                    s.editingClassSlot = -1;
                    s.playClick();
                    return true;
                }
                if ("overview".equals(s.selectedClassTreeId) && hit != null) {
                    if (hit.kind() == NodeKind.SPEC_BASE) {
                        ClassType base = ProgressionTreeLayout.specBase(hit);
                        if (base == ClassType.WARRIOR || base == ClassType.MAGE || base == ClassType.DUELIST || base == ClassType.BATTLE_MAGE) {
                            s.selectedClassTreeId = base.id();
                            s.selectedNodeId = null;
                            s.panX = 0.0f;
                            s.panY = 0.0f;
                            s.descScroll = 0;
                            s.rebuildGraphAndSelection();
                            ProgressionInspectorView.syncInspectorButtons(s);
                            s.playClick();
                            return true;
                        }
                    } else if (hit.kind() == NodeKind.SPEC_SUB) {
                        SubclassType sub = ProgressionTreeLayout.specSubclass(hit);
                        if (sub != null) {
                            s.selectedClassTreeId = sub.id();
                            s.selectedNodeId = null;
                            s.panX = 0.0f;
                            s.panY = 0.0f;
                            s.descScroll = 0;
                            s.rebuildGraphAndSelection();
                            ProgressionInspectorView.syncInspectorButtons(s);
                            s.playClick();
                            return true;
                        }
                    }
                } else if (!"overview".equals(s.selectedClassTreeId) && hit == null) {
                    s.selectedClassTreeId = "overview";
                    s.selectedNodeId = null;
                    s.panX = 0.0f;
                    s.panY = 0.0f;
                    s.descScroll = 0;
                    s.rebuildGraphAndSelection();
                    ProgressionInspectorView.syncInspectorButtons(s);
                    s.playClick();
                    return true;
                }
            }
            if (button == 0) {
                s.draggingCanvas = true;
                s.totalDragDistance = 0.0;
                return true;
            }
        }
        return false;
    }

    static boolean mouseDragged(ProgressionScreen s, double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (s.pickerOpen) {
            return true;
        }
        if (s.draggingSkillId != null && button == 0 && s.editMode && s.editDraft != null) {
            s.totalDragDistance += Math.hypot(dragX, dragY);
            float wx = ProgressionTreeLayout.snapToGrid(screenToWorldX(s, mouseX));
            float wy = ProgressionTreeLayout.snapToGrid(screenToWorldY(s, mouseY));
            ActiveNodeLayout old = s.getLayoutViewForTab(s.editDraft).get(s.draggingSkillId);
            if (old != null) {
                s.putNodeForTab(s.editDraft, s.draggingSkillId, new ActiveNodeLayout(wx, wy, old.dependencies()));
                s.rebuildGraphAndSelection();
            }
            return true;
        }
        if (s.draggingCanvas && button == 0) {
            s.totalDragDistance += Math.hypot(dragX, dragY);
            clampAndSetPan(s, s.panX + (float) dragX / s.zoom, s.panY + (float) dragY / s.zoom);
            return true;
        }
        return s.superMouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    static boolean mouseReleased(ProgressionScreen s, double mouseX, double mouseY, int button) {
        if (button == 0 && s.draggingSkillId != null) {
            s.draggingSkillId = null;
            s.playClick();
            return true;
        }
        if (button == 0 && s.draggingCanvas) {
            s.draggingCanvas = false;
            if (s.totalDragDistance < 5.0
                && ProgressionUi.contains(s.canvasX, s.canvasY, s.canvasW, s.canvasH, mouseX, mouseY)) {
                TreeNode clicked = findNodeAt(s, mouseX, mouseY);
                if (s.activeTab == Tab.SPECIALIZATION && "overview".equals(s.selectedClassTreeId) && s.editingClassSlot != -1) {
                    if (clicked != null && ProgressionClassTabView.isNodeEligibleForSlot(clicked, s.editingClassSlot)) {
                        int reqLv = clicked.kind() == NodeKind.SPEC_BASE
                            ? ProgressionTreeLayout.specBase(clicked).requiredLevel()
                            : ProgressionTreeLayout.specSubclass(clicked).requiredLevel();
                        if (ProgressionClientState.getRpgLevel() >= reqLv) {
                            String targetId = clicked.kind() == NodeKind.SPEC_BASE
                                ? ProgressionTreeLayout.specBase(clicked).id()
                                : ProgressionTreeLayout.specSubclass(clicked).id();
                            PacketDistributor.sendToServer(new SwitchClassSlotPayload(s.editingClassSlot, targetId));
                            s.editingClassSlot = -1;
                            s.selectedNodeId = null;
                            s.playClick();
                            ProgressionInspectorView.syncInspectorButtons(s);
                            return true;
                        }
                    }
                    s.editingClassSlot = -1;
                    s.playClick();
                    return true;
                }
                if (clicked != null && clicked.selectable()) {
                    s.playClick();
                    s.selectedNodeId = clicked.nodeId();
                    s.pendingAdvanceStat = null;
                    s.descScroll = 0;
                    ProgressionInspectorView.syncInspectorButtons(s);
                    return true;
                } else if (clicked != null && clicked.kind() == NodeKind.CATEGORY_HUB && clicked.passiveStat() != null) {
                    String nextStepId = s.findNextPassiveStepId(clicked.passiveStat(), s.activeConfig());
                    if (nextStepId != null) {
                        s.playClick();
                        s.selectedNodeId = nextStepId;
                        s.pendingAdvanceStat = null;
                        s.descScroll = 0;
                        ProgressionInspectorView.syncInspectorButtons(s);
                        return true;
                    }
                } else {
                    s.selectedNodeId = null;
                    s.linkingChildSkillId = null;
                    s.incompatibleSourceSkillId = null;
                }
            }
            return true;
        }
        return s.superMouseReleased(mouseX, mouseY, button);
    }

    static boolean mouseScrolled(ProgressionScreen s, double mouseX, double mouseY, double scrollX, double scrollY) {
        if (s.pickerOpen) {
            s.pickerScroll = Math.max(0, s.pickerScroll - (int) (scrollY * 18));
            return true;
        }
        if (ProgressionUi.contains(ProgressionScreen.RAIL_W + 1, s.canvasY, ProgressionScreen.DRAWER_W, s.canvasH, mouseX, mouseY)) {
            s.drawerBuffsScroll = Math.max(0, Math.min(s.drawerBuffsMaxScroll, s.drawerBuffsScroll - (int) (scrollY * 14)));
            return true;
        }
        if (s.activeTab == Tab.MAGIC && !s.editMode) {
            int leftW = Math.min(220, Math.max(150, (int) (s.canvasW * 0.42f)));
            int leftX = s.canvasX + 6;
            if (ProgressionUi.contains(leftX, s.canvasY + 6, leftW, s.canvasH - 12, mouseX, mouseY)) {
                s.magicGridScroll = Math.max(0, s.magicGridScroll - (int) (scrollY * 22));
                return true;
            }
            if (ProgressionUi.contains(s.inspX, s.inspY, s.canvasX + s.canvasW - 6 - s.inspX, s.inspH, mouseX, mouseY)) {
                s.descScroll = Math.max(0, s.descScroll - (int) (scrollY * 14));
                return true;
            }
            return true;
        }
        if (s.getSelectedNode() != null
            && ProgressionUi.contains(s.inspX, s.inspY, ProgressionScreen.FLOATING_INSP_W, s.inspH, mouseX, mouseY)) {
            s.descScroll = Math.max(0, s.descScroll - (int) (scrollY * 14));
            return true;
        }
        if (ProgressionUi.contains(s.canvasX, s.canvasY, s.canvasW, s.canvasH, mouseX, mouseY)) {
            float factor = scrollY > 0 ? 1.12f : 0.89f;
            s.zoom = Math.max(0.55f, Math.min(1.50f, s.zoom * factor));
            return true;
        }
        return s.superMouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    static boolean keyPressed(ProgressionScreen s, int keyCode, int scanCode, int modifiers) {
        if (s.pickerOpen) {
            if (keyCode == 256) {
                ProgressionEditTreeController.closeSkillPicker(s);
                return true;
            }
            return s.superKeyPressed(keyCode, scanCode, modifiers);
        }
        if (s.ctxOpen && keyCode == 256) {
            s.ctxOpen = false;
            return true;
        }
        if (s.getSelectedNode() != null && keyCode == 256) {
            s.selectedNodeId = null;
            s.linkingChildSkillId = null;
            s.incompatibleSourceSkillId = null;
            return true;
        }
        Minecraft mc = s.mc();
        if (mc != null && (mc.options.keyInventory.matches(keyCode, scanCode)
            || InventoryTabsHandler.OPEN_PROGRESSION_KEY.matches(keyCode, scanCode))) {
            s.onClose();
            return true;
        }
        return s.superKeyPressed(keyCode, scanCode, modifiers);
    }
}
