package com.hbmfarview.client;

import com.hbmfarview.FarViewClientConfig;
import com.hbmfarview.HbmFarView;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Heat of the NTM heaters (firebox, heating oven, heat exchanger, fluid burner and electric heater), of other hot
 * NTM machines (combination, steel, iron, brick, electric and legacy blast furnace, wood burner), of lit furnaces,
 * smokers and blast furnaces, and of lava, fire, campfires, magma blocks and magmatic enargite bricks. Only visual.
 *
 * Glow: the top of a heater glows like an overheated brake disc, deep red at the edges and orange in the middle,
 * with uneven hot patches that slowly drift. The more heat it holds, the brighter and more orange. The electric
 * heater glows the same way in blue to violet.
 *
 * Furnaces glow faintly on the part where the fire is: a soft warm orange that fades out slowly towards the edges. These
 * are the furnace, smoker and blast furnace, and from NTM the brick furnace, legacy blast furnace, iron furnace, steel
 * furnace and wood burner. The glowing parts are set in the machine's own model space and turned with the machine.
 *
 * Near a hot heater (or standing on it) the air shimmers: the screen ripples, more at the edges, and the edges of
 * the view turn slightly red to orange. It comes in and goes out slowly. The other hot machines and blocks do the
 * same: lava the most and furthest, magma the least. More hot blocks close by add up.
 *
 * /farview test heat [seconds] shows the screen part without a heater.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
public final class HeatEffects {
    private static final ResourceLocation GLOW_SHADER = ResourceLocation.fromNamespaceAndPath(HbmFarView.MOD_ID, "heat_glow");
    private static final ResourceLocation HAZE_SHADER = ResourceLocation.fromNamespaceAndPath(HbmFarView.MOD_ID, "heat_haze");

    /** Heat the electric heater and the heat exchanger count as fully hot; they have no maximum of their own. */
    private static final float ELECTRIC_FULL = 500_000.0F;
    private static final float HEATEX_FULL = 100_000.0F;
    private static final float OVEN_FULL = 500_000.0F;
    /** Below this a heater is drawn cold. */
    private static final float MIN_HEAT = 0.02F;

    private static final int SCAN_TICKS = 10;
    private static final int SCAN_CHUNKS = 3;
    private static final double GLOW_DISTANCE = 64.0;
    private static final float GLOW_SPEED = 0.08F;
    /** Height of the glow above the top of the heater, and how far it stays from the heater's sides. */
    private static final float GLOW_LIFT = 0.01F;
    private static final float GLOW_INSET = 0.02F;

