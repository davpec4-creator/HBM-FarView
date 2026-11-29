package com.hbmfarview.mixin.client;

import com.hbmfarview.client.BreathEffects;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NTM shows its hazard messages here ("It's hard to breathe here.", "My lungs are burning."); the breathing effects listen to them. */
@Mixin(targets = "com.hbm.client.render.RenderInfoSystem")
public abstract class MixinRenderInfoSystem {
    @Inject(method = "displayTooltip", at = @At("HEAD"), require = 0)
    private static void hbmfarview$hazardInfo(Component message, int millis, int id, CallbackInfo ci) {
        BreathEffects.onInfo(message);
    }
}
