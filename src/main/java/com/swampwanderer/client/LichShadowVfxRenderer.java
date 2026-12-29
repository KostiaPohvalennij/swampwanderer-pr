package com.swampwanderer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightSkillBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class LichShadowVfxRenderer {
    private static final ResourceLocation SHADOW_POOL_TEXTURE =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/vfx/shadow_step_pool.png");
    private static final ResourceLocation ELDRITCH_CORE_RED =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/vfx/eldritch_blast_core_red.png");
    private static final ResourceLocation ELDRITCH_OVERLAY_RED =
        ResourceLocation.fromNamespaceAndPath(SwampWandererMod.MODID, "textures/vfx/eldritch_blast_overlay_red.png");
    private static final ResourceLocation TIME_TRAVEL_ICON =
        ResourceLocation.fromNamespaceAndPath("wom", "textures/gui/skills/dodge/time_travel.png");
    private static final ResourceLocation[] CYLINDER_TEXTURES = new ResourceLocation[7];
    private static final ResourceLocation[] WOM_BLACKHOLE_START_FRAMES = new ResourceLocation[21];
    private static final ResourceLocation[] WOM_BLACKHOLE_END_FRAMES = new ResourceLocation[25];
    static {
        for (int i = 0; i <= 6; i++) {
            CYLINDER_TEXTURES[i] = ResourceLocation.fromNamespaceAndPath(
                SwampWandererMod.MODID, "textures/gui/revolver_cylinder_" + i + ".png"
            );
        }
        for (int i = 0; i < 21; i++) {
            WOM_BLACKHOLE_START_FRAMES[i] = ResourceLocation.fromNamespaceAndPath(
                "wom", String.format("textures/particle/antitheus/blackhole/start/%04d.png", i)
            );
        }
        for (int i = 0; i < 25; i++) {
            WOM_BLACKHOLE_END_FRAMES[i] = ResourceLocation.fromNamespaceAndPath(
                "wom", String.format("textures/particle/antitheus/blackhole/end/%04d.png", 34 + i)
            );
        }
    }

    private static final List<StepTrail> STEP_TRAILS = new ArrayList<>();
    private static final List<ShotBeam> SHOT_BEAMS = new ArrayList<>();
    private static final List<BlackHoleRift> BLACKHOLE_RIFTS = new ArrayList<>();
    private static final List<GroundShadowNode> GROUND_TRAILS = new ArrayList<>();
    private static final Map<UUID, Vec3> LAST_SHADOW_POS = new HashMap<>();
    private static int clientAmmo = 6;
    private static float clientReloadProgress = 0.0f;
    private static float clientChargeProgress = 0.0f;
    private static int clientBackstabCd = 0;
    private static int clientBackstabMaxCd = 60;
    private static boolean clientBackstabLocked = false;
    private static float aimZoomFactor = 0.0f;

    @SubscribeEvent
    public static void onComputeFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
        float target = InventoryTabsHandler.isLichRevolverStanceHeld() ? 1.0f : 0.0f;
        aimZoomFactor += (target - aimZoomFactor) * 0.25f;
        if (aimZoomFactor > 0.005f) {
            event.setFOV(event.getFOV() * Mth.lerp(aimZoomFactor, 1.0d, 0.78d));
        }
    }

    public static void setClientAmmo(int ammo) {
        setClientAmmo(ammo, 0.0f);
    }

    public static void setClientAmmo(int ammo, float reloadProgress) {
        clientAmmo = Mth.clamp(ammo, 0, 6);
        clientReloadProgress = Mth.clamp(reloadProgress, 0.0f, 1.0f);
    }

    public static void setClientChargeProgress(float progress) {
        clientChargeProgress = Mth.clamp(progress, 0.0f, 1.0f);
    }

    public static void setBackstabState(int cooldownTicks, int maxCooldownTicks, boolean locked) {
        clientBackstabCd = Math.max(0, cooldownTicks);
        clientBackstabMaxCd = Math.max(1, maxCooldownTicks);
        clientBackstabLocked = locked;
    }

    public static boolean isBackstabLocked() {
        return clientBackstabLocked;
    }

    public static void resetClientState() {
        STEP_TRAILS.clear();
        SHOT_BEAMS.clear();
        BLACKHOLE_RIFTS.clear();
        GROUND_TRAILS.clear();
        LAST_SHADOW_POS.clear();
        clientAmmo = 6;
        clientReloadProgress = 0.0f;
        clientChargeProgress = 0.0f;
        clientBackstabCd = 0;
        clientBackstabMaxCd = 60;
        clientBackstabLocked = false;
        aimZoomFactor = 0.0f;
    }

    public static void addShotBeam(boolean charged, double startX, double startY, double startZ, double endX, double endY, double endZ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        Vec3 start = new Vec3(startX, startY, startZ);
        Vec3 end = new Vec3(endX, endY, endZ);
        SHOT_BEAMS.add(new ShotBeam(charged, start, end, now, charged ? 10 : 4));

        // Muzzle smoke + spark burst
        for (int i = 0; i < (charged ? 10 : 5); i++) {
            mc.level.addParticle(
                charged ? net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE : net.minecraft.core.particles.ParticleTypes.SMOKE,
                startX + (mc.level.random.nextDouble() - 0.5) * 0.16,
                startY + (mc.level.random.nextDouble() - 0.5) * 0.16,
                startZ + (mc.level.random.nextDouble() - 0.5) * 0.16,
                (mc.level.random.nextDouble() - 0.5) * 0.04,
                0.01 + mc.level.random.nextDouble() * 0.02,
                (mc.level.random.nextDouble() - 0.5) * 0.04
            );
        }
        if (charged) {
            Vec3 delta = end.subtract(start);
            double len = delta.length();
            int steps = Math.max(8, Math.min(48, (int) (len * 1.6)));
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                double px = startX + delta.x * t + (mc.level.random.nextDouble() - 0.5) * 0.35;
                double py = startY + delta.y * t + (mc.level.random.nextDouble() - 0.5) * 0.35;
                double pz = startZ + delta.z * t + (mc.level.random.nextDouble() - 0.5) * 0.35;
                mc.level.addParticle(
                    SwampWandererMod.BLACK_SMOKE_WISP.get(),
                    px, py, pz,
                    (mc.level.random.nextDouble() - 0.5) * 0.025,
                    0.01 + mc.level.random.nextDouble() * 0.02,
                    (mc.level.random.nextDouble() - 0.5) * 0.025
                );
            }
        }
    }

    private LichShadowVfxRenderer() {}

    @EventBusSubscriber(modid = SwampWandererMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(SwampWandererMod.BLACK_SMOKE_WISP.get(), DarkWispParticle.Provider::new);
            event.registerSpriteSet(SwampWandererMod.SHADOW_AURA.get(), ShadowAuraParticle.Provider::new);
        }
    }

    public static void addBlackHoleRift(boolean isEnd, double x, double y, double z, int durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        BLACKHOLE_RIFTS.add(new BlackHoleRift(isEnd, new Vec3(x, y, z), mc.level.getGameTime(), Math.max(4, durationTicks)));
    }

    public static void addStepTrail(int entityId, double startX, double startY, double startZ, double endX, double endY, double endZ) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        STEP_TRAILS.add(new StepTrail(entityId, new Vec3(startX, startY, startZ), new Vec3(endX, endY, endZ), now, 12));

        // Spawn custom swirling black-smoke wisps from origin straight along the initial dash vector
        Vec3 delta = new Vec3(endX - startX, endY - startY, endZ - startZ);
        Vec3 dir = delta.lengthSqr() > 1e-4 ? delta.normalize() : Vec3.ZERO;
        for (int i = 0; i <= 16; i++) {
            double t = i / 16.0;
            double ox = (mc.level.random.nextDouble() - 0.5) * 0.42;
            double oy = 0.25 + mc.level.random.nextDouble() * 1.25;
            double oz = (mc.level.random.nextDouble() - 0.5) * 0.42;
            double px = startX + delta.x * t + ox;
            double py = startY + delta.y * t + oy;
            double pz = startZ + delta.z * t + oz;
            double vx = -dir.x * 0.04 + (mc.level.random.nextDouble() - 0.5) * 0.03;
            double vy = 0.015 + mc.level.random.nextDouble() * 0.025;
            double vz = -dir.z * 0.04 + (mc.level.random.nextDouble() - 0.5) * 0.03;
            mc.level.addParticle(SwampWandererMod.BLACK_SMOKE_WISP.get(), px, py, pz, vx, vy, vz);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            STEP_TRAILS.clear();
            SHOT_BEAMS.clear();
            BLACKHOLE_RIFTS.clear();
            GROUND_TRAILS.clear();
            LAST_SHADOW_POS.clear();
            return;
        }

        long now = level.getGameTime();
        STEP_TRAILS.removeIf(t -> (now - t.startTick) >= t.durationTicks);
        SHOT_BEAMS.removeIf(b -> (now - b.startTick) >= b.durationTicks);
        BLACKHOLE_RIFTS.removeIf(r -> (now - r.startTick) >= r.durationTicks);
        GROUND_TRAILS.removeIf(n -> (now - n.startTick) >= n.durationTicks);

        // Extend active step trails to follow the player through the full Epic Fight step slide
        for (StepTrail trail : STEP_TRAILS) {
            long age = now - trail.startTick;
            if (age <= 7) {
                var ent = level.getEntity(trail.entityId);
                if (ent != null) {
                    trail.end = ent.position();
                    for (int i = 0; i < 3; i++) {
                        double px = trail.end.x + (level.random.nextDouble() - 0.5) * 0.45;
                        double py = trail.end.y + 0.25 + level.random.nextDouble() * 1.15;
                        double pz = trail.end.z + (level.random.nextDouble() - 0.5) * 0.45;
                        level.addParticle(
                            SwampWandererMod.BLACK_SMOKE_WISP.get(),
                            px, py, pz,
                            (level.random.nextDouble() - 0.5) * 0.02,
                            0.015 + level.random.nextDouble() * 0.02,
                            (level.random.nextDouble() - 0.5) * 0.02
                        );
                    }
                }
            }
        }

        if (!EpicFightSkillBridge.isLoaded()) {
            return;
        }

        for (Player player : level.players()) {
            if (!isInShadowStep(player)) {
                LAST_SHADOW_POS.remove(player.getUUID());
                continue;
            }
            Vec3 cur = player.position();
            Vec3 prev = LAST_SHADOW_POS.put(player.getUUID(), cur);

            // Spawn creeping ground-shadow trail decals as the player moves in Shadow Step
            if (prev == null || cur.distanceToSqr(prev) >= 0.04) {
                GROUND_TRAILS.add(new GroundShadowNode(cur.x, cur.y + 0.025, cur.z, now, 14, 0.58f));
            }
            // Low swirling shadow wisps rising from the ground pool
            for (int i = 0; i < 2; i++) {
                double ang = level.random.nextDouble() * Math.PI * 2.0;
                double rad = 0.15 + level.random.nextDouble() * 0.48;
                double px = cur.x + Math.cos(ang) * rad;
                double pz = cur.z + Math.sin(ang) * rad;
                level.addParticle(
                    SwampWandererMod.SHADOW_AURA.get(),
                    px, cur.y + 0.06, pz,
                    Math.cos(ang) * 0.015, 0.018 + level.random.nextDouble() * 0.02, Math.sin(ang) * 0.015
                );
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        boolean hasShadowPlayers = false;
        if (EpicFightSkillBridge.isLoaded()) {
            for (Player p : level.players()) {
                if (isInShadowStep(p)) {
                    hasShadowPlayers = true;
                    break;
                }
            }
        }
        if (STEP_TRAILS.isEmpty() && SHOT_BEAMS.isEmpty() && BLACKHOLE_RIFTS.isEmpty() && GROUND_TRAILS.isEmpty() && !hasShadowPlayers) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long gameTime = level.getGameTime();
        Matrix4f pose = event.getPoseStack().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        if (!STEP_TRAILS.isEmpty()) {
            renderStepRibbons(pose, cam, gameTime, partialTick);
        }
        if (!SHOT_BEAMS.isEmpty()) {
            renderShotBeams(pose, cam, gameTime, partialTick);
        }
        if (!BLACKHOLE_RIFTS.isEmpty()) {
            renderBlackHoleRifts(pose, event.getCamera(), cam, gameTime, partialTick);
        }

        if (hasShadowPlayers || !GROUND_TRAILS.isEmpty()) {
            renderShadowGroundEffects(pose, level, cam, gameTime, partialTick);
        }

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void renderStepRibbons(Matrix4f pose, Vec3 cam, long gameTime, float partialTick) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean any = false;

        for (StepTrail trail : STEP_TRAILS) {
            float age = (gameTime - trail.startTick) + partialTick;
            float alpha = Mth.clamp(1.0f - (age / trail.durationTicks), 0.0f, 1.0f);
            if (alpha <= 0.01f) {
                continue;
            }
            Vec3 s = trail.start.subtract(cam);
            Vec3 endPos = trail.end;
            if (age <= 7.0f) {
                var ent = Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getEntity(trail.entityId) : null;
                if (ent != null) {
                    endPos = ent.getPosition(partialTick);
                }
            }
            Vec3 e = endPos.subtract(cam);
            Vec3 delta = e.subtract(s);
            if (delta.lengthSqr() < 1e-4) {
                continue;
            }
            Vec3 side = new Vec3(-delta.z, 0.0, delta.x).normalize();

            // Three overlapping dark-smoke ribbons at waist/chest/shoulder height
            float[] heights = {0.35f, 0.85f, 1.35f};
            float[] halfWidths = {0.22f, 0.30f, 0.18f};
            for (int r = 0; r < heights.length; r++) {
                float h = heights[r];
                float w = halfWidths[r] * (1.0f + (1.0f - alpha) * 0.45f);
                float aStart = alpha * 0.70f;
                float aEnd = alpha * 0.18f;

                double sx = s.x, sy = s.y + h, sz = s.z;
                double ex = e.x, ey = e.y + h, ez = e.z;

                // Horizontal ribbon
                buf.addVertex(pose, (float)(sx - side.x * w), (float)sy, (float)(sz - side.z * w)).setColor(0.03f, 0.03f, 0.05f, aStart);
                buf.addVertex(pose, (float)(sx + side.x * w), (float)sy, (float)(sz + side.z * w)).setColor(0.03f, 0.03f, 0.05f, aStart);
                buf.addVertex(pose, (float)(ex + side.x * w * 0.55f), (float)ey, (float)(ez + side.z * w * 0.55f)).setColor(0.02f, 0.02f, 0.03f, aEnd);
                buf.addVertex(pose, (float)(ex - side.x * w * 0.55f), (float)ey, (float)(ez - side.z * w * 0.55f)).setColor(0.02f, 0.02f, 0.03f, aEnd);

                // Vertical crossed ribbon for 3D volume
                buf.addVertex(pose, (float)sx, (float)(sy - w), (float)sz).setColor(0.03f, 0.03f, 0.05f, aStart);
                buf.addVertex(pose, (float)sx, (float)(sy + w), (float)sz).setColor(0.03f, 0.03f, 0.05f, aStart);
                buf.addVertex(pose, (float)ex, (float)(ey + w * 0.55f), (float)ez).setColor(0.02f, 0.02f, 0.03f, aEnd);
                buf.addVertex(pose, (float)ex, (float)(ey - w * 0.55f), (float)ez).setColor(0.02f, 0.02f, 0.03f, aEnd);
                any = true;
            }
        }

        if (any) {
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } else {
            buf.build();
        }
    }

    private static void renderShadowGroundEffects(Matrix4f pose, ClientLevel level, Vec3 cam, long gameTime, float partialTick) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SHADOW_POOL_TEXTURE);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        boolean any = false;

        // 1. Creeping ground shadow trail nodes behind moving Shadow Step players
        for (GroundShadowNode node : GROUND_TRAILS) {
            float age = (gameTime - node.startTick) + partialTick;
            float lifeFrac = Mth.clamp(age / node.durationTicks, 0.0f, 1.0f);
            float alpha = (1.0f - lifeFrac) * 0.72f;
            if (alpha <= 0.02f) {
                continue;
            }
            float radius = node.baseRadius + lifeFrac * 0.42f; // spreads outward along the ground
            addRotatedGroundQuad(buf, pose, node.x - cam.x, node.y - cam.y, node.z - cam.z, radius, age * 0.14f, alpha);
            any = true;
        }

        // 2. Active swirling ground vortex replacing the vanilla shadow circle under Shadow Step players
        if (EpicFightSkillBridge.isLoaded()) {
            for (Player player : level.players()) {
                if (!isInShadowStep(player)) {
                    continue;
                }
                double px = Mth.lerp(partialTick, player.xo, player.getX()) - cam.x;
                double py = Mth.lerp(partialTick, player.yo, player.getY()) + 0.035 - cam.y;
                double pz = Mth.lerp(partialTick, player.zo, player.getZ()) - cam.z;
                float spin = (gameTime + partialTick) * 0.22f;
                float pulse = 0.92f + 0.10f * Mth.sin((gameTime + partialTick) * 0.35f);
                addRotatedGroundQuad(buf, pose, px, py, pz, pulse, spin, 0.92f);
                any = true;
            }
        }

        if (any) {
            BufferUploader.drawWithShader(buf.buildOrThrow());
        } else {
            buf.build();
        }
    }

    private static void addRotatedGroundQuad(BufferBuilder buf, Matrix4f pose, double x, double y, double z, float r, float angle, float alpha) {
        float cos = Mth.cos(angle) * r;
        float sin = Mth.sin(angle) * r;
        float x0 = (float)(x - cos + sin), z0 = (float)(z - sin - cos);
        float x1 = (float)(x + cos + sin), z1 = (float)(z + sin - cos);
        float x2 = (float)(x + cos - sin), z2 = (float)(z + sin + cos);
        float x3 = (float)(x - cos - sin), z3 = (float)(z - sin + cos);
        float fy = (float)y;

        buf.addVertex(pose, x0, fy, z0).setUv(0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, x1, fy, z1).setUv(1.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, x2, fy, z2).setUv(1.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, x3, fy, z3).setUv(0.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
    }

    private static boolean isInShadowStep(Player player) {
        var patch = yesman.epicfight.world.capabilities.EpicFightCapabilities.getEntityPatch(
            player,
            yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch.class
        );
        if (patch == null) {
            return false;
        }
        var anim = patch.getAnimator().getPlayerFor(null).getAnimation();
        return anim != null && anim.registryName() != null && anim.registryName().getPath().contains("shadow_step");
    }

    private static void renderShotBeams(Matrix4f pose, Vec3 cam, long gameTime, float partialTick) {
        // Normal gunshot tracer ribbons
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder normalBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean anyNormal = false;
        for (ShotBeam beam : SHOT_BEAMS) {
            if (beam.charged) {
                continue;
            }
            float age = (gameTime - beam.startTick) + partialTick;
            float alpha = Mth.clamp(1.0f - (age / beam.durationTicks), 0.0f, 1.0f);
            if (alpha <= 0.02f) {
                continue;
            }
            Vec3 s = beam.start.subtract(cam);
            Vec3 e = beam.end.subtract(cam);
            Vec3 dir = e.subtract(s);
            if (dir.lengthSqr() < 1e-4) {
                continue;
            }
            Vec3 side = dir.cross(new Vec3(0.0, 1.0, 0.0));
            if (side.lengthSqr() < 1e-4) {
                side = dir.cross(new Vec3(1.0, 0.0, 0.0));
            }
            side = side.normalize();
            Vec3 up = side.cross(dir).normalize();
            float w = 0.032f;

            addColoredQuad(normalBuf, pose, s, e, side.scale(w), 1.0f, 0.90f, 0.55f, alpha * 0.9f);
            addColoredQuad(normalBuf, pose, s, e, up.scale(w), 1.0f, 0.90f, 0.55f, alpha * 0.9f);
            anyNormal = true;
        }
        if (anyNormal) {
            BufferUploader.drawWithShader(normalBuf.buildOrThrow());
        } else {
            normalBuf.build();
        }

        // Charged Red Eldritch Blast dual-layer beams
        for (ShotBeam beam : SHOT_BEAMS) {
            if (!beam.charged) {
                continue;
            }
            float age = (gameTime - beam.startTick) + partialTick;
            float alpha = Mth.clamp(1.0f - (age / beam.durationTicks), 0.0f, 1.0f);
            if (alpha <= 0.02f) {
                continue;
            }
            Vec3 s = beam.start.subtract(cam);
            Vec3 e = beam.end.subtract(cam);
            Vec3 dir = e.subtract(s);
            double len = dir.length();
            if (len < 0.05) {
                continue;
            }
            Vec3 side = dir.cross(new Vec3(0.0, 1.0, 0.0));
            if (side.lengthSqr() < 1e-4) {
                side = dir.cross(new Vec3(1.0, 0.0, 0.0));
            }
            side = side.normalize();
            Vec3 up = side.cross(dir).normalize();
            float vLen = (float)(len * 0.35);
            float scroll = -(gameTime + partialTick) * 0.25f;

            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, ELDRITCH_CORE_RED);
            BufferBuilder coreBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float cw = 0.22f * (0.65f + 0.35f * alpha);
            addTexturedBeamQuad(coreBuf, pose, s, e, side.scale(cw), 0.0f, vLen, alpha);
            addTexturedBeamQuad(coreBuf, pose, s, e, up.scale(cw), 0.0f, vLen, alpha);
            BufferUploader.drawWithShader(coreBuf.buildOrThrow());

            RenderSystem.blendFunc(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE
            );
            RenderSystem.setShaderTexture(0, ELDRITCH_OVERLAY_RED);
            BufferBuilder ovBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            float ow = 0.42f * (0.65f + 0.35f * alpha);
            addTexturedBeamQuad(ovBuf, pose, s, e, side.scale(ow), scroll, scroll + vLen, alpha);
            addTexturedBeamQuad(ovBuf, pose, s, e, up.scale(ow), scroll, scroll + vLen, alpha);
            BufferUploader.drawWithShader(ovBuf.buildOrThrow());
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void addColoredQuad(BufferBuilder buf, Matrix4f pose, Vec3 s, Vec3 e, Vec3 offset, float r, float g, float b, float a) {
        buf.addVertex(pose, (float)(s.x - offset.x), (float)(s.y - offset.y), (float)(s.z - offset.z)).setColor(r, g, b, a);
        buf.addVertex(pose, (float)(s.x + offset.x), (float)(s.y + offset.y), (float)(s.z + offset.z)).setColor(r, g, b, a);
        buf.addVertex(pose, (float)(e.x + offset.x), (float)(e.y + offset.y), (float)(e.z + offset.z)).setColor(r, g, b, a * 0.35f);
        buf.addVertex(pose, (float)(e.x - offset.x), (float)(e.y - offset.y), (float)(e.z - offset.z)).setColor(r, g, b, a * 0.35f);
    }

    private static void addTexturedBeamQuad(BufferBuilder buf, Matrix4f pose, Vec3 s, Vec3 e, Vec3 offset, float v0, float v1, float alpha) {
        buf.addVertex(pose, (float)(s.x - offset.x), (float)(s.y - offset.y), (float)(s.z - offset.z)).setUv(0.0f, v0).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, (float)(s.x + offset.x), (float)(s.y + offset.y), (float)(s.z + offset.z)).setUv(1.0f, v0).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, (float)(e.x + offset.x), (float)(e.y + offset.y), (float)(e.z + offset.z)).setUv(1.0f, v1).setColor(1.0f, 1.0f, 1.0f, alpha);
        buf.addVertex(pose, (float)(e.x - offset.x), (float)(e.y - offset.y), (float)(e.z - offset.z)).setUv(0.0f, v1).setColor(1.0f, 1.0f, 1.0f, alpha);
    }

    @SubscribeEvent
    public static void onRenderGui(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        if (!(mc.player.getMainHandItem().getItem() instanceof com.swampwanderer.item.LichBlackKatanaItem)) {
            return;
        }
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int x = sw / 2 - 91 - 28;
        int y = sh - 23;
        var gfx = event.getGuiGraphics();
        gfx.blit(CYLINDER_TEXTURES[clientAmmo], x, y, 0, 0, 24, 24, 24, 24);
        if (clientChargeProgress > 0.0f) {
            int barW = Math.round(24 * clientChargeProgress);
            gfx.fill(x, y - 4, x + 24, y - 1, 0xAA18080A);
            gfx.fill(x, y - 4, x + barW, y - 1, clientChargeProgress >= 1.0f ? 0xFFFF3333 : 0xFFCC2222);
        } else if (clientAmmo == 0 && clientReloadProgress > 0.0f) {
            int barW = Math.round(24 * clientReloadProgress);
            gfx.fill(x, y - 4, x + 24, y - 1, 0xAA181208);
            gfx.fill(x, y - 4, x + barW, y - 1, 0xFFE8B030);
        }

        // Time Travel Backstab cooldown indicator right next to the revolver cylinder
        int ttX = x - 24;
        int ttY = sh - 21;
        gfx.fill(ttX - 1, ttY - 1, ttX + 21, ttY + 21, 0xAA0C0D12);
        RenderSystem.enableBlend();
        if (clientBackstabCd > 0) {
            gfx.setColor(0.45f, 0.45f, 0.50f, 0.85f);
        } else {
            gfx.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        gfx.blit(TIME_TRAVEL_ICON, ttX, ttY, 0, 0, 20, 20, 20, 20);
        gfx.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        if (clientBackstabCd > 0) {
            float ratio = Mth.clamp((float) clientBackstabCd / (float) clientBackstabMaxCd, 0.0f, 1.0f);
            int overlayH = Math.round(20 * ratio);
            gfx.fill(ttX, ttY + (20 - overlayH), ttX + 20, ttY + 20, 0x8814081A);
            String secText = String.format(java.util.Locale.ROOT, "%.1fs", clientBackstabCd / 20.0f);
            int textW = mc.font.width(secText);
            gfx.drawString(mc.font, secText, ttX + (20 - textW) / 2, ttY + 6, 0xFFE6D4FF, true);
        }
    }

    private static void renderBlackHoleRifts(Matrix4f pose, net.minecraft.client.Camera camera, Vec3 camPos, long gameTime, float partialTick) {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        org.joml.Quaternionf camRot = camera.rotation();
        org.joml.Vector3f rightVec = new org.joml.Vector3f(1.0f, 0.0f, 0.0f).rotate(camRot);
        org.joml.Vector3f upVec = new org.joml.Vector3f(0.0f, 1.0f, 0.0f).rotate(camRot);

        for (BlackHoleRift rift : BLACKHOLE_RIFTS) {
            float age = (gameTime - rift.startTick) + partialTick;
            float progress = Mth.clamp(age / rift.durationTicks, 0.0f, 1.0f);
            ResourceLocation[] frames = rift.isEnd ? WOM_BLACKHOLE_END_FRAMES : WOM_BLACKHOLE_START_FRAMES;
            int frameIdx = Math.min(frames.length - 1, (int)(progress * frames.length));
            float alpha = progress > 0.72f ? Mth.clamp((1.0f - progress) / 0.28f, 0.0f, 1.0f) : 1.0f;
            float size = rift.isEnd
                ? 1.55f * (1.0f - progress * 0.35f)
                : 1.65f * (0.65f + 0.35f * Mth.sin(progress * Mth.PI));

            Vec3 rel = rift.pos.subtract(camPos);
            float rx = rightVec.x * size, ry = rightVec.y * size, rz = rightVec.z * size;
            float ux = upVec.x * size, uy = upVec.y * size, uz = upVec.z * size;

            RenderSystem.setShaderTexture(0, frames[frameIdx]);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buf.addVertex(pose, (float)rel.x - rx - ux, (float)rel.y - ry - uy, (float)rel.z - rz - uz).setUv(0.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
            buf.addVertex(pose, (float)rel.x + rx - ux, (float)rel.y + ry - uy, (float)rel.z + rz - uz).setUv(1.0f, 1.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
            buf.addVertex(pose, (float)rel.x + rx + ux, (float)rel.y + ry + uy, (float)rel.z + rz + uz).setUv(1.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
            buf.addVertex(pose, (float)rel.x - rx + ux, (float)rel.y - ry + uy, (float)rel.z - rz + uz).setUv(0.0f, 0.0f).setColor(1.0f, 1.0f, 1.0f, alpha);
            BufferUploader.drawWithShader(buf.buildOrThrow());
        }
    }

    private record ShotBeam(boolean charged, Vec3 start, Vec3 end, long startTick, int durationTicks) {}

    private record BlackHoleRift(boolean isEnd, Vec3 pos, long startTick, int durationTicks) {}

    private static final class StepTrail {
        final int entityId;
        final Vec3 start;
        Vec3 end;
        final long startTick;
        final int durationTicks;

        StepTrail(int entityId, Vec3 start, Vec3 end, long startTick, int durationTicks) {
            this.entityId = entityId;
            this.start = start;
            this.end = end;
            this.startTick = startTick;
            this.durationTicks = durationTicks;
        }
    }

    private record GroundShadowNode(double x, double y, double z, long startTick, int durationTicks, float baseRadius) {}

    private static final class DarkWispParticle extends TextureSheetParticle {
        private final SpriteSet sprites;

        private DarkWispParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.24f + level.random.nextFloat() * 0.16f;
            this.lifetime = 8 + level.random.nextInt(5);
            this.gravity = -0.02f;
            this.hasPhysics = false;
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            this.setSpriteFromAge(this.sprites);
            this.alpha = 1.0f - ((float) this.age / (float) this.lifetime);
            this.quadSize *= 1.04f;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        public static final class Provider implements ParticleProvider<SimpleParticleType> {
            private final SpriteSet sprites;

            public Provider(SpriteSet sprites) {
                this.sprites = sprites;
            }

            @Override
            public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
                return new DarkWispParticle(level, x, y, z, vx, vy, vz, this.sprites);
            }
        }
    }

    private static final class ShadowAuraParticle extends TextureSheetParticle {
        private final SpriteSet sprites;

        private ShadowAuraParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.quadSize = 0.20f + level.random.nextFloat() * 0.14f;
            this.lifetime = 7 + level.random.nextInt(4);
            this.gravity = -0.01f;
            this.hasPhysics = false;
            this.setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            this.setSpriteFromAge(this.sprites);
            this.alpha = (1.0f - ((float) this.age / (float) this.lifetime)) * 0.85f;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        public static final class Provider implements ParticleProvider<SimpleParticleType> {
            private final SpriteSet sprites;

            public Provider(SpriteSet sprites) {
                this.sprites = sprites;
            }

            @Override
            public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
                return new ShadowAuraParticle(level, x, y, z, vx, vy, vz, this.sprites);
            }
        }
    }
}
