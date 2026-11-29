package com.hbmfarview.client;

import com.hbmfarview.FarViewClientConfig;
import com.hbmfarview.HbmFarView;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.material.FogType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What breathing NTM coal dust or asbestos looks and sounds like. Only visual and only for this player.
 *
 * Coal dust: while the player stands in a coal dust block, dark specks settle on the screen and slide down, and a
 * grey fog closes in; after leaving the dust the fog lasts 2 more seconds. The cough only comes when NTM says the
 * dust is being breathed ("It's hard to breathe here."), so a mask stops the cough but not the dirt and the fog.
 *
 * Asbestos: when NTM says "My lungs are burning." the player breathes fast and heavily, the view darkens at the
 * edges with every breath and faint white fibres float around. The breathing sound repeats as long as the
 * asbestos lasts; after the last contact the breathing calms down over the configured time.
 *
 * /farview test coaldust|asbestos [seconds] starts the effects without NTM.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
public final class BreathEffects {
    private static final String COAL_GAS = "com.hbm.blocks.gas.BlockGasCoal";
    private static final String COAL_INFO = "info.coaldust";
    private static final String ASBESTOS_INFO = "info.asbestos";

    private static final int AFTER_FOG_TICKS = 40;
    private static final float DUST_FOG_DISTANCE = 10.0F;
    private static final float[] DUST_FOG_COLOR = {0.36F, 0.35F, 0.33F};
    private static final float DUST_FOG_STRENGTH = 0.85F;
    private static final int COUGH_WINDOW = 60;
    private static final int COUGH_MIN_GAP = 80;
    private static final int COUGH_EXTRA_GAP = 100;
    private static final float COUGH_KICK = 2.5F;
    private static final float COUGH_SPEED = 3.0F;
    private static final int COUGH_SECOND = 7;

    private static final int MAX_SPOTS = 26;
    private static final float SPOT_CHANCE = 0.12F;
    private static final float[] SPOT_COLOR = {0.07F, 0.06F, 0.05F};
    private static final float SPOT_ALPHA = 0.8F;
    private static final int SPOT_FADE_IN = 10;

    private static final int ASBESTOS_HOLD = 60;
    private static final float ASBESTOS_RISE = 0.03F;
    private static final float SLOW_BREATH = 55.0F;
    private static final float FAST_BREATH = 22.0F;
    private static final float BREATH_PITCH = 0.8F;
    private static final float VIGNETTE = 0.35F;
    private static final float VIGNETTE_PULSE = 0.25F;
    private static final float FIBRE_CHANCE = 0.5F;
    private static final int SEGMENTS = 48;

    private static final ResourceLocation COUGH = sound("cough");
    private static final ResourceLocation BREATH = sound("breath");
    /** Length of the breathing sound in ticks; it is played again after this while the asbestos lasts. */
    private static final int BREATH_SOUND_TICKS = 100;
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final List<Spot> SPOTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static int coalTest;
    private static int asbestosTest;
    private static boolean inDust;
    private static float dust;
    private static int afterFog;
    private static int coughWindow;
    private static int coughGap;
    private static int coughAge = -1;
    private static int asbestosHold;
    private static float asbestos;
    private static float breathPhase;
    private static float breathPhaseO;
    private static int breathSound;

    private BreathEffects() {
    }

    /** Called by the command. */
    public static void test(boolean coal, int seconds) {
        if (coal) {
            coalTest = seconds * 20;
        } else {
            asbestosTest = seconds * 20;
        }
    }

    /** Called for every NTM info message (see MixinRenderInfoSystem). */
    public static void onInfo(Component message) {
        if (has(message, COAL_INFO)) {
            coughWindow = COUGH_WINDOW;
        }
        if (has(message, ASBESTOS_INFO)) {
            asbestosHold = ASBESTOS_HOLD;
        }
    }

