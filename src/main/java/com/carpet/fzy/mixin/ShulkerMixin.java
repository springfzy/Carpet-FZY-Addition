package com.carpet.fzy.mixin;

import com.carpet.fzy.FZYSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Shulker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Shulker.class)
public abstract class ShulkerMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void fzy$optimizeShulkerTick(CallbackInfo ci) {
        if (!FZYSettings.ShulkerOptimization || !FZYSettings.ShulkerIdleSkipTick) return;

        Shulker shulker = (Shulker) (Object) this;
        if (!(shulker.level() instanceof ServerLevel level)) return;

        if (shulker.getTarget() != null) return;
        if (shulker.hurtTime > 0) return;
        if (shulker.isPassenger() || shulker.isVehicle()) return;
        if (shulker.getPortalCooldown() > 0) return;

        if (shulker.getDeltaMovement().lengthSqr() > 1.0E-4) return;

        int interval = Math.max(1, FZYSettings.ShulkerIdleCheckInterval);
        if (level.getGameTime() % interval != 0) {
            ci.cancel();
        }
    }
}