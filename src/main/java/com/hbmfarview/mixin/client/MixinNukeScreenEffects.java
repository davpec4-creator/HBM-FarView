package com.hbmfarview.mixin.client;

import com.hbmfarview.FarViewClientConfig;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * NTM turns the whole screen white for 5 seconds after every nuclear explosion, at any distance. While the Far View
 * flash is on, that one is skipped so the two do not add up.
 */
@Mixin(targets = "com.hbm.client.NukeScreenEffects")
public abstract class MixinNukeScreenEffects {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
    private static void hbmfarview$ownFlash(GuiGraphics graphics, CallbackInfo ci) {
        if (FarViewClientConfig.blastFlash()) {
            ci.cancel();
        }
    }
}
