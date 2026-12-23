package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import yesman.epicfight.client.events.engine.RenderEngine;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;

/**
 * Renders true pixel-exact Blender-style mesh silhouette outlines directly from the real 3D geometry
 * of a weapon (trident/katana/fangs) or character model inside the 3D Animation Editor Viewport:
 *  - Pass 1 writes the exact alpha-cutout depth mask of the mesh into the viewport depth buffer.
 *  - Pass 2 draws 8 screen-space rim-offset copies behind the mask using Minecraft's RENDERTYPE_OUTLINE_SHADER,
 *    producing a crisp 1:1 silhouette hugging every prong, handle, ribbon, helmet, shoulder, and boot.
 */
public final class ViewportSilhouetteRenderer {
    private static final Map<String, RenderType> RENDER_TYPE_CACHE = new ConcurrentHashMap<>();
    private static final NoOpVertexConsumer NO_OP = new NoOpVertexConsumer();

    private static Field compositeStateField;
    private static Field textureStateField;
    private static Method cutoutTextureMethod;
    private static boolean reflectionReady = false;

    private ViewportSilhouetteRenderer() {}

    private static void initReflection() {
        if (reflectionReady) return;
        reflectionReady = true;
        try {
            Class<?> compositeRtClass = Class.forName("net.minecraft.client.renderer.RenderType$CompositeRenderType");
            compositeStateField = compositeRtClass.getDeclaredField("state");
            compositeStateField.setAccessible(true);

            Class<?> compositeStateClass = Class.forName("net.minecraft.client.renderer.RenderType$CompositeState");
            textureStateField = compositeStateClass.getDeclaredField("textureState");
            textureStateField.setAccessible(true);

            Class<?> emptyTexClass = Class.forName("net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard");
            cutoutTextureMethod = emptyTexClass.getDeclaredMethod("cutoutTexture");
            cutoutTextureMethod.setAccessible(true);
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static ResourceLocation extractTexture(RenderType rt, ResourceLocation fallback) {
        if (rt == null) return fallback;
        String name = rt.toString();
        if (name.contains("glint") || name.contains("shadow") || name.contains("water_mask")) {
            return null;
        }
        initReflection();
        try {
            if (compositeStateField != null && textureStateField != null && cutoutTextureMethod != null
                    && compositeStateField.getDeclaringClass().isInstance(rt)) {
                Object state = compositeStateField.get(rt);
                if (state != null) {
                    Object texState = textureStateField.get(state);
                    if (texState != null) {
                        Object opt = cutoutTextureMethod.invoke(texState);
                        if (opt instanceof Optional<?> optional && optional.isPresent() && optional.get() instanceof ResourceLocation rl) {
                            return rl;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static final class SilhouetteTypes extends RenderStateShard {
        private SilhouetteTypes() {
            super("swamp_vp_sil", () -> {}, () -> {});
        }

        private static RenderType build(ResourceLocation tex, boolean depthOnly) {
            return RenderType.create(
                "swamp_vp_sil_" + (depthOnly ? "d_" : "c_") + Integer.toHexString(tex.hashCode()),
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_OUTLINE_SHADER)
                    .setTextureState(new TextureStateShard(tex, false, false))
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(depthOnly ? DEPTH_WRITE : COLOR_WRITE)
                    .createCompositeState(false)
            );
        }
    }

    private static RenderType getSilhouetteRenderType(ResourceLocation tex, boolean depthOnly) {
        String key = (depthOnly ? "d:" : "c:") + tex;
        return RENDER_TYPE_CACHE.computeIfAbsent(key, k -> SilhouetteTypes.build(tex, depthOnly));
    }

    public static void renderWeaponSilhouette(
        Minecraft mc,
        MultiBufferSource.BufferSource buf,
        AnimationEditorRuntime.CapturedWeaponRender cap,
        float radiusPx,
        int argb
    ) {
        if (mc == null || buf == null || cap == null || cap.stack().isEmpty()) return;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) a = 255;

        buf.endBatch();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        // Pass 1: exact alpha-cutout depth mask at weapon's real position
        SilhouetteBufferSource maskSrc = new SilhouetteBufferSource(buf, TextureAtlas.LOCATION_BLOCKS, true, 255, 255, 255, 255);
        PoseStack maskPs = new PoseStack();
        maskPs.last().pose().set(cap.screenPoseMatrix());
        mc.getItemRenderer().renderStatic(
            cap.stack(),
            cap.displayContext(),
            LightTexture.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY,
            maskPs,
            maskSrc,
            mc.level,
            0
        );
        buf.endBatch();

        // Pass 2: 8-direction screen-space rim strictly behind the depth mask
        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        SilhouetteBufferSource colorSrc = new SilhouetteBufferSource(buf, TextureAtlas.LOCATION_BLOCKS, false, r, g, b, a);
        for (int k = 0; k < 8; k++) {
            double ang = (Math.PI * 2.0 * k) / 8.0;
            float dx = (float) Math.cos(ang) * radiusPx;
            float dy = (float) Math.sin(ang) * radiusPx;
            PoseStack ps = new PoseStack();
            ps.translate(dx, dy, -400.0f);
            ps.last().pose().mul(cap.screenPoseMatrix());
            mc.getItemRenderer().renderStatic(
                cap.stack(),
                cap.displayContext(),
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,
                ps,
                colorSrc,
                mc.level,
                0
            );
        }
        buf.endBatch();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    public static void renderCharacterSilhouette(
        Minecraft mc,
        MultiBufferSource.BufferSource buf,
        LocalPlayerPatch patch,
        Matrix4f baseViewMat,
        float radiusPx,
        int argb
    ) {
        if (mc == null || mc.player == null || buf == null || patch == null || baseViewMat == null) return;
        var p = mc.player;
        var vanillaRenderer = mc.getEntityRenderDispatcher().getRenderer(p);
        if (vanillaRenderer == null) return;
        ResourceLocation fallbackSkin = p.getSkin().texture();

        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) a = 255;

        buf.endBatch();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        // Pass 1: exact character/armor depth mask
        SilhouetteBufferSource maskSrc = new SilhouetteBufferSource(buf, fallbackSkin, true, 255, 255, 255, 255);
        PoseStack maskPs = new PoseStack();
        maskPs.last().pose().set(baseViewMat);
        RenderEngine.getInstance().renderEntityArmatureModel(p, patch, vanillaRenderer, maskSrc, maskPs, LightTexture.FULL_BRIGHT, 1.0f);
        buf.endBatch();

        // Pass 2: 8-direction screen-space rim strictly behind the depth mask
        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        SilhouetteBufferSource colorSrc = new SilhouetteBufferSource(buf, fallbackSkin, false, r, g, b, a);
        for (int k = 0; k < 8; k++) {
            double ang = (Math.PI * 2.0 * k) / 8.0;
            float dx = (float) Math.cos(ang) * radiusPx;
            float dy = (float) Math.sin(ang) * radiusPx;
            PoseStack ps = new PoseStack();
            ps.translate(dx, dy, -400.0f);
            ps.last().pose().mul(baseViewMat);
            RenderEngine.getInstance().renderEntityArmatureModel(p, patch, vanillaRenderer, colorSrc, ps, LightTexture.FULL_BRIGHT, 1.0f);
        }
        buf.endBatch();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
    }

    private static final class SilhouetteBufferSource implements MultiBufferSource {
        private final MultiBufferSource.BufferSource inner;
        private final ResourceLocation fallbackTex;
        private final boolean depthOnly;
        private final int r, g, b, a;

        SilhouetteBufferSource(MultiBufferSource.BufferSource inner, ResourceLocation fallbackTex, boolean depthOnly, int r, int g, int b, int a) {
            this.inner = inner;
            this.fallbackTex = fallbackTex;
            this.depthOnly = depthOnly;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }

        @Override
        public VertexConsumer getBuffer(RenderType rt) {
            ResourceLocation tex = extractTexture(rt, fallbackTex);
            if (tex == null) return NO_OP;
            RenderType silRt = getSilhouetteRenderType(tex, depthOnly);
            return new SilhouetteVertexConsumer(inner.getBuffer(silRt), r, g, b, a);
        }
    }

    private static final class SilhouetteVertexConsumer implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int r, g, b, a;

        SilhouetteVertexConsumer(VertexConsumer delegate, int r, int g, int b, int a) {
            this.delegate = delegate;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            delegate.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public void addVertex(
            float x, float y, float z,
            int color,
            float u, float v,
            int packedOverlay,
            int packedLight,
            float nx, float ny, float nz
        ) {
            delegate.addVertex(x, y, z).setUv(u, v).setColor(r, g, b, a);
        }
    }

    private static final class NoOpVertexConsumer implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) { return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        @Override public void addVertex(float x, float y, float z, int color, float u, float v, int packedOverlay, int packedLight, float nx, float ny, float nz) {}
    }
}