    /** Reach of the screen effect around a heater: from the edge of the heater, more when hotter. */
    private static final float REACH_MIN = 1.5F;
    private static final float REACH_HOT = 4.5F;
    /** Heat blocks: how hot each is right next to it, and how far from it the heat is felt. */
    private static final int BLOCK_SCAN_TICKS = 5;
    private static final int BLOCK_RADIUS_MAX = 10;
    private static final float LAVA_HEAT = 0.85F;
    private static final float LAVA_REACH = 5.0F;
    private static final float FIRE_HEAT = 0.6F;
    private static final float FIRE_REACH = 3.0F;
    private static final float MAGMA_HEAT = 0.35F;
    private static final float MAGMA_REACH = 2.0F;
    private static final float CAMPFIRE_HEAT = 0.5F;
    private static final float CAMPFIRE_REACH = 3.0F;
    private static final float ENARGITE_HEAT = 0.45F;
    private static final float ENARGITE_REACH = 2.5F;
    private static final float OLD_BLAST_FURNACE_HEAT = 0.55F;
    private static final float OLD_BLAST_FURNACE_REACH = 3.0F;
    private static final float FURNACE_HEAT = 0.4F;
    private static final float FURNACE_REACH = 2.5F;
    private static final float BLAST_FURNACE_HEAT = 0.55F;
    private static final float BLAST_FURNACE_REACH = 3.0F;
    private static final float ELECTRIC_FURNACE_HEAT = 0.4F;
    private static final float ELECTRIC_FURNACE_REACH = 2.5F;
    private static final float SMOKER_HEAT = 0.35F;
    private static final float SMOKER_REACH = 2.5F;
    private static final float BRICK_FURNACE_HEAT = 0.4F;
    private static final float BRICK_FURNACE_REACH = 2.5F;
    /** Colour scheme value the glow shader reads as the soft furnace glow. */
    private static final float SOFT_PALETTE = 0.5F;
    /** How far a glowing side is drawn in front of the machine's surface. */
    private static final float PANEL_LIFT = 0.006F;
    private static final ResourceLocation ENARGITE_ID = ResourceLocation.fromNamespaceAndPath("hbm", "brick_jungle_lava");
    private static final ResourceLocation OLD_BLAST_FURNACE_ID = ResourceLocation.fromNamespaceAndPath("hbm", "machine_difurnace_off");
    private static final ResourceLocation ELECTRIC_FURNACE_ID = ResourceLocation.fromNamespaceAndPath("hbm", "machine_electric_furnace_off");
    private static final ResourceLocation BRICK_FURNACE_ID = ResourceLocation.fromNamespaceAndPath("hbm", "machine_furnace_brick_off");
    private static final float SCREEN_RISE = 0.04F;
    private static final float SCREEN_FALL = 0.02F;

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final Map<Class<?>, Heater> HEATERS = new HashMap<>();
    private static ShaderInstance hazeShader;
    private static ShaderInstance glowShader;
    private static TextureTarget copy;
    private static float heat;
    private static float heatO;
    private static int testTicks;
    private static int scanTimer;
    private static int blockTimer;
    private static float blockHeat;
    private static Block enargite;
    private static Block oldBlastFurnace;
    private static Block electricFurnace;
    private static Block brickFurnace;

    private HeatEffects() {
    }

