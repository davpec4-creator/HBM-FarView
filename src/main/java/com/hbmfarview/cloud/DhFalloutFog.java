package com.hbmfarview.cloud;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiFarFogConfig;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiFogConfig;
import net.minecraft.util.Mth;

/**
 * Distant Horizons draws its far terrain with its own fog, so the fallout fog and the smog haze would not hide it.
 * While the player stands under a fallout or smog cloud, its far fog is set to start at once (not saved to its
 * config): fully thick under fallout, thicker the deeper the player is under smog. It gets its own settings back
 * when the player leaves. Only touch this class when Distant Horizons is installed.
 */
final class DhFalloutFog {
    private static final String SOURCE = "HBM Far View";
    /** The thickness only changes in steps, so Distant Horizons is not asked to change its fog every tick. */
    private static final float STEP = 0.1F;
    private static float applied;

    private DhFalloutFog() {
    }

    static void update(float fallout, float smog) {
        float falloutThick = applied >= 1.0F ? (fallout > 0.2F ? 1.0F : 0.0F) : (fallout > 0.35F ? 1.0F : 0.0F);
        float smogThick = Mth.clamp(smog * 1.4F, 0.0F, 1.0F);
        float thickness = Math.round(Math.max(falloutThick, smogThick) / STEP) * STEP;
        if (thickness < STEP) {
            thickness = 0.0F;
        }
        if (Math.abs(thickness - applied) < STEP * 0.5F) {
            return;
        }
        IDhApiFogConfig fog = DhApi.Delayed.configs.graphics().fog();
        IDhApiFarFogConfig far = fog.farFog();
        if (thickness > 0.0F) {
            fog.enableDhFog().setValue(true, SOURCE);
            far.farFogStartDistance().setValue(0.0F, SOURCE);
            far.farFogEndDistance().setValue(0.01F, SOURCE);
            far.farFogMinThickness().setValue(thickness, SOURCE);
            far.farFogMaxThickness().setValue(thickness, SOURCE);
        } else {
            fog.enableDhFog().clearValue();
            far.farFogStartDistance().clearValue();
            far.farFogEndDistance().clearValue();
            far.farFogMinThickness().clearValue();
            far.farFogMaxThickness().clearValue();
        }
        applied = thickness;
    }
}
