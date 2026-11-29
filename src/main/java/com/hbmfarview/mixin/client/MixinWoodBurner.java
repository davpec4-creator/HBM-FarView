package com.hbmfarview.mixin.client;

import com.hbmfarview.client.DenseSmoke;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The NTM wood burner puts out one vanilla smoke particle per tick; it is replaced by the Far View smoke. */
@Mixin(targets = "com.hbm.tileentity.machine.TileEntityMachineWoodBurner")
public abstract class MixinWoodBurner {
    @WrapOperation(method = "clientTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"), require = 0)
    private static void hbmfarview$customSmoke(Level level, ParticleOptions particle, double x, double y, double z,
                                               double dx, double dy, double dz, Operation<Void> original) {
        if (level instanceof ClientLevel clientLevel && DenseSmoke.woodBurner(clientLevel, x, y, z)) {
            return;
        }
        original.call(level, particle, x, y, z, dx, dy, dz);
    }
}