    /** The shader for the ripples is loaded with the other shaders (also after F3+T). */
    @SubscribeEvent
    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), HAZE_SHADER, DefaultVertexFormat.POSITION_TEX),
                shader -> hazeShader = shader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), GLOW_SHADER, DefaultVertexFormat.POSITION_TEX_COLOR),
                shader -> glowShader = shader);
    }

    /** Starts the screen part for some seconds, used by /farview test heat. */
    public static void test(int seconds) {
        testTicks = seconds * 20;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        heatO = heat;
        if (level == null || player == null) {
            SOURCES.clear();
            heat = 0.0F;
            blockHeat = 0.0F;
            testTicks = 0;
            return;
        }
        if (--scanTimer <= 0) {
            scanTimer = SCAN_TICKS;
            scan(level, player.blockPosition());
        }

        Vec3 body = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
        if (--blockTimer <= 0) {
            blockTimer = BLOCK_SCAN_TICKS;
            blockHeat = blockHeat(level, body);
        }
        float target = blockHeat;
        Iterator<Source> it = SOURCES.iterator();
        while (it.hasNext()) {
            Source source = it.next();
            if (source.entity.isRemoved() || source.entity.getLevel() != level) {
                it.remove();
                continue;
            }
            source.glowO = source.glow;
            source.glow += (source.target() - source.glow) * GLOW_SPEED;
            target = Math.max(target, source.near(body));
        }
        if (testTicks > 0) {
            testTicks--;
            target = 1.0F;
        }
        if (!FarViewClientConfig.heatScreenEffects()) {
            target = 0.0F;
        }
        heat = target > heat ? Math.min(target, heat + SCREEN_RISE) : Math.max(target, heat - SCREEN_FALL);
    }

    /** Finds the heaters in the chunks around the player. Glow already built up is kept for heaters found again. */
    private static void scan(ClientLevel level, BlockPos center) {
        List<Source> found = new ArrayList<>();
        int cx = center.getX() >> 4;
        int cz = center.getZ() >> 4;
        for (int x = cx - SCAN_CHUNKS; x <= cx + SCAN_CHUNKS; x++) {
            for (int z = cz - SCAN_CHUNKS; z <= cz + SCAN_CHUNKS; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (heatOf(entity) >= 0.0F) {
                        found.add(existing(entity));
                    }
                }
            }
        }
        SOURCES.clear();
        SOURCES.addAll(found);
    }

    /**
     * Heat from lava, fire and magma blocks around the player, 0 to 1. Each block gives its heat, fading out
     * smoothly with distance; several blocks add up but never past 1.
     */
    private static float blockHeat(ClientLevel level, Vec3 body) {
        if (enargite == null) {
            enargite = BuiltInRegistries.BLOCK.getOptional(ENARGITE_ID).orElse(Blocks.AIR);
            oldBlastFurnace = BuiltInRegistries.BLOCK.getOptional(OLD_BLAST_FURNACE_ID).orElse(Blocks.AIR);
            electricFurnace = BuiltInRegistries.BLOCK.getOptional(ELECTRIC_FURNACE_ID).orElse(Blocks.AIR);
            brickFurnace = BuiltInRegistries.BLOCK.getOptional(BRICK_FURNACE_ID).orElse(Blocks.AIR);
        }
        float reachScale = FarViewClientConfig.heatReach();
        float cold = 1.0F;
        int radius = Math.min(BLOCK_RADIUS_MAX, Mth.ceil(LAVA_REACH * reachScale));
        BlockPos center = BlockPos.containing(body);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    pos.setWithOffset(center, x, y, z);
                    BlockState state = level.getBlockState(pos);
                    float hot;
                    float reach;
                    if (state.getFluidState().is(FluidTags.LAVA)) {
                        hot = LAVA_HEAT;
                        reach = LAVA_REACH;
                    } else if (state.is(BlockTags.FIRE)) {
                        hot = FIRE_HEAT;
                        reach = FIRE_REACH;
                    } else if (state.is(BlockTags.CAMPFIRES) && lit(state)) {
                        hot = CAMPFIRE_HEAT;
                        reach = CAMPFIRE_REACH;
                    } else if (state.is(Blocks.FURNACE) && lit(state)) {
                        hot = FURNACE_HEAT;
                        reach = FURNACE_REACH;
                    } else if (state.is(Blocks.BLAST_FURNACE) && lit(state)) {
                        hot = BLAST_FURNACE_HEAT;
                        reach = BLAST_FURNACE_REACH;
                    } else if (state.is(Blocks.SMOKER) && lit(state)) {
                        hot = SMOKER_HEAT;
                        reach = SMOKER_REACH;
                    } else if (state.is(Blocks.MAGMA_BLOCK)) {
                        hot = MAGMA_HEAT;
                        reach = MAGMA_REACH;
                    } else if (state.is(enargite) && enargite != Blocks.AIR) {
                        hot = ENARGITE_HEAT;
                        reach = ENARGITE_REACH;
                    } else if (state.is(oldBlastFurnace) && oldBlastFurnace != Blocks.AIR && lit(state)) {
                        hot = OLD_BLAST_FURNACE_HEAT;
                        reach = OLD_BLAST_FURNACE_REACH;
                    } else if (state.is(electricFurnace) && electricFurnace != Blocks.AIR && lit(state)) {
                        hot = ELECTRIC_FURNACE_HEAT;
                        reach = ELECTRIC_FURNACE_REACH;
                    } else if (state.is(brickFurnace) && brickFurnace != Blocks.AIR && lit(state)) {
                        hot = BRICK_FURNACE_HEAT;
                        reach = BRICK_FURNACE_REACH;
                    } else {
                        continue;
                    }
                    float distance = (float) Math.sqrt(new AABB(pos).distanceToSqr(body));
                    float near = 1.0F - distance / (reach * reachScale);
                    if (near > 0.0F) {
                        cold *= 1.0F - hot * near * near;
                    }
                }
            }
        }
        return 1.0F - cold;
    }

    private static boolean lit(BlockState state) {
        return state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
    }

    private static Source existing(BlockEntity entity) {
        for (Source source : SOURCES) {
            if (source.entity == entity) {
                return source;
            }
        }
        return new Source(entity);
    }

    /** How hot the heater is, 0 to 1, or -1 if it is not one of the heaters. */
    private static float heatOf(BlockEntity entity) {
        Heater heater = HEATERS.computeIfAbsent(entity.getClass(), Heater::of);
        return heater == null ? -1.0F : heater.read(entity);
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || SOURCES.isEmpty()
                || glowShader == null || !FarViewClientConfig.heatGlow()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = (mc.level.getGameTime() % 24000L + partial) / 20.0F;
        float size = FarViewClientConfig.heatGlowSize();
        float strength = FarViewClientConfig.heatGlowStrength();
        if (strength <= 0.0F) {
            return;
        }

        // The shader gets the heat, a seed, the size and the colour scheme through the vertex colour.
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Source source : SOURCES) {
            float glow = Mth.lerp(partial, source.glowO, source.glow);
            if (glow < MIN_HEAT || source.box.getCenter().distanceTo(cam) > GLOW_DISTANCE) {
                continue;
            }
            float seed = source.seed / 10.24F;
            float palette = source.palette;
            float sideHeat = glow * source.heater.sideHeat;
            for (Vec3[] quad : source.sides) {
                addPanel(builder, quad, cam, sideHeat, seed, size, SOFT_PALETTE);
            }
            if (!source.heater.top) {
                continue;
            }
            AABB box = source.box;
            float x0 = (float) (box.minX + GLOW_INSET - cam.x);
            float x1 = (float) (box.maxX - GLOW_INSET - cam.x);
            float z0 = (float) (box.minZ + GLOW_INSET - cam.z);
            float z1 = (float) (box.maxZ - GLOW_INSET - cam.z);
            float y = (float) (box.maxY + GLOW_LIFT - cam.y);
            builder.addVertex(x0, y, z0).setUv(0.0F, 0.0F).setColor(glow, seed, size, palette);
            builder.addVertex(x0, y, z1).setUv(0.0F, 1.0F).setColor(glow, seed, size, palette);
            builder.addVertex(x1, y, z1).setUv(1.0F, 1.0F).setColor(glow, seed, size, palette);
            builder.addVertex(x1, y, z0).setUv(1.0F, 0.0F).setColor(glow, seed, size, palette);
        }
        MeshData mesh = builder.build();
        if (mesh == null) {
            return;
        }
        glowShader.safeGetUniform("GlowTime").set(time);
        glowShader.safeGetUniform("GlowStrength").set(strength);

        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.identity();
        view.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        // The glow adds its own light and darkens the metal under it a little, so the colour stays deep red.
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> glowShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        view.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void addPanel(BufferBuilder builder, Vec3[] quad, Vec3 cam, float heat, float seed, float size, float palette) {
        float[][] uv = {{0.0F, 0.0F}, {0.0F, 1.0F}, {1.0F, 1.0F}, {1.0F, 0.0F}};
        for (int i = 0; i < 4; i++) {
            builder.addVertex((float) (quad[i].x - cam.x), (float) (quad[i].y - cam.y), (float) (quad[i].z - cam.z))
                    .setUv(uv[i][0], uv[i][1]).setColor(heat, seed, size, palette);
        }
    }

    /** The horizontal direction a block or NTM machine faces, read from its "facing" property; south if it has none. */
    private static Direction facing(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals("facing") && state.getValue(property) instanceof Direction direction
                    && direction.getAxis().isHorizontal()) {
                return direction;
            }
        }
        return Direction.SOUTH;
    }

    /** The turn that points a model's front (+z) the way the block faces, the same turn NTM gives its models. */
    private static float yaw(Direction direction) {
        return switch (direction) {
            case EAST -> 90.0F;
            case NORTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    /**
     * Draws the ripples and the warm edges over the world and the hand. Called from MixinGameRenderer before the
     * HUD. The picture is copied first, then drawn back shifted in waves by the heat_haze shader.
     */
    public static void render(DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float strength = Mth.lerp(partial, heatO, heat) * FarViewClientConfig.heatScreenStrength();
        Minecraft mc = Minecraft.getInstance();
        if (strength <= 0.005F || hazeShader == null || mc.level == null) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        // Minecraft sets a resized target back to sharp (nearest) filtering, which makes the shifted picture
        // break into steps, so the smooth filtering is set again after every resize.
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != main.width || copy.height != main.height) {
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);

        float width = mc.getWindow().getGuiScaledWidth();
        float height = mc.getWindow().getGuiScaledHeight();
        float time = (mc.level.getGameTime() % 24000L + partial) / 20.0F;
        hazeShader.safeGetUniform("HeatTime").set(time);
        hazeShader.safeGetUniform("HeatStrength").set(strength);
        hazeShader.safeGetUniform("HeatAspect").set(width / height);

        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> hazeShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        builder.addVertex(0.0F, height, 0.0F).setUv(0.0F, 0.0F);
        builder.addVertex(width, height, 0.0F).setUv(1.0F, 0.0F);
        builder.addVertex(width, 0.0F, 0.0F).setUv(1.0F, 1.0F);
        builder.addVertex(0.0F, 0.0F, 0.0F).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(builder.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /**
     * One flat glowing part on the side of a machine, in the machine's model space (a single block reaches from -0.5
     * to 0.5 around its middle). It lies on the plane where the x or z coordinate is {@code plane} and faces out of
     * that side; {@code from} and {@code to} run along the other horizontal axis, {@code bottom} and {@code top} up.
     */
    private record Panel(boolean onX, float plane, float from, float to, float bottom, float top) {
        static Panel z(float plane, float from, float to, float bottom, float top) {
            return new Panel(false, plane, from, to, bottom, top);
        }

        static Panel x(float plane, float from, float to, float bottom, float top) {
            return new Panel(true, plane, from, to, bottom, top);
        }

        /** The four corners, lifted a little out of the surface. */
        Vec3[] corners() {
            float c = plane + Math.signum(plane) * PANEL_LIFT;
            if (onX) {
                return new Vec3[] {new Vec3(c, bottom, from), new Vec3(c, top, from), new Vec3(c, top, to), new Vec3(c, bottom, to)};
            }
            return new Vec3[] {new Vec3(from, bottom, c), new Vec3(from, top, c), new Vec3(to, top, c), new Vec3(to, bottom, c)};
        }
    }

    /**
     * How one kind of heater or hot machine is read and drawn. NTM machines are found by class name and their fields
     * are read by name, so Far View does not need NTM's own libraries to build. Furnaces that only show whether they
     * burn are read from their block state (lit).
     */
    private static final class Heater {
        private static final String MACHINES = "com.hbm.tileentity.machine.";

        /** Height in blocks, and whether the screen heat comes from the 3 x 3 area around the core or the block alone. */
        int height = 1;
        boolean single;
        /** Colour of the glow: 0 hot steel, red to orange; 1 electric, blue to violet. */
        int palette;
        /** Heaters glow on their top plate; the other machines on the parts in {@link #panels}. */
        boolean top = true;
        /** How strong and how far the heat on the screen is compared with a heater (0 for none). */
        float screen = 1.0F;
        float reach = 1.0F;
        /** How hot the glowing sides look at full heat; lower is darker red, higher more orange. */
        float sideHeat;
        /** Placement of the model, as NTM draws it: an extra turn and a shift before turning. */
        float yawShift;
        float shiftX;
        float shiftZ;
        List<Panel> panels = List.of();

        private boolean lit;
        private Field heat;
        private Field maxField;
        private Method maxMethod;
        private float fixedMax;

        private static Heater field(Class<?> type, String heatName, String max, float fixedMax) throws ReflectiveOperationException {
            Heater heater = new Heater();
            heater.heat = type.getField(heatName);
            heater.maxField = max != null && !max.endsWith("()") ? type.getField(max) : null;
            heater.maxMethod = max != null && max.endsWith("()") ? type.getMethod(max.substring(0, max.length() - 2)) : null;
            heater.fixedMax = fixedMax;
            return heater;
        }

        /** A furnace that is either burning or not, read from the lit property of its block. */
        private static Heater litFurnace(float sideHeat, Panel... panels) {
            Heater heater = new Heater();
            heater.lit = true;
            heater.single = true;
            heater.top = false;
            heater.screen = 0.0F;
            return heater.sides(sideHeat, 0.0F, 0.0F, 0.0F, panels);
        }

        private Heater height(int height) {
            this.height = height;
            return this;
        }

        private Heater palette(int palette) {
            this.palette = palette;
            return this;
        }

        /** No glow on top; heat on the screen with this strength and reach. */
        private Heater screenOnly(float screen, float reach) {
            this.top = false;
            this.screen = screen;
            this.reach = reach;
            return this;
        }

        private Heater sides(float sideHeat, float yawShift, float shiftX, float shiftZ, Panel... panels) {
            this.sideHeat = sideHeat;
            this.yawShift = yawShift;
            this.shiftX = shiftX;
            this.shiftZ = shiftZ;
            this.panels = List.of(panels);
            return this;
        }

        /** The reader for this class, or null if the class is not one of the heaters or hot machines. */
        static Heater of(Class<?> type) {
            if (type == FurnaceBlockEntity.class) {
                return litFurnace(0.7F, Panel.z(0.5F, -0.5F, 0.5F, 0.0F, 0.5F));
            }
            if (type == SmokerBlockEntity.class) {
                return litFurnace(0.65F, Panel.z(0.5F, -0.5F, 0.5F, 0.0F, 0.5F));
            }
            if (type == BlastFurnaceBlockEntity.class) {
                return litFurnace(0.8F, Panel.z(0.5F, -0.5F, 0.5F, 0.0F, 0.625F));
            }
            try {
                return switch (type.getName()) {
                    case MACHINES + "TileEntityHeaterFirebox" -> field(type, "heatEnergy", "getMaxHeat()", 0.0F);
                    case MACHINES + "TileEntityHeaterOven" -> oven(type);
                    case MACHINES + "TileEntityHeaterOilburner" -> field(type, "heatEnergy", "maxHeatEnergy", 0.0F).height(2);
                    case MACHINES + "TileEntityHeaterElectric" -> field(type, "heatEnergy", null, ELECTRIC_FULL).palette(1);
                    case MACHINES + "TileEntityHeaterHeatex" -> field(type, "heatEnergy", null, HEATEX_FULL);
                    case MACHINES + "TileEntityFurnaceCombination" ->
                            field(type, "heat", "maxHeat", 0.0F).height(2).screenOnly(0.9F, 1.0F);
                    // Model: a cylinder lying along z; the panel above the ash door on the front.
                    case MACHINES + "TileEntityMachineWoodBurner" ->
                            field(type, "isOn", null, 1.0F).height(2).screenOnly(0.6F, 0.6F)
                                    .sides(0.75F, 0.0F, -0.5F, -0.5F, Panel.z(0.885F, -0.5F, 0.5F, 0.62F, 1.0F));
                    // Model: its front is +x; the lower wall and the window on the -z side.
                    case MACHINES + "TileEntityFurnaceSteel" ->
                            field(type, "heat", "maxHeat", 0.0F).height(2).screenOnly(0.9F, 1.0F)
                                    .sides(0.95F, -90.0F, 0.0F, 0.0F,
                                            Panel.z(-1.375F, -1.125F, 1.375F, 0.125F, 1.125F),
                                            Panel.z(-1.25F, -0.75F, 1.25F, 1.125F, 1.625F));
                    // Model: the fire window on the front wall.
                    case MACHINES + "TileEntityFurnaceIron" ->
                            field(type, "wasOn", null, 1.0F).height(2).screenOnly(0.5F, 0.5F)
                                    .sides(0.8F, 0.0F, -0.5F, -0.5F, Panel.z(0.9375F, -0.6F, 0.6F, 0.08F, 0.75F));
                    case MACHINES + "TileEntityFurnaceBrick" -> litFurnace(0.7F, Panel.z(0.5F, -0.5F, 0.5F, 0.0F, 0.5F));
                    // The lower half glows all around.
                    case MACHINES + "TileEntityDiFurnace" -> litFurnace(0.8F,
                            Panel.z(0.5F, -0.5F, 0.5F, 0.0F, 0.5F), Panel.z(-0.5F, -0.5F, 0.5F, 0.0F, 0.5F),
                            Panel.x(0.5F, -0.5F, 0.5F, 0.0F, 0.5F), Panel.x(-0.5F, -0.5F, 0.5F, 0.0F, 0.5F));
                    default -> null;
                };
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }

        /** The heating oven is built like the firebox; if its maximum is not found it counts as full at OVEN_FULL. */
        private static Heater oven(Class<?> type) throws ReflectiveOperationException {
            try {
                return field(type, "heatEnergy", "getMaxHeat()", 0.0F);
            } catch (NoSuchMethodException e) {
                try {
                    return field(type, "heatEnergy", "maxHeatEnergy", 0.0F);
                } catch (NoSuchFieldException e2) {
                    return field(type, "heatEnergy", null, OVEN_FULL);
                }
            }
        }

        float read(BlockEntity entity) {
            if (lit) {
                return lit(entity.getBlockState()) ? 1.0F : 0.0F;
            }
            try {
                float max = fixedMax;
                if (maxField != null) {
                    max = maxField.getInt(entity);
                } else if (maxMethod != null) {
                    max = (int) maxMethod.invoke(entity);
                }
                if (heat.getType() == boolean.class) {
                    return heat.getBoolean(entity) ? 1.0F : 0.0F;
                }
                return heat.getInt(entity) / Math.max(1.0F, max);
            } catch (ReflectiveOperationException | ClassCastException e) {
                return 0.0F;
            }
        }
    }

    /** One heater or hot machine found in the world, with the glow it has built up. */
    private static final class Source {
        final BlockEntity entity;
        final AABB box;
        final float seed;
        final int palette;
        final Heater heater;
        /** The glowing sides in world space, four corners each. */
        final List<Vec3[]> sides = new ArrayList<>();
        float glow;
        float glowO;

        Source(BlockEntity entity) {
            this.entity = entity;
            BlockPos pos = entity.getBlockPos();
            this.heater = HEATERS.get(entity.getClass());
            this.palette = heater.palette;
            // The machines are 3 x 3 blocks around their middle block (the 2 x 2 wood burner and iron furnace fit
            // inside that box). The fluid burner and the furnaces and burner with a chimney are 2 blocks high.
            this.box = heater.single ? new AABB(pos)
                    : new AABB(pos.getX() - 1, pos.getY(), pos.getZ() - 1, pos.getX() + 2, pos.getY() + heater.height, pos.getZ() + 2);
            this.seed = (pos.hashCode() & 1023) / 100.0F;

            // The same placement NTM uses for the model: shift, turn around the middle of the core block, move there.
            float angle = (yaw(facing(entity.getBlockState())) + heater.yawShift) * Mth.DEG_TO_RAD;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            for (Panel panel : heater.panels) {
                Vec3[] quad = panel.corners();
                for (int i = 0; i < 4; i++) {
                    double x = quad[i].x + heater.shiftX;
                    double z = quad[i].z + heater.shiftZ;
                    quad[i] = new Vec3(pos.getX() + 0.5 + x * cos + z * sin, pos.getY() + quad[i].y,
                            pos.getZ() + 0.5 - x * sin + z * cos);
                }
                sides.add(quad);
            }
        }

        /** How strongly it should glow now. The square root makes a half full heater already clearly warm. */
        float target() {
            float value = Mth.clamp(heatOf(entity), 0.0F, 1.0F);
            return value < MIN_HEAT ? 0.0F : Mth.sqrt(value);
        }

        /** How much of the heat reaches a player at this point. */
        float near(Vec3 body) {
            if (glow < MIN_HEAT || heater.screen <= 0.0F) {
                return 0.0F;
            }
            float reach = (REACH_MIN + REACH_HOT * glow) * heater.reach * FarViewClientConfig.heatReach();
            float distance = (float) Math.sqrt(box.distanceToSqr(body));
            float t = 1.0F - distance / reach;
            return t <= 0.0F ? 0.0F : heater.screen * glow * t * t * (3.0F - 2.0F * t);
        }
    }
}
