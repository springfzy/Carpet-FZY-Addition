package com.carpet.fzy.mixin;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.access.FZYBoatAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class AbstractBoatMixin implements FZYBoatAccess {
    @Unique
    private boolean fzyFrozen = false;

    @Override
    public boolean fzyIsFrozen() {
        return fzyFrozen;
    }

    @Override
    public void fzySetFrozen(boolean frozen) {
        this.fzyFrozen = frozen;
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void fzy$optimizeBoatTick(CallbackInfo ci) {
        if (!FZYSettings.BoatOptimization) return;

        AbstractBoat boat = (AbstractBoat) (Object) this;
        if (!(boat.level() instanceof ServerLevel level)) return;

        // 有乘客/正在被控制/在传送门冷却中，绝不跳过（修复下界传送门失效）
        if (!boat.getPassengers().isEmpty() || boat.isVehicle()) return;
        if (boat.getPortalCooldown() > 0) return;

        Vec3 mv = boat.getDeltaMovement();
        if (mv.lengthSqr() > 1.0E-4) return;

        long gameTime = level.getGameTime();

        if (fzyFrozen) {
            if (gameTime % 200 != 0) ci.cancel();
            return;
        }

        if (FZYSettings.BoatIdleSkipTick) {
            int interval = Math.max(1, FZYSettings.BoatIdleCheckInterval);
            if (gameTime % interval != 0) ci.cancel();
        }
    }
}
