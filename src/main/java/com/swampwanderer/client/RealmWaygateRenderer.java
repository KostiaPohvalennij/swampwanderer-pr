package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.swampwanderer.block.RealmWaygateBlock;
import com.swampwanderer.block.RealmWaygateBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders the glowing mystical portal curtain inside the Realm Waygate arch
 * and an optional floating destination name above named portals.
 */
public class RealmWaygateRenderer implements BlockEntityRenderer<RealmWaygateBlockEntity> {
    private static final ResourceLocation PORTAL_TEX =
        ResourceLocation.fromNamespaceAndPath("irons_spellbooks", "textures/entity/portal/pocket_dimension_portal_square.png");

    public RealmWaygateRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(
        RealmWaygateBlockEntity be,
        float partialTick,
        PoseStack ps,
        MultiBufferSource buffers,
        int packedLight,
        int packedOverlay
    ) {
        if (!be.isLinked()) {
            return;
        }
        Direction facing = be.getBlockState().getValue(RealmWaygateBlock.FACING);
        float time = (be.getLevel() != null ? be.getLevel().getGameTime() : 0L) + partialTick;
        float pulse = 0.78f + 0.22f * Mth.sin(time * 0.09f);
        int alpha = Math.round(190 * pulse);

        ps.pushPose();
        ps.translate(0.5, 0.0, 0.5);
        float rotY = switch (facing) {
            case SOUTH -> 180.0f;
            case WEST -> 90.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
        ps.mulPose(Axis.YP.rotationDegrees(rotY));
        // Align with the inner plane of irons_spellbooks:block/portal_frame (z = 13..16 -> local +0.34)
        ps.translate(0.0, 0.0, 0.38);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(PORTAL_TEX));
        PoseStack.Pose pose = ps.last();
        Matrix4f mat = pose.pose();
        float hw = 0.42f;
        float y0 = 0.08f;
        float y1 = 1.88f;
        int r = 170;
        int g = 110;
        int b = 255;
        int fullBright = 0xF000F0;

        // Front face
        vc.addVertex(mat, -hw, y0, 0.0f).setColor(r, g, b, alpha).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, 1);
        vc.addVertex(mat,  hw, y0, 0.0f).setColor(r, g, b, alpha).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, 1);
        vc.addVertex(mat,  hw, y1, 0.0f).setColor(r, g, b, alpha).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, 1);
        vc.addVertex(mat, -hw, y1, 0.0f).setColor(r, g, b, alpha).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, 1);
        // Back face
        vc.addVertex(mat, -hw, y1, -0.01f).setColor(r, g, b, alpha).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, -1);
        vc.addVertex(mat,  hw, y1, -0.01f).setColor(r, g, b, alpha).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, -1);
        vc.addVertex(mat,  hw, y0, -0.01f).setColor(r, g, b, alpha).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, -1);
        vc.addVertex(mat, -hw, y0, -0.01f).setColor(r, g, b, alpha).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(fullBright).setNormal(pose, 0, 0, -1);
        ps.popPose();

        // Floating label above named portals (helps orient inside Realm Between Realms)
        String name = be.getPortalName();
        if (!name.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.player.distanceToSqr(be.getBlockPos().getCenter()) <= 32.0 * 32.0) {
                ps.pushPose();
                ps.translate(0.5, 2.35, 0.5);
                ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                ps.scale(0.024f, -0.024f, 0.024f);
                Font font = mc.font;
                Component comp = Component.literal(name);
                float x = -font.width(comp) / 2.0f;
                font.drawInBatch(comp, x, 0, 0xFFE8D4FF, false, ps.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x770C0A14, fullBright);
                ps.popPose();
            }
        }
    }
}
