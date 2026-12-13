package com.swampwanderer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.entity.VineFangProjectileEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders the thrown Twin Bog-Iron Fang dagger and the 3D swamp vine tethering it to the player's hand.
 */
public class VineFangProjectileRenderer extends EntityRenderer<VineFangProjectileEntity> {
    private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private final ItemRenderer itemRenderer;
    private final ItemStack rightDaggerStack;
    private final ItemStack leftDaggerStack;

    public VineFangProjectileRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.itemRenderer = ctx.getItemRenderer();
        this.rightDaggerStack = new ItemStack(SwampWandererMod.TWIN_BOG_IRON_FANGS.get());
        this.leftDaggerStack = new ItemStack(SwampWandererMod.TWIN_BOG_IRON_FANGS_OFFHAND.get());
    }

    @Override
    public void render(VineFangProjectileEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw + 180.0f));
        poseStack.mulPose(Axis.XP.rotationDegrees(-pitch + 90.0f));
        if (entity.getState() == VineFangProjectileEntity.STATE_FLYING) {
            poseStack.mulPose(Axis.YP.rotationDegrees((entity.tickCount + partialTick) * 24.0f));
        }
        poseStack.scale(1.1f, 1.1f, 1.1f);
        ItemStack activeStack = entity.isLeftHand() ? this.leftDaggerStack : this.rightDaggerStack;
        ItemDisplayContext displayCtx = entity.isLeftHand() ? ItemDisplayContext.FIXED : ItemDisplayContext.NONE;
        this.itemRenderer.renderStatic(
            activeStack,
            displayCtx,
            packedLight,
            OverlayTexture.NO_OVERLAY,
            poseStack,
            buffer,
            entity.level(),
            entity.getId()
        );
        poseStack.popPose();

        Player owner = entity.getOwnerPlayer();
        if (owner != null) {
            renderVineTether(entity, owner, partialTick, poseStack, buffer, packedLight);
        }
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private void renderVineTether(
        VineFangProjectileEntity entity,
        Player owner,
        float partialTick,
        PoseStack poseStack,
        MultiBufferSource buffer,
        int packedLight
    ) {
        Vec3 entityPos = entity.getPosition(partialTick);
        Vec3 handWorld = getPlayerHandPos(owner, entity.isLeftHand(), partialTick);
        Vec3 relStart = handWorld.subtract(entityPos);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        Matrix4f mat = poseStack.last().pose();

        int segments = 14;
        boolean taut = entity.getState() == VineFangProjectileEntity.STATE_ANCHORED_BLOCK
            || entity.getState() == VineFangProjectileEntity.STATE_PULLING_MOB;
        double sag = taut ? 0.05 : 0.35;

        Vec3 prev = relStart;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            double curve = Math.sin(t * Math.PI) * sag;
            Vec3 cur = new Vec3(
                relStart.x * (1.0 - t),
                relStart.y * (1.0 - t) - curve,
                relStart.z * (1.0 - t)
            );
            drawVineSegment(vc, mat, prev, cur, 0.045f, i % 2 == 0);
            prev = cur;
        }
    }

    private static Vec3 getPlayerHandPos(Player owner, boolean leftHand, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = owner == mc.player && mc.options.getCameraType().isFirstPerson();
        float sideSign = leftHand ? -1.0f : 1.0f;
        if (owner.getMainArm() == HumanoidArm.LEFT) {
            sideSign = -sideSign;
        }

        if (firstPerson) {
            Vec3 eye = owner.getEyePosition(partialTick);
            Vec3 look = owner.getViewVector(partialTick);
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() < 1.0E-4) {
                right = new Vec3(1.0, 0.0, 0.0);
            } else {
                right = right.normalize();
            }
            return eye.add(right.scale(sideSign * 0.34)).add(look.scale(0.35)).add(0.0, -0.22, 0.0);
        }

        double px = Mth.lerp(partialTick, owner.xo, owner.getX());
        double py = Mth.lerp(partialTick, owner.yo, owner.getY());
        double pz = Mth.lerp(partialTick, owner.zo, owner.getZ());
        float bodyYawRad = Mth.lerp(partialTick, owner.yBodyRotO, owner.yBodyRot) * Mth.DEG_TO_RAD;
        double rightX = -Math.cos(bodyYawRad) * sideSign * 0.38;
        double rightZ = -Math.sin(bodyYawRad) * sideSign * 0.38;
        return new Vec3(px + rightX, py + owner.getBbHeight() * 0.62, pz + rightZ);
    }

    private static void drawVineSegment(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float halfW, boolean altShade) {
        int r = altShade ? 34 : 48;
        int g = altShade ? 54 : 74;
        int bl = altShade ? 22 : 32;
        int al = 255;

        Vec3 dir = b.subtract(a);
        Vec3 perp1 = dir.cross(new Vec3(0.0, 1.0, 0.0));
        if (perp1.lengthSqr() < 1.0E-5) {
            perp1 = new Vec3(1.0, 0.0, 0.0);
        } else {
            perp1 = perp1.normalize().scale(halfW);
        }
        Vec3 perp2 = dir.cross(perp1);
        if (perp2.lengthSqr() < 1.0E-5) {
            perp2 = new Vec3(0.0, halfW, 0.0);
        } else {
            perp2 = perp2.normalize().scale(halfW);
        }

        addQuad(vc, mat, a.subtract(perp1), a.add(perp1), b.add(perp1), b.subtract(perp1), r, g, bl, al);
        addQuad(vc, mat, a.subtract(perp2), a.add(perp2), b.add(perp2), b.subtract(perp2), r, g, bl, al);
    }

    private static void addQuad(
        VertexConsumer vc,
        Matrix4f mat,
        Vec3 v0, Vec3 v1, Vec3 v2, Vec3 v3,
        int r, int g, int b, int a
    ) {
        vc.addVertex(mat, (float) v0.x, (float) v0.y, (float) v0.z).setColor(r, g, b, a).setUv(0.0f, 0.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) v1.x, (float) v1.y, (float) v1.z).setColor(r, g, b, a).setUv(1.0f, 0.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) v2.x, (float) v2.y, (float) v2.z).setColor(r, g, b, a).setUv(1.0f, 1.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0.0f, 1.0f, 0.0f);
        vc.addVertex(mat, (float) v3.x, (float) v3.y, (float) v3.z).setColor(r, g, b, a).setUv(0.0f, 1.0f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0.0f, 1.0f, 0.0f);
    }

    @Override
    public ResourceLocation getTextureLocation(VineFangProjectileEntity entity) {
        return WHITE_TEX;
    }
}
