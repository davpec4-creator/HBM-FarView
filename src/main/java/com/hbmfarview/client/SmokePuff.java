package com.hbmfarview.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * One puff of smoke that knows the blocks around it. It cannot pass through blocks: inside a shaft built of blocks
 * (walls on at least three sides) it goes straight up, stays narrow and ages slowly, so a chimney of any height
 * carries it to the top. Under a ceiling it follows the shortest way to a place where it can rise again (see
 * {@link SmokeSystem#flow}), so several machines can be led through block ducts into one big chimney. In the open
 * it slows down, grows, gets lighter and is carried by the wind towards +X, like the clouds.
 */
final class SmokePuff {
    private static final float FADE_IN = 0.06F;
    private static final float FADE_OUT = 0.5F;
    private static final double WIND_RAMP = 3.0;
    private static final double STEER = 0.05;
    private static final double MAX_DRIFT = 0.03;
    private static final double CENTER_PULL = 0.2;
    private static final float SHAFT_SIZE = 0.45F;
    private static final float WALL_SIZE = 0.8F;
    private static final float SHAFT_AGING = 0.25F;
    private static final double CEILING_PUSH = 0.04;
    private static final double DUCT_PULL = 0.3;
    private static final double MIN_DUCT_SPEED = 0.15;

    final float u0;
    final float v0;
    double x;
    double y;
    double z;
    double xo;
    double yo;
    double zo;
    float size;
    float sizeO;
    float grey;
    float alpha;
    double distance;

    private final Settings settings;
    private final double rise;
    private final float lifetime;
    private final RandomSource random;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private double xd;
    private double yd;
    private double zd;
    private double driftX;
    private double driftZ;
    private float age;
    private float freeAge;

    SmokePuff(double x, double y, double z, Settings settings, RandomSource random) {
        this.x = this.xo = x;
        this.y = this.yo = y;
        this.z = this.zo = z;
        this.settings = settings;
        this.random = random;
        this.rise = settings.rise * (0.85 + random.nextDouble() * 0.3);
        this.lifetime = Math.max(10.0F, settings.lifetime * (0.85F + random.nextFloat() * 0.3F));
        int shape = random.nextInt(4);
        this.u0 = (shape & 1) * 0.5F;
        this.v0 = (shape >> 1) * 0.5F;
        this.yd = this.rise;
        look(0.0F, 0);
        this.sizeO = this.size;
    }

    /** Returns false when the puff is gone. */
    boolean tick(ClientLevel level) {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        this.sizeO = this.size;

        int walls = walls(level);
        int bx = Mth.floor(this.x);
        int by = Mth.floor(this.y);
        int bz = Mth.floor(this.z);
        boolean buoyant = this.settings.buoyant;
        boolean ceiling = buoyant && solid(level, this.x, by + 1.0, this.z);
        int step = ceiling ? SmokeSystem.flow(level, bx, by, bz) : SmokeSystem.UP;
        boolean duct = ceiling && step >= 0;
        boolean confined = duct || (buoyant && walls >= 3);
        this.age += confined ? SHAFT_AGING : 1.0F;
        if (!confined) {
            this.freeAge += 1.0F;
        }
        if (this.age >= this.lifetime) {
            return false;
        }
        float t = Math.min(1.0F, this.freeAge / this.lifetime);

        if (duct) {
            double speed = Math.max(this.rise, MIN_DUCT_SPEED);
            this.xd = Mth.clamp((bx + 0.5 + SmokeSystem.DX[step] - this.x) * DUCT_PULL, -speed, speed);
            this.zd = Mth.clamp((bz + 0.5 + SmokeSystem.DZ[step] - this.z) * DUCT_PULL, -speed, speed);
            this.yd = (by + 0.5 - this.y) * DUCT_PULL;
        } else if (buoyant && walls >= 3) {
            this.yd = this.rise;
            this.xd = (bx + 0.5 - this.x) * CENTER_PULL;
            this.zd = (bz + 0.5 - this.z) * CENTER_PULL;
        } else {
            double slow = (1.0 - t) * (1.0 - t);
            this.yd = this.rise * slow + this.settings.lift;
            this.driftX = Mth.clamp(this.driftX + (this.random.nextDouble() - 0.5) * this.settings.turbulence, -MAX_DRIFT, MAX_DRIFT);
            this.driftZ = Mth.clamp(this.driftZ + (this.random.nextDouble() - 0.5) * this.settings.turbulence, -MAX_DRIFT, MAX_DRIFT);
            double wind = this.settings.wind * Math.min(1.0, t * WIND_RAMP);
            this.xd += (wind + this.driftX - this.xd) * STEER;
            this.zd += (this.driftZ - this.zd) * STEER;
        }

        if (buoyant && !duct && solid(level, this.x, this.y + this.yd + 0.3, this.z)) {
            this.yd = 0.0;
            this.xd += (this.random.nextDouble() - 0.5) * CEILING_PUSH;
            this.zd += (this.random.nextDouble() - 0.5) * CEILING_PUSH;
        }
        if (!buoyant && solid(level, this.x, this.y + this.yd, this.z)) {
            this.yd = 0.0;
        }
        if (solid(level, this.x + this.xd, this.y, this.z)) {
            this.xd = 0.0;
        }
        if (solid(level, this.x, this.y, this.z + this.zd)) {
            this.zd = 0.0;
        }
        this.x += this.xd;
        this.y += this.yd;
        this.z += this.zd;

        look(t, confined ? 4 : walls);
        return true;
    }

    private void look(float t, int walls) {
        float grow = 1.0F - (1.0F - t) * (1.0F - t);
        this.size = this.settings.startSize + (this.settings.endSize - this.settings.startSize) * grow;
        if (walls >= 3) {
            this.size = Math.min(this.size, SHAFT_SIZE);
        } else if (walls > 0) {
            this.size = Math.min(this.size, WALL_SIZE);
        }
        this.grey = Mth.lerp(t, this.settings.greyStart, this.settings.greyEnd);
        float life = this.age / this.lifetime;
        float fade = life < FADE_IN ? life / FADE_IN : life > FADE_OUT ? 1.0F - (life - FADE_OUT) / (1.0F - FADE_OUT) : 1.0F;
        this.alpha = this.settings.opacity * fade * fade * (3.0F - 2.0F * fade);
    }

    private int walls(ClientLevel level) {
        int count = 0;
        if (solid(level, this.x + 1.0, this.y, this.z)) count++;
        if (solid(level, this.x - 1.0, this.y, this.z)) count++;
        if (solid(level, this.x, this.y, this.z + 1.0)) count++;
        if (solid(level, this.x, this.y, this.z - 1.0)) count++;
        return count;
    }

    private boolean solid(ClientLevel level, double px, double py, double pz) {
        this.cursor.set(Mth.floor(px), Mth.floor(py), Mth.floor(pz));
        if (!level.isLoaded(this.cursor)) {
            return false;
        }
        return !level.getBlockState(this.cursor).getCollisionShape(level, this.cursor).isEmpty();
    }

    static boolean blocked(ClientLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Look and movement of the puffs of one source. Sizes are half the width in blocks, speeds in blocks per tick.
     * lift is the steady vertical speed. buoyant puffs are warm smoke: they climb shafts and look for a way up
     * under a ceiling. Dust is not buoyant: it only hangs in the air and drifts.
     */
    record Settings(float startSize, float endSize, int lifetime, float greyStart, float greyEnd, float opacity,
                    double rise, double wind, double turbulence, double lift, boolean buoyant) {
    }
}
