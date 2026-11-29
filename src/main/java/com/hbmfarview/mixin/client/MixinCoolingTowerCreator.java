package com.hbmfarview.mixin.client;

import com.hbmfarview.client.DenseSmoke;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NTM chimneys and the blast furnace make their smoke here; dark smoke is replaced by the Far View smoke. */
@Mixin(targets = "com.hbm.client.particle.CoolingTowerCreator")
public abstract class MixinCoolingTowerCreator {
    @Inject(method = "makeParticle", at = @At("HEAD"), cancellable = true, require = 0)
    private void hbmfarview$customSmoke(ClientLevel level, Player player, RandomSource random, double x, double y, double z, CompoundTag tag, CallbackInfo ci) {
        if (DenseSmoke.tower(level, x, y, z, tag)) {
            ci.cancel();
        }
    }
}
