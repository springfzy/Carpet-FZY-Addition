package com.carpet.fzy.mixin;

import com.carpet.fzy.warehouse.WarehouseContainerRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntity.class)
public abstract class WarehouseBlockEntityMixin {
    @Inject(method = "getUpdatePacket", at = @At("HEAD"), cancellable = true)
    private void fzy$skipWarehouseUpdatePacket(CallbackInfoReturnable<Packet<ClientGamePacketListener>> cir) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (WarehouseContainerRegistry.isWarehouseContainer(self.getBlockPos())) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "getUpdateTag", at = @At("HEAD"), cancellable = true)
    private void fzy$skipWarehouseUpdateTag(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> cir) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (WarehouseContainerRegistry.isWarehouseContainer(self.getBlockPos())) {
            cir.setReturnValue(new CompoundTag());
        }
    }
}
