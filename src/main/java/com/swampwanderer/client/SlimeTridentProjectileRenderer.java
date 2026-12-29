package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.SlimeTridentProjectileEntity;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders the thrown Bloodsand Bastion trident along with a translucent blue-cyan slime tether
 * connecting the thrower's right hand to the bottom of the trident.
 */
public class SlimeTridentProjectileRenderer extends EntityRenderer<SlimeTridentProjectileEntity> {
    private final ItemRenderer itemRenderer;
    private final ItemStack tridentStack;

    public SlimeTridentProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
        this.tridentStack = new ItemStack(SwampWandererMod.BLOODSAND_BASTION.get());
    }

    @Override
    public void render(
        SlimeTridentProjectileEntity entity,
        float entityYaw,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource buffer,
        int packedLight
    ) {
        // Model bloodsand_bastion.json has prongs pointing along +Y, pommel along -Y.
        // Align +Y strictly along the flight velocity vector (prongs-first!).
        Vec3 dir = entity.getDeltaMovement();
        if (dir.lengthSqr() < 1.0E-5) {
            dir = new Vec3(0.0, 0.0, 1.0);
        } else {
            dir = dir.normalize();
        }
        // When returning, keep prongs pointing away from the player (along -velocity)
        Vec3 prongDir = entity.isReturning() ? dir.scale(-1.0) : dir;
        double horiz = Math.sqrt(prongDir.x * prongDir.x + prongDir.z * prongDir.z);
        float yawDeg = (float) Math.toDegrees(Math.atan2(prongDir.x, prongDir.z));
        float pitchDeg = (float) Math.toDegrees(Math.atan2(prongDir.y, horiz));

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(yawDeg));
        // Flip 180 deg relative to +90 - pitch so the 3-prong blade flies FORWARD instead of the pommel!
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f - pitchDeg));
        // Use ItemDisplayContext.NONE so the model's raw +Y axis (prongs) isn't rotated -45 deg Z by the "fixed" display preset!
        this.itemRenderer.renderStatic(
            this.tridentStack,
            ItemDisplayContext.NONE,
            packedLight,
            OverlayTexture.NO_OVERLAY,
            poseStack,
            buffer,
            entity.level(),
            entity.getId()
        );
        poseStack.popPose();

        // Draw translucent slime tether from owner's right hand to the bottom/butt of the trident
        Entity owner = entity.level().getEntity(entity.getOwnerEntityId());
        if (owner instanceof Player p) {
            double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
            double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
            double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());

            double ox = Mth.lerp(partialTick, p.xo, p.getX());
            double oy = Mth.lerp(partialTick, p.yo, p.getY()) + p.getBbHeight() * 0.62;
            double oz = Mth.lerp(partialTick, p.zo, p.getZ());
            float bodyRad = (float) Math.toRadians(Mth.lerp(partialTick, p.yBodyRotO, p.yBodyRot));
            ox -= Math.cos(bodyRad) * 0.36;
            oz -= Math.sin(bodyRad) * 0.36;

            Vec3 buttLocal = prongDir.scale(-0.85);
            Vec3 handLocal = new Vec3(ox - ex, oy - ey, oz - ez);

            renderSlimeTether(poseStack, buffer, handLocal, buttLocal, packedLight);
        }
    }

    private static void renderSlimeTether(PoseStack poseStack, MultiBufferSource buffer, Vec3 from, Vec3 to, int packedLight) {
        var vc = buffer.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(
            ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png")
        ));
        Matrix4f mat = poseStack.last().pose();
        int segs = 10;
        double hw = 0.055;
        Vec3 diff = to.subtract(from);
        Vec3 side = diff.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1.0E-5) {
            side = new Vec3(1, 0, 0);
        } else {
            side = side.normalize();
        }
        Vec3 up = side.cross(diff.normalize()).normalize();

        for (int i = 0; i < segs; i++) {
            double t0 = i / (double) segs;
            double t1 = (i + 1) / (double) segs;
            double sag0 = Math.sin(t0 * Math.PI) * -0.18;
            double sag1 = Math.sin(t1 * Math.PI) * -0.18;
            Vec3 a = from.lerp(to, t0).add(0.0, sag0, 0.0);
            Vec3 b = from.lerp(to, t1).add(0.0, sag1, 0.0);
            emitRibbon(vc, mat, a, b, side.scale(hw), 62, 182, 235, 200, packedLight);
            emitRibbon(vc, mat, a, b, up.scale(hw), 90, 210, 255, 165, packedLight);
        }
    }

    private static void emitRibbon(com.mojang.blaze3d.vertex.VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, Vec3 o, int r, int g, int bl, int al, int light) {
        vc.addVertex(mat, (float) (a.x - o.x), (float) (a.y - o.y), (float) (a.z - o.z))
            .setColor(r, g, bl, al).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) (a.x + o.x), (float) (a.y + o.y), (float) (a.z + o.z))
            .setColor(r, g, bl, al).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) (b.x + o.x), (float) (b.y + o.y), (float) (b.z + o.z))
            .setColor(r, g, bl, al).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) (b.x - o.x), (float) (b.y - o.y), (float) (b.z - o.z))
            .setColor(r, g, bl, al).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
    }

    @Override
    public ResourceLocation getTextureLocation(SlimeTridentProjectileEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
