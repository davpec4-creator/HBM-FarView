package com.hbmfarview.client;

import com.hbmfarview.HbmFarView;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Keeps and draws all smoke puffs. They are not vanilla particles: they are ticked here and drawn after the
 * clouds, sorted from far to near, so a cloud behind the smoke no longer shows through it and the puffs blend
 * over each other in the right order.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
public final class SmokeSystem {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(HbmFarView.MOD_ID, "textures/particle/smoke.png");
    private static final int MAX_PUFFS = 4000;
    private static final int MAX_SPAWN_LIFT = 4;

    /** Directions of {@link #flow}: east, west, south, north, up. */
    static final int UP = 4;
    static final int[] DX = {1, -1, 0, 0, 0};
    static final int[] DZ = {0, 0, 1, -1, 0};
    private static final int FLOW_REACH = 24;
    private static final int FLOW_MAX_CELLS = 1500;
    private static final int FLOW_TICKS = 40;

    private static final List<SmokePuff> PUFFS = new ArrayList<>();
    private static final Map<Long, long[]> FLOW = new HashMap<>();
    private static ClientLevel puffLevel;

    private SmokeSystem() {
    }

    static void add(ClientLevel level, double x, double y, double z, SmokePuff.Settings settings) {
        if (level != puffLevel) {
            PUFFS.clear();
            puffLevel = level;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        for (int i = 0; i < MAX_SPAWN_LIFT && level.isLoaded(pos) && SmokePuff.blocked(level, pos); i++) {
            pos.move(0, 1, 0);
            y = pos.getY() + 0.1;
        }
        if (PUFFS.size() >= MAX_PUFFS) {
            PUFFS.remove(0);
        }
        PUFFS.add(new SmokePuff(x, y, z, settings, level.getRandom()));
    }

    /**
     * Which way a puff under a ceiling should go: the first step of the shortest way through free blocks to a
     * place where it can rise again. Smoke never goes down. Returns -1 when there is no way out within reach.
     * The answer is kept for two seconds per block, so all puffs in one duct share it.
     */
    static int flow(ClientLevel level, int x, int y, int z) {
        long key = BlockPos.asLong(x, y, z);
        long now = level.getGameTime();
        long[] cached = FLOW.get(key);
        if (cached != null && cached[1] > now) {
            return (int) cached[0];
        }
        int step = search(level, x, y, z);
        FLOW.put(key, new long[]{step, now + FLOW_TICKS});
        return step;
    }

    private static int search(ClientLevel level, int x, int y, int z) {
        long start = BlockPos.asLong(x, y, z);
        Map<Long, Integer> firstStep = new HashMap<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        firstStep.put(start, -1);
        queue.add(start);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty() && firstStep.size() < FLOW_MAX_CELLS) {
            long cell = queue.poll();
            int cx = BlockPos.getX(cell);
            int cy = BlockPos.getY(cell);
            int cz = BlockPos.getZ(cell);
            int first = firstStep.get(cell);
            for (int dir = 0; dir < 5; dir++) {
                int nx = cx + DX[dir];
                int ny = cy + (dir == UP ? 1 : 0);
                int nz = cz + DZ[dir];
                if (Math.abs(nx - x) > FLOW_REACH || Math.abs(nz - z) > FLOW_REACH) {
                    continue;
                }
                long next = BlockPos.asLong(nx, ny, nz);
                if (firstStep.containsKey(next)) {
                    continue;
                }
                pos.set(nx, ny, nz);
                if (!level.isLoaded(pos) || SmokePuff.blocked(level, pos)) {
                    continue;
                }
                int step = first < 0 ? dir : first;
                if (dir == UP) {
                    return step;
                }
                firstStep.put(next, step);
                queue.add(next);
            }
        }
        return -1;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != puffLevel) {
            PUFFS.clear();
            FLOW.clear();
            puffLevel = level;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();
        if (now % FLOW_TICKS == 0) {
            FLOW.values().removeIf(entry -> entry[1] <= now);
        }
        Iterator<SmokePuff> it = PUFFS.iterator();
        while (it.hasNext()) {
            if (!it.next().tick(level)) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || PUFFS.isEmpty() || puffLevel == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (SmokePuff puff : PUFFS) {
            double dx = Mth.lerp(partial, puff.xo, puff.x) - cam.x;
            double dy = Mth.lerp(partial, puff.yo, puff.y) - cam.y;
            double dz = Mth.lerp(partial, puff.zo, puff.z) - cam.z;
            puff.distance = dx * dx + dy * dy + dz * dz;
        }
        PUFFS.sort(Comparator.comparingDouble((SmokePuff puff) -> puff.distance).reversed());

        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (SmokePuff puff : PUFFS) {
            if (puff.alpha <= 0.01F) {
                continue;
            }
            double px = Mth.lerp(partial, puff.xo, puff.x);
            double py = Mth.lerp(partial, puff.yo, puff.y);
            double pz = Mth.lerp(partial, puff.zo, puff.z);
            float x = (float) (px - cam.x);
            float y = (float) (py - cam.y);
            float z = (float) (pz - cam.z);
            float s = Mth.lerp(partial, puff.sizeO, puff.size);
            float lx = left.x() * s, ly = left.y() * s, lz = left.z() * s;
            float ux = up.x() * s, uy = up.y() * s, uz = up.z() * s;
            int light = LevelRenderer.getLightColor(puffLevel, pos.set(px, py, pz));
            float u1 = puff.u0 + 0.5F;
            float v1 = puff.v0 + 0.5F;
            float g = puff.grey;
            float a = puff.alpha;
            builder.addVertex(x + lx - ux, y + ly - uy, z + lz - uz).setUv(puff.u0, v1).setColor(g, g, g, a).setLight(light);
            builder.addVertex(x + lx + ux, y + ly + uy, z + lz + uz).setUv(puff.u0, puff.v0).setColor(g, g, g, a).setLight(light);
            builder.addVertex(x - lx + ux, y - ly + uy, z - lz + uz).setUv(u1, puff.v0).setColor(g, g, g, a).setLight(light);
            builder.addVertex(x - lx - ux, y - ly - uy, z - lz - uz).setUv(u1, v1).setColor(g, g, g, a).setLight(light);
        }
        MeshData mesh = builder.build();
        if (mesh == null) {
            return;
        }

        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        view.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getParticleShader);
        AbstractTexture texture = mc.getTextureManager().getTexture(TEXTURE);
        texture.setFilter(false, false);
        RenderSystem.setShaderTexture(0, texture.getId());
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        mc.gameRenderer.lightTexture().turnOffLightLayer();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
