package com.hbmfarview.client;

import com.hbmfarview.FarView;
import com.hbmfarview.FarViewClientConfig;
import com.hbmfarview.FarViewClientConfig.FlashMode;
import com.hbmfarview.HbmFarView;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * The flash of a nuclear explosion, only visual and only for this player. It replaces the white flash of NTM
 * (see MixinNukeScreenEffects).
 *
 * REALISM, after how a real nuclear flash looks (Glasstone and Dolan, flash blindness studies):
 * - a very short first flash, bluish white, then a short dip, then the second, longer flash, yellowish white,
 *   that fades over a few seconds. The thermal pulse of a real weapon has the same two peaks.
 * - dazzle: the light reflected from the sky and the ground bleaches the whole view, also when looking away.
 * - afterimage: when looking at the explosion, a spot stays where the fireball was on the screen. It moves with
 *   the view, because it is on the eye, not in the world. It is bright at first and then turns dark.
 * At night everything lasts longer, because the eye is adapted to the dark.
 * CINEMATIC: like the Trinity test in a film. A short white flash, an orange glare that fades, then the world goes
 * dark for a few seconds and only the mushroom cloud stays visible and glows, then the light comes back.
 *
 * A flash starts only for an explosion that is new when it is first seen, so walking up to an old mushroom cloud
 * does not blind the player. The layers are drawn by BlastScreen.
 */
@EventBusSubscriber(modid = HbmFarView.MOD_ID, value = Dist.CLIENT)
public final class BlastFlash {
    private static final Logger LOG = LoggerFactory.getLogger(BlastFlash.class);
    /** An explosion seen later than this many ticks after it started gives no flash. */
    private static final int MAX_START_AGE = 40;
    /** Looking directly away still keeps this part of the white flash. */
    private static final float MIN_LOOK = 0.45F;

    // REALISM timing, in ticks.
    private static final float FIRST_PULSE = 1.5F;
    private static final float FIRST_FADE = 0.7F;
    private static final float SECOND_RISE = 6.0F;
    private static final float MIN_SECOND_FADE = 30.0F;
    private static final float EXTRA_SECOND_FADE = 60.0F;
    private static final float SECOND_PEAK = 0.85F;
    private static final float DAZZLE = 0.55F;
    /** Looking at least this much towards the explosion (dot product) leaves an afterimage. */
    private static final float AFTERIMAGE_LOOK = 0.75F;
    private static final float MIN_AFTERIMAGE = 300.0F;
    private static final float EXTRA_AFTERIMAGE = 500.0F;
    /** The longest night stretches the times by this factor. */
    private static final float NIGHT_LONGER = 1.6F;

    // CINEMATIC timing, in ticks.
    private static final float WHITE_HOLD = 3.0F;
    private static final float WHITE_FADE = 22.0F;
    private static final float GLARE_RISE = 5.0F;
    private static final float GLARE_START_FADE = 10.0F;
    private static final float GLARE_FADE = 50.0F;
    private static final float GLARE_PEAK = 0.75F;
    private static final float DARK_START = 6.0F;
    private static final float DARK_RISE = 30.0F;
    private static final float DARK_RETURN = 70.0F;

    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final Set<Integer> SEEN = new HashSet<>();
    private static final List<Integer> TOREX_IDS = new ArrayList<>();
    private static ClientLevel lastLevel;
    private static boolean drawn;

    private BlastFlash() {
    }

    private static final class Flash {
        final int entityId;
        final double x;
        final double y;
        final double z;
        final long start;
        /** Afterimage on the screen: x, y, radius and strength; set at the first frame after the flash. */
        boolean afterimageSet;
        float[] afterimage;

