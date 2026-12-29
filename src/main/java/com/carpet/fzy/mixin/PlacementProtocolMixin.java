package com.carpet.fzy.mixin;

import com.carpet.fzy.FZYSettings;
import com.carpet.fzy.projection.PlacementProtocol;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlacementProtocolMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void fzy$throttlePlacement(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (FZYSettings.ProjectionPlacementProtocol && !PlacementProtocol.tryConsume(player)) {
            ci.cancel();
        }
    }
}
