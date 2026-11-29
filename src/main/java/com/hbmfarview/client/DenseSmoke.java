package com.hbmfarview.client;

import com.hbmfarview.FarViewClientConfig;
import com.hbmfarview.cloud.CloudWeather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/**
 * Replaces the smoke of NTM machines with Far View smoke puffs (see {@link SmokeSystem}).
 * Chimneys and the blast furnace send a "tower" particle with a dark colour; its size and life values are kept, so
 * a big chimney still smokes more than the furnace. The white steam of cooling towers has no dark colour and stays
 * as NTM draws it. The wood burner uses vanilla smoke; it gets a smaller plume that goes up more steeply.
 * Coal dust blocks get a thin grey dust instead of black smoke.
 */
public final class DenseSmoke {
    private static final int DARK_LIMIT = 128;

    private static final int TOWER_PUFFS = 4;
    private static final float TOWER_START = 0.4F;
    private static final float TOWER_START_PER_BASE = 1.0F;
    private static final float TOWER_END_PER_MAX = 1.3F;
    private static final double TOWER_RISE = 0.35;
    private static final double TOWER_WIND = 0.08;
    private static final double TOWER_TURBULENCE = 0.004;

    private static final float BURNER_START = 0.2F;
    private static final float BURNER_END = 1.1F;
    private static final int BURNER_LIFE = 90;
    private static final double BURNER_RISE = 0.22;
    private static final double BURNER_WIND = 0.025;
    private static final double SMOKE_LIFT = 0.01;
    /** How much each puff of smoke counts towards a smog cloud (see CloudWeather.smoke). */
    private static final float TOWER_SMOG = 1.0F;
    private static final float BURNER_SMOG = 0.15F;

    private static final SmokePuff.Settings COAL_DUST = new SmokePuff.Settings(1.25F, 3.25F, 90, 0.55F, 0.68F, 0.22F,
            0.0, 0.0, 0.003, -0.002, false);

    private DenseSmoke() {
    }

    /** Returns true when the particle was replaced and NTM should not make its own. */
    public static boolean tower(ClientLevel level, double x, double y, double z, CompoundTag tag) {
        if (!FarViewClientConfig.customSmoke() || tag == null || !tag.contains("color")) {
            return false;
        }
        int color = tag.getInt("color");
        float average = (((color >> 16) & 255) + ((color >> 8) & 255) + (color & 255)) / 3.0F / 255.0F;
        if (average * 255.0F >= DARK_LIMIT) {
            return false;
        }
        CloudWeather.smoke(x, z, TOWER_SMOG);
        int count = puffs(TOWER_PUFFS);
        if (count == 0) {
            return true;
        }
        float size = FarViewClientConfig.smokeSize();
        float base = tag.getFloat("base");
        float max = tag.getFloat("max");
        int life = Math.round(tag.getInt("life") * FarViewClientConfig.smokeLifetime());
        float grey = 0.22F + average * 0.4F;
        SmokePuff.Settings settings = new SmokePuff.Settings(
                (TOWER_START + base * TOWER_START_PER_BASE) * size, max * TOWER_END_PER_MAX * size, life,
                grey, grey + 0.2F, FarViewClientConfig.smokeOpacity(), TOWER_RISE, TOWER_WIND, TOWER_TURBULENCE, SMOKE_LIFT, true);
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            double spread = base * 0.6;
            add(level, x + (random.nextDouble() - 0.5) * spread, y + random.nextDouble() * 0.5, z + (random.nextDouble() - 0.5) * spread, settings);
        }
        return true;
    }

    /** Called every tick while the wood burner runs. Returns true when the vanilla smoke should be skipped. */
    public static boolean woodBurner(ClientLevel level, double x, double y, double z) {
        if (!FarViewClientConfig.customSmoke()) {
            return false;
        }
        CloudWeather.smoke(x, z, BURNER_SMOG);
        if (puffs(1) == 0) {
            return true;
        }
        float size = FarViewClientConfig.smokeSize();
        int life = Math.round(BURNER_LIFE * FarViewClientConfig.smokeLifetime());
        SmokePuff.Settings settings = new SmokePuff.Settings(BURNER_START * size, BURNER_END * size, life,
                0.38F, 0.6F, FarViewClientConfig.smokeOpacity() * 0.85F, BURNER_RISE, BURNER_WIND, TOWER_TURBULENCE * 0.5, SMOKE_LIFT, true);
        add(level, x, y, z, settings);
        return true;
    }

    /** Coal dust in the air: light grey, thin and slow, instead of the black vanilla smoke NTM uses. */
    public static boolean coalDust(ClientLevel level, double x, double y, double z) {
        if (!FarViewClientConfig.coalDustEffects()) {
            return false;
        }
        if (puffs(1) > 0) {
            add(level, x, y, z, COAL_DUST);
        }
        return true;
    }

    private static int puffs(int full) {
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        if (status == ParticleStatus.MINIMAL) {
            return 0;
        }
        return status == ParticleStatus.DECREASED ? Math.max(1, full / 2) : full;
    }

    private static void add(ClientLevel level, double x, double y, double z, SmokePuff.Settings settings) {
        SmokeSystem.add(level, x, y, z, settings);
    }
}