        Flash(int entityId, double x, double y, double z, long start) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.start = start;
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != lastLevel) {
            FLASHES.clear();
            SEEN.clear();
            lastLevel = level;
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();
        if (FarViewClientConfig.blastFlash()) {
            for (Entity entity : level.entitiesForRendering()) {
                if (FarView.isNuke(entity) && SEEN.add(entity.getId()) && entity.tickCount <= MAX_START_AGE) {
                    FLASHES.add(new Flash(entity.getId(), entity.getX(), entity.getY(), entity.getZ(), now - entity.tickCount));
                    drawn = false;
                    Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
                    LOG.info("[HBM Far View] Blast flash started, {} blocks away, mode {}",
                            (int) Math.sqrt(entity.distanceToSqr(cam)), FarViewClientConfig.flashMode());
                }
            }
        }
        Iterator<Flash> it = FLASHES.iterator();
        while (it.hasNext()) {
            if (now - it.next().start > lifetime()) {
                it.remove();
                if (FLASHES.isEmpty() && !drawn) {
                    LOG.warn("[HBM Far View] The blast flash was never drawn; the screen hook in GameRenderer is not active.");
                }
            }
        }
    }

    /** Called by MixinGameRenderer after the world and the hand are drawn, before the HUD. Also works with F1. */
    public static void render(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || FLASHES.isEmpty() || !FarViewClientConfig.blastFlash()) {
            return;
        }
        drawn = true;
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float time = level.getGameTime() + partialTick;
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        Vector3f look = camera.getLookVector();
        boolean cinematic = FarViewClientConfig.flashMode() == FlashMode.CINEMATIC;
        float white = 0.0F;
        float glare = 0.0F;
        float dark = 0.0F;
        float dazzle = 0.0F;
        float warm = 0.0F;
        float[] afterimage = null;
        float afterimageAge = 1.0F;
        TOREX_IDS.clear();
        for (Flash flash : FLASHES) {
            float age = time - flash.start;
            if (age < 0.0F) {
                continue;
            }
            double distance = cam.distanceTo(new Vec3(flash.x, flash.y, flash.z));
            float facing = lookFactor(flash, cam, look, distance);
            if (cinematic) {
                float strength = cinematicStrength(distance);
                if (strength <= 0.0F) {
                    continue;
                }
                white = Math.max(white, strength * facing * whiteLevel(age));
                glare = Math.max(glare, strength * GLARE_PEAK * glareLevel(age));
                dark = Math.max(dark, strength * darkLevel(age));
                TOREX_IDS.add(flash.entityId);
            } else {
                float strength = realismStrength(distance);
                if (strength <= 0.0F) {
                    continue;
                }
                float night = 1.0F + (NIGHT_LONGER - 1.0F) * (1.0F - level.getSkyDarken(partialTick));
                float first = firstPulse(age);
                float second = secondPulse(age, strength, night);
                white = Math.max(white, Math.min(1.0F, strength * facing * Math.max(first, SECOND_PEAK * second) * 1.3F));
                dazzle = Math.max(dazzle, strength * DAZZLE * (0.35F + 0.65F * facing) * second);
                warm = Math.max(warm, second > first ? 1.0F : 0.0F);
                if (!flash.afterimageSet) {
                    flash.afterimageSet = true;
                    flash.afterimage = afterimageAt(flash, cam, look, distance, strength);
                }
                if (flash.afterimage != null) {
                    float life = (MIN_AFTERIMAGE + EXTRA_AFTERIMAGE * strength) * night;
                    afterimage = flash.afterimage;
                    afterimageAge = Math.min(1.0F, age / life);
                }
            }
        }
        if (white <= 0.004F && glare <= 0.004F && dark <= 0.004F && dazzle <= 0.004F && afterimage == null) {
            return;
        }
        float[] whiteColor = cinematic ? BlastScreen.WHITE : warm > 0.0F ? BlastScreen.WARM_WHITE : BlastScreen.COOL_WHITE;
        BlastScreen.draw(level, partialTick, TOREX_IDS, dark, glare, white, whiteColor, dazzle, afterimage, afterimageAge);
    }

    /**
     * REALISM: full up to 40 % of flashDistance, then fading to 0 at flashDistance. A real fireball is many times
     * brighter than the sun even far away, so the eye is overwhelmed over a long distance.
     */
    private static float realismStrength(double distance) {
        double max = Math.max(1, FarViewClientConfig.flashDistance());
        return smooth((float) ((max - distance) / (max * 0.6)));
    }

    /** CINEMATIC: full up to half of flashDistance, then fading to 0 at flashDistance. */
    private static float cinematicStrength(double distance) {
        double max = Math.max(1, FarViewClientConfig.flashDistance());
        return smooth((float) ((max - distance) / (max * 0.5)));
    }

    /** 1 when looking straight at the explosion, MIN_LOOK when looking straight away. */
    private static float lookFactor(Flash flash, Vec3 cam, Vector3f look, double distance) {
        if (distance < 1.0) {
            return 1.0F;
        }
        double dot = ((flash.x - cam.x) * look.x() + (flash.y - cam.y) * look.y() + (flash.z - cam.z) * look.z()) / distance;
        float facing = (float) (dot + 1.0) * 0.5F;
        return Mth.lerp((float) Math.pow(facing, 1.5), MIN_LOOK, 1.0F);
    }

    /** REALISM: the first, very short flash. */
    private static float firstPulse(float age) {
        if (age <= FIRST_PULSE) {
            return 1.0F;
        }
        return (float) Math.exp(-(age - FIRST_PULSE) / FIRST_FADE);
    }

    /** REALISM: the second flash; it rises in a few ticks and fades slower when close and at night. */
    private static float secondPulse(float age, float strength, float night) {
        float rise = smooth(age / SECOND_RISE);
        if (age <= SECOND_RISE) {
            return rise;
        }
        float fade = (MIN_SECOND_FADE + EXTRA_SECOND_FADE * strength) * night;
        return (float) Math.exp(-(age - SECOND_RISE) / fade);
    }

    /**
     * REALISM: where the afterimage sits on the screen, or null when the player did not look at the explosion.
     * Returns {x, y, radius, strength}.
     */
    private static float[] afterimageAt(Flash flash, Vec3 cam, Vector3f look, double distance, float strength) {
        if (distance < 1.0) {
            return null;
        }
        double dot = ((flash.x - cam.x) * look.x() + (flash.y - cam.y) * look.y() + (flash.z - cam.z) * look.z()) / distance;
        if (dot < AFTERIMAGE_LOOK) {
            return null;
        }
        float[] spot = BlastScreen.toScreen(flash.x, flash.y + 20.0, flash.z, 40.0F);
        if (spot == null) {
            return null;
        }
        float facing = (float) ((dot - AFTERIMAGE_LOOK) / (1.0 - AFTERIMAGE_LOOK));
        return new float[]{spot[0], spot[1], Math.max(8.0F, spot[2]), strength * (0.4F + 0.6F * facing)};
    }

    /** CINEMATIC: a very short full white. */
    private static float whiteLevel(float age) {
        if (age <= WHITE_HOLD) {
            return 1.0F;
        }
        return 1.0F - smooth((age - WHITE_HOLD) / WHITE_FADE);
    }

    /** CINEMATIC: the orange glare that follows the white flash. */
    private static float glareLevel(float age) {
        return smooth(age / GLARE_RISE) * (1.0F - smooth((age - GLARE_START_FADE) / GLARE_FADE));
    }

    /** CINEMATIC: the darkness rises behind the glare, holds for cinematicSeconds and then the light returns. */
    private static float darkLevel(float age) {
        float hold = FarViewClientConfig.cinematicSeconds() * 20.0F;
        return smooth((age - DARK_START) / DARK_RISE) * (1.0F - smooth((age - hold) / DARK_RETURN));
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static float lifetime() {
        float realism = (MIN_AFTERIMAGE + EXTRA_AFTERIMAGE) * NIGHT_LONGER;
        float cinematic = FarViewClientConfig.cinematicSeconds() * 20.0F + DARK_RETURN;
        return Math.max(realism, cinematic) + 20.0F;
    }
}