    private static boolean has(Component component, String key) {
        if (component.getContents() instanceof TranslatableContents contents) {
            if (contents.getKey().equals(key)) {
                return true;
            }
            for (Object arg : contents.getArgs()) {
                if (arg instanceof Component child && has(child, key)) {
                    return true;
                }
            }
        }
        for (Component sibling : component.getSiblings()) {
            if (has(sibling, key)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        tickCoal(mc.level, player);
        tickAsbestos(mc.level, player);
    }

    private static void tickCoal(ClientLevel level, LocalPlayer player) {
        boolean enabled = FarViewClientConfig.coalDustEffects();
        if (coalTest > 0) {
            coalTest--;
        }
        boolean was = inDust;
        inDust = enabled && (coalTest > 0 || coalGas(level, player.blockPosition()) || coalGas(level, BlockPos.containing(player.getEyePosition())));
        if (was && !inDust) {
            afterFog = AFTER_FOG_TICKS;
        } else if (afterFog > 0) {
            afterFog--;
        }
        dust = inDust ? Math.min(1.0F, dust + 0.05F) : Math.max(0.0F, dust - 0.1F);

        if (inDust && SPOTS.size() < MAX_SPOTS && RANDOM.nextFloat() < SPOT_CHANCE) {
            SPOTS.add(new Spot());
        }
        Iterator<Spot> it = SPOTS.iterator();
        while (it.hasNext()) {
            if (!it.next().tick()) {
                it.remove();
            }
        }

        if (coughWindow > 0) {
            coughWindow--;
        }
        if (coughGap > 0) {
            coughGap--;
        }
        if (coughAge >= 0) {
            coughAge++;
            if (coughAge > COUGH_SECOND * 4) {
                coughAge = -1;
            }
        }
        boolean wantsCough = enabled && (coughWindow > 0 || coalTest > 0);
        if (wantsCough && coughGap == 0) {
            coughAge = 0;
            coughGap = COUGH_MIN_GAP + RANDOM.nextInt(COUGH_EXTRA_GAP);
            play(COUGH, 0.8F, 0.9F + RANDOM.nextFloat() * 0.2F);
        }
    }

    private static void tickAsbestos(ClientLevel level, LocalPlayer player) {
        boolean enabled = FarViewClientConfig.asbestosEffects();
        if (asbestosTest > 0) {
            asbestosTest--;
        }
        if (asbestosHold > 0) {
            asbestosHold--;
        }
        boolean active = enabled && (asbestosHold > 0 || asbestosTest > 0);
        if (!active) {
            breathSound = 0;
        } else if (--breathSound <= 0) {
            play(BREATH, 0.8F, 1.0F);
            breathSound = BREATH_SOUND_TICKS;
        }
        if (active) {
            asbestos = Math.min(1.0F, asbestos + ASBESTOS_RISE);
        } else {
            asbestos = Math.max(0.0F, asbestos - 1.0F / (FarViewClientConfig.asbestosLinger() * 20.0F));
        }
        breathPhaseO = breathPhase;
        if (asbestos <= 0.0F) {
            breathPhase = 0.0F;
            breathPhaseO = 0.0F;
            return;
        }
        float period = Mth.lerp(asbestos, SLOW_BREATH, FAST_BREATH);
        breathPhase += 1.0F / period;
        if (breathPhase >= 1.0F) {
            breathPhase -= 1.0F;
            breathPhaseO -= 1.0F;
        }
        if (RANDOM.nextFloat() < FIBRE_CHANCE * asbestos) {
            double x = player.getX() + (RANDOM.nextDouble() - 0.5) * 6.0;
            double y = player.getEyeY() + (RANDOM.nextDouble() - 0.5) * 3.0;
            double z = player.getZ() + (RANDOM.nextDouble() - 0.5) * 6.0;
            level.addParticle(ParticleTypes.WHITE_ASH, x, y, z, 0.0, 0.0, 0.0);
        }
    }

    private static boolean coalGas(ClientLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock().getClass().getName().equals(COAL_GAS);
    }

    private static float fog() {
        if (inDust) {
            return dust;
        }
        return afterFog / (float) AFTER_FOG_TICKS;
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        float f = fog();
        if (f <= 0.0F || event.getType() != FogType.NONE) {
            return;
        }
        float t = f * f * (3.0F - 2.0F * f);
        float current = Math.max(DUST_FOG_DISTANCE, event.getFarPlaneDistance());
        float end = (float) Math.exp(Mth.lerp(t, Math.log(current), Math.log(DUST_FOG_DISTANCE)));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), end));
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), end * 0.05F));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        float t = fog() * DUST_FOG_STRENGTH;
        if (t <= 0.0F) {
            return;
        }
        event.setRed(Mth.lerp(t, event.getRed(), DUST_FOG_COLOR[0]));
        event.setGreen(Mth.lerp(t, event.getGreen(), DUST_FOG_COLOR[1]));
        event.setBlue(Mth.lerp(t, event.getBlue(), DUST_FOG_COLOR[2]));
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float partial = (float) event.getPartialTick();
        float pitch = 0.0F;
        if (asbestos > 0.0F) {
            float phase = Mth.lerp(partial, breathPhaseO, breathPhase);
            pitch += Mth.sin(phase * Mth.TWO_PI) * BREATH_PITCH * asbestos;
        }
        if (coughAge >= 0) {
            float age = coughAge + partial;
            pitch += kick(age) + kick(age - COUGH_SECOND) * 0.7F;
        }
        if (pitch != 0.0F) {
            event.setPitch(event.getPitch() + pitch);
        }
    }

    /** A quick nod down and back, like the head moving with a cough. */
    private static float kick(float age) {
        if (age <= 0.0F) {
            return 0.0F;
        }
        float t = age / COUGH_SPEED;
        return COUGH_KICK * t * (float) Math.exp(1.0F - t);
    }

    /** Draws the screen part. Called from MixinGameRenderer after the world, before the HUD. */
    public static void render(DeltaTracker delta) {
        if (SPOTS.isEmpty() && asbestos <= 0.0F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float width = mc.getWindow().getGuiScaledWidth();
        float height = mc.getWindow().getGuiScaledHeight();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (asbestos > 0.0F) {
            float phase = Mth.lerp(partial, breathPhaseO, breathPhase);
            float breath = 0.5F - 0.5F * Mth.cos(phase * Mth.TWO_PI);
            vignette(width, height, asbestos * (VIGNETTE + VIGNETTE_PULSE * breath));
        }
        if (!SPOTS.isEmpty()) {
            BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (Spot spot : SPOTS) {
                spot.draw(builder, width, height, partial);
            }
            upload(builder);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Dark edges: clear in an ellipse in the middle, dark towards the corners. */
    private static void vignette(float width, float height, float alpha) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float cx = width * 0.5F;
        float cy = height * 0.5F;
        float inner = 0.45F;
        float outer = 0.9F;
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i / (float) SEGMENTS * Mth.TWO_PI;
            float a1 = (i + 1) / (float) SEGMENTS * Mth.TWO_PI;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            builder.addVertex(IDENTITY, cx + c0 * cx * inner * 1.4F, cy + s0 * cy * inner * 1.4F, 0.0F).setColor(0.0F, 0.0F, 0.0F, 0.0F);
            builder.addVertex(IDENTITY, cx + c1 * cx * inner * 1.4F, cy + s1 * cy * inner * 1.4F, 0.0F).setColor(0.0F, 0.0F, 0.0F, 0.0F);
            builder.addVertex(IDENTITY, cx + c1 * cx * outer * 1.6F, cy + s1 * cy * outer * 1.6F, 0.0F).setColor(0.0F, 0.0F, 0.0F, alpha);
            builder.addVertex(IDENTITY, cx + c0 * cx * outer * 1.6F, cy + s0 * cy * outer * 1.6F, 0.0F).setColor(0.0F, 0.0F, 0.0F, alpha);
        }
        upload(builder);
    }

    private static void upload(BufferBuilder builder) {
        MeshData mesh = builder.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void play(ResourceLocation sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch,
                RANDOM, false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
    }

    private static ResourceLocation sound(String name) {
        return ResourceLocation.fromNamespaceAndPath(HbmFarView.MOD_ID, name);
    }

    private static void reset() {
        SPOTS.clear();
        inDust = false;
        dust = 0.0F;
        afterFog = 0;
        coughWindow = 0;
        coughAge = -1;
        asbestosHold = 0;
        asbestos = 0.0F;
        coalTest = 0;
        asbestosTest = 0;
    }

    /**
     * A speck of dust on the "lens": a few overlapping rectangles, so every speck has its own odd shape. It fades in,
     * then starts sliding down faster and faster and fades out while it slides. Positions are in GUI pixels.
     */
    private static final class Spot {
        private final float x;
        private final float[] rects;
        private final int lifetime;
        private float y;
        private float yo;
        private float speed;
        private int age;

        Spot() {
            this.x = RANDOM.nextFloat();
            this.y = RANDOM.nextFloat() * 0.75F;
            this.yo = this.y;
            this.lifetime = 120 + RANDOM.nextInt(100);
            int count = 2 + RANDOM.nextInt(3);
            this.rects = new float[count * 4];
            for (int i = 0; i < count; i++) {
                float w = 2.0F + RANDOM.nextInt(7);
                float h = 2.0F + RANDOM.nextInt(6);
                float ox = i == 0 ? 0.0F : RANDOM.nextInt(7) - 3.0F;
                float oy = i == 0 ? 0.0F : RANDOM.nextInt(7) - 3.0F;
                this.rects[i * 4] = ox - w * 0.5F;
                this.rects[i * 4 + 1] = oy - h * 0.5F;
                this.rects[i * 4 + 2] = w;
                this.rects[i * 4 + 3] = h;
            }
        }

        boolean tick() {
            this.yo = this.y;
            this.age++;
            if (this.age > SPOT_FADE_IN) {
                this.speed = Math.min(0.004F, this.speed + 0.00004F);
                this.y += this.speed;
            }
            return this.age < this.lifetime && this.y < 1.1F;
        }

        void draw(BufferBuilder builder, float width, float height, float partial) {
            float alpha;
            if (this.age < SPOT_FADE_IN) {
                alpha = (this.age + partial) / SPOT_FADE_IN;
            } else {
                alpha = 1.0F - (this.age - SPOT_FADE_IN + partial) / (float) (this.lifetime - SPOT_FADE_IN);
            }
            alpha = Mth.clamp(alpha, 0.0F, 1.0F) * SPOT_ALPHA;
            float px = this.x * width;
            float py = Mth.lerp(partial, this.yo, this.y) * height;
            for (int i = 0; i < this.rects.length; i += 4) {
                float x0 = Mth.floor(px + this.rects[i]);
                float y0 = Mth.floor(py + this.rects[i + 1]);
                float x1 = x0 + this.rects[i + 2];
                float y1 = y0 + this.rects[i + 3];
                builder.addVertex(IDENTITY, x0, y0, 0.0F).setColor(SPOT_COLOR[0], SPOT_COLOR[1], SPOT_COLOR[2], alpha);
                builder.addVertex(IDENTITY, x0, y1, 0.0F).setColor(SPOT_COLOR[0], SPOT_COLOR[1], SPOT_COLOR[2], alpha);
                builder.addVertex(IDENTITY, x1, y1, 0.0F).setColor(SPOT_COLOR[0], SPOT_COLOR[1], SPOT_COLOR[2], alpha);
                builder.addVertex(IDENTITY, x1, y0, 0.0F).setColor(SPOT_COLOR[0], SPOT_COLOR[1], SPOT_COLOR[2], alpha);
            }
        }
    }
}
