package com.hbmfarview.mixin.client;

import com.hbmfarview.client.DenseSmoke;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NTM coal dust blocks puff black vanilla smoke; it is replaced by thin grey dust. */
@Mixin(targets = "com.hbm.blocks.gas.BlockGasCoal")
public abstract class MixinBlockGasCoal {
    @WrapOperation(method = "animateTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"), require = 0)
    private void hbmfarview$dust(Level level, ParticleOptions particle, double x, double y, double z,
                                 double dx, double dy, double dz, Operation<Void> original) {
        if (level instanceof ClientLevel clientLevel && DenseSmoke.coalDust(clientLevel, x, y, z)) {
            return;
        }
        original.call(level, particle, x, y, z, dx, dy, dz);
    }
}
