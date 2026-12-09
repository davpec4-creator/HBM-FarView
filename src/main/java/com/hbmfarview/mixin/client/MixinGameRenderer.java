package com.hbmfarview.mixin.client;

import com.hbmfarview.FarView;
import com.hbmfarview.client.BlastFlash;
import com.hbmfarview.client.BreathEffects;
import com.hbmfarview.client.HeatEffects;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class MixinGameRenderer {
    @ModifyReturnValue(method = "getDepthFar", at = @At("RETURN"), require = 0)
    private float hbmfarview$depthFar(float original) {
        if (!FarView.recentlySeen()) {
            return original;
        }
        return Math.max(original, FarView.farPlane());
    }

    /** Draws the heat ripples, the breathing effects and the blast flash over the world and the hand, just before the HUD. It runs even when F1 hides the HUD. */
    @Inject(method = "render",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;hideGui:Z"),
            require = 0)
    private void hbmfarview$blastScreen(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        HeatEffects.render(deltaTracker);
        BreathEffects.render(deltaTracker);
        BlastFlash.render(deltaTracker);
    }
}
