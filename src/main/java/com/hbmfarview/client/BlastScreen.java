package com.hbmfarview.client;

import com.hbmfarview.HbmFarView;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.List;

/**
 * Draws the blast effects over the finished picture of the world (after the hand, before the HUD).
 *
 * Darkness: a dark layer over the whole screen with one soft round hole around the mushroom cloud, so the world
 * goes dark and only the explosion stays visible, with an orange glow around it. The hole follows the size of the
 * mushroom cloud as it rises. Because this is drawn on the screen, it also covers the sky, the clouds and the
 * Distant Horizons terrain.
 *
 * Glare and flash: plain coloured layers over the whole screen. Dazzle is added light over the whole screen, so
 * it bleaches the picture instead of covering it. The afterimage is a soft spot at a fixed place on the screen:
 * bright at first, then dark purple, fading out.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
final class BlastScreen {
    private static final int SEGMENTS = 48;
    /** The hole is fully clear up to HOLE_IN times its radius and fully dark from HOLE_OUT times. */
    private static final float HOLE_IN = 0.85F;
    private static final float HOLE_OUT = 1.4F;
    private static final float GLOW_OUT = 2.2F;
    private static final float GLOW_STRENGTH = 0.45F;
    private static final float MAX_DARK = 0.93F;
    /** Smallest hole on the screen, in GUI pixels, so a far explosion stays visible. */
    private static final float MIN_RADIUS = 6.0F;
    /** How fast the hole follows the mushroom cloud, per frame; lower is smoother. */
    private static final float FOLLOW = 0.15F;

    private static final float[] DARK = {0.024F, 0.017F, 0.012F};
    private static final float[] GLOW = {1.0F, 0.52F, 0.16F};
    private static final float[] GLARE = {1.0F, 0.62F, 0.24F};
    static final float[] WHITE = {1.0F, 0.98F, 0.94F};
    static final float[] COOL_WHITE = {0.92F, 0.95F, 1.0F};
    static final float[] WARM_WHITE = {1.0F, 0.95F, 0.82F};
    private static final float[] DAZZLE = {1.0F, 0.97F, 0.9F};
    private static final float[] AFTER_BRIGHT = {1.0F, 0.93F, 0.7F};
    private static final float[] AFTER_DARK = {0.10F, 0.04F, 0.16F};
    /** Part of the afterimage time in which it is bright; after that it turns dark. */
    private static final float AFTER_BRIGHT_PART = 0.12F;

    private static final Matrix4f VIEW_PROJ = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Vector4f POINT = new Vector4f();
    private static float projScale;
    private static Vec3 camPos = Vec3.ZERO;
    private static boolean haveView;

    private static final double[] BOUNDS = new double[6];
    private static int trackedId = -1;
    private static double holeX;
    private static double holeY;
    private static double holeZ;
    private static double holeRadius;

    private static float width;
    private static float height;

    private BlastScreen() {
    }

    /** Remembers how the world was projected in this frame, so the hole can be placed on the screen. */
    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        Matrix4f proj = event.getProjectionMatrix();
        VIEW_PROJ.set(proj).mul(event.getModelViewMatrix());
        projScale = proj.m11();
        camPos = event.getCamera().getPosition();
        haveView = true;
    }

    /**
     * Draws the layers. dark, glare, white and dazzle are 0 to 1. The first entry of torexIds is the mushroom cloud
     * that stays visible in the dark. afterimage is {x, y, radius, strength} or null; afterimageAge goes from 0 to 1.
     */
    static void draw(ClientLevel level, float partialTick, List<Integer> torexIds, float dark, float glare, float white,
                     float[] whiteColor, float dazzle, float[] afterimage, float afterimageAge) {
        screenSize();
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (dark > 0.004F) {
            float[] hole = hole(level, partialTick, torexIds);
            RenderSystem.defaultBlendFunc();
            drawDark(hole, dark);
            if (hole != null) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                drawGlow(hole, dark);
            }
        }
        if (afterimage != null && afterimageAge < 1.0F) {
            drawAfterimage(afterimage, afterimageAge);
        }
        if (dazzle > 0.004F) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            fill(DAZZLE, dazzle);
        }
        RenderSystem.defaultBlendFunc();
        if (glare > 0.004F) {
            fill(GLARE, glare);
        }
        if (white > 0.004F) {
            fill(whiteColor, white);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Where a point of the world is on the screen in this frame: {x, y, radius of a sphere}, or null when behind. */
    static float[] toScreen(double x, double y, double z, float radius) {
        if (!haveView) {
            return null;
        }
        screenSize();
        POINT.set((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1.0F);
        VIEW_PROJ.transform(POINT);
        if (POINT.w < 0.05F) {
            return null;
        }
        float sx = (POINT.x / POINT.w * 0.5F + 0.5F) * width;
        float sy = (0.5F - POINT.y / POINT.w * 0.5F) * height;
        return new float[]{sx, sy, radius * projScale / POINT.w * 0.5F * height};
    }

    private static void screenSize() {
        Minecraft mc = Minecraft.getInstance();
        width = mc.getWindow().getGuiScaledWidth();
        height = mc.getWindow().getGuiScaledHeight();
    }

    /** The afterimage: first a bright spot added to the picture, then a dark purple spot, fading out. */
    private static void drawAfterimage(float[] spot, float age) {
        float strength = spot[3];
        float bright = strength * 0.9F * (1.0F - smooth(age / AFTER_BRIGHT_PART));
        float darkSpot = strength * 0.6F * smooth(age / AFTER_BRIGHT_PART) * (float) Math.pow(1.0F - age, 1.5);
        if (bright > 0.004F) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            blob(spot, AFTER_BRIGHT, bright);
        }
        if (darkSpot > 0.004F) {
            RenderSystem.defaultBlendFunc();
            blob(spot, AFTER_DARK, darkSpot);
        }
    }

    private static void blob(float[] spot, float[] color, float alpha) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        ring(builder, spot, 0.0F, spot[2] * 0.5F, color, alpha, alpha);
        ring(builder, spot, spot[2] * 0.5F, spot[2], color, alpha, 0.0F);
        upload(builder);
    }

    private static float smooth(float t) {
        t = Math.max(0.0F, Math.min(1.0F, t));
        return t * t * (3.0F - 2.0F * t);
    }

    /** The hole on the screen as {x, y, radius}, or null when the mushroom cloud is not in front of the camera. */
    private static float[] hole(ClientLevel level, float partialTick, List<Integer> torexIds) {
        if (!haveView || torexIds.isEmpty()) {
            return null;
        }
        int id = torexIds.get(0);
        Entity torex = level.getEntity(id);
        if (torex == null) {
            return null;
        }
        double[] target = target(torex, partialTick);
        if (id != trackedId) {
            trackedId = id;
            holeX = target[0];
            holeY = target[1];
            holeZ = target[2];
            holeRadius = target[3];
        } else {
            holeX += (target[0] - holeX) * FOLLOW;
            holeY += (target[1] - holeY) * FOLLOW;
            holeZ += (target[2] - holeZ) * FOLLOW;
            holeRadius += (target[3] - holeRadius) * FOLLOW;
        }
        float[] spot = toScreen(holeX, holeY, holeZ, (float) holeRadius);
        if (spot == null) {
            return null;
        }
        spot[2] = Math.max(MIN_RADIUS, spot[2]);
        return spot;
    }

    /**
     * Centre and radius in the world of the round area to keep visible: the box around the head and the body of
     * the mushroom cloud. Without the shape, an estimate that grows with the age of the explosion.
     */
    private static double[] target(Entity torex, float partialTick) {
        BOUNDS[0] = BOUNDS[1] = BOUNDS[2] = Double.MAX_VALUE;
        BOUNDS[3] = BOUNDS[4] = BOUNDS[5] = -Double.MAX_VALUE;
        int read = TorexShape.count(torex, partialTick, 300, (x, y, z, radius) -> {
            BOUNDS[0] = Math.min(BOUNDS[0], x - radius);
            BOUNDS[1] = Math.min(BOUNDS[1], y - radius);
            BOUNDS[2] = Math.min(BOUNDS[2], z - radius);
            BOUNDS[3] = Math.max(BOUNDS[3], x + radius);
            BOUNDS[4] = Math.max(BOUNDS[4], y + radius);
            BOUNDS[5] = Math.max(BOUNDS[5], z + radius);
        });
        if (read <= 0) {
            double radius = Math.min(20.0 + torex.tickCount * 0.6, 260.0);
            return new double[]{torex.getX(), torex.getY() + radius, torex.getZ(), radius};
        }
        double half = Math.max(BOUNDS[3] - BOUNDS[0], Math.max(BOUNDS[4] - BOUNDS[1], BOUNDS[5] - BOUNDS[2])) * 0.5;
        return new double[]{(BOUNDS[0] + BOUNDS[3]) * 0.5, (BOUNDS[1] + BOUNDS[4]) * 0.5, (BOUNDS[2] + BOUNDS[5]) * 0.5, half};
    }

    /** The dark layer: rings around the hole, clear inside, dark outside, reaching past the screen edges. */
    private static void drawDark(float[] hole, float dark) {
        float alpha = dark * MAX_DARK;
        if (hole == null) {
            fill(DARK, alpha);
            return;
        }
        float r = hole[2];
        float far = r * HOLE_OUT + 2.0F * (width + height) + Math.abs(hole[0]) + Math.abs(hole[1]);
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        ring(builder, hole, r * HOLE_IN, r * HOLE_OUT, DARK, 0.0F, alpha);
        ring(builder, hole, r * HOLE_OUT, far, DARK, alpha, alpha);
        upload(builder);
    }

    /** The orange glow around the explosion, added on top of the picture. */
    private static void drawGlow(float[] hole, float dark) {
        float alpha = dark * GLOW_STRENGTH;
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        ring(builder, hole, 0.0F, hole[2] * 0.6F, GLOW, alpha, alpha);
        ring(builder, hole, hole[2] * 0.6F, hole[2] * GLOW_OUT, GLOW, alpha, 0.0F);
        upload(builder);
    }

    private static void ring(BufferBuilder builder, float[] hole, float inner, float outer, float[] color, float innerAlpha, float outerAlpha) {
        for (int s = 0; s < SEGMENTS; s++) {
            double a0 = Math.PI * 2.0 * s / SEGMENTS;
            double a1 = Math.PI * 2.0 * (s + 1) / SEGMENTS;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            builder.addVertex(IDENTITY, hole[0] + c0 * inner, hole[1] + s0 * inner, 0.0F).setColor(color[0], color[1], color[2], innerAlpha);
            builder.addVertex(IDENTITY, hole[0] + c1 * inner, hole[1] + s1 * inner, 0.0F).setColor(color[0], color[1], color[2], innerAlpha);
            builder.addVertex(IDENTITY, hole[0] + c1 * outer, hole[1] + s1 * outer, 0.0F).setColor(color[0], color[1], color[2], outerAlpha);
            builder.addVertex(IDENTITY, hole[0] + c0 * outer, hole[1] + s0 * outer, 0.0F).setColor(color[0], color[1], color[2], outerAlpha);
        }
    }

    private static void fill(float[] color, float alpha) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        builder.addVertex(IDENTITY, 0.0F, 0.0F, 0.0F).setColor(color[0], color[1], color[2], alpha);
        builder.addVertex(IDENTITY, 0.0F, height, 0.0F).setColor(color[0], color[1], color[2], alpha);
        builder.addVertex(IDENTITY, width, height, 0.0F).setColor(color[0], color[1], color[2], alpha);
        builder.addVertex(IDENTITY, width, 0.0F, 0.0F).setColor(color[0], color[1], color[2], alpha);
        upload(builder);
    }

    private static void upload(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }
}
