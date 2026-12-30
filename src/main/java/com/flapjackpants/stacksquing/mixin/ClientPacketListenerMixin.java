package com.flapjackpants.stacksquing.mixin;

import com.flapjackpants.stacksquing.client.storage.StorageTracker;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A menu opens empty; its contents are only known once this packet arrives. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void stacksquing$onContents(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        StorageTracker.onContents(packet.containerId());
    }
}
