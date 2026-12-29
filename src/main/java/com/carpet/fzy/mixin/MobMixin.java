package com.carpet.fzy.mixin;

import com.carpet.fzy.access.FZYFakePeaceAccess;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Mob.class)
public abstract class MobMixin implements FZYFakePeaceAccess {
    @Unique
    private boolean fzyFakePeaceSkipped = false;

    @Override
    public boolean fzyIsFakePeaceSkipped() {
        return fzyFakePeaceSkipped;
    }

    @Override
    public void fzySetFakePeaceSkipped(boolean skipped) {
        this.fzyFakePeaceSkipped = skipped;
    }
}
