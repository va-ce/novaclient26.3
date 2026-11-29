package dev.novaclient.mixin;

import dev.novaclient.modules.BaseScoutModule;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleBlockEvent", at = @At("HEAD"))
    private void nova$captureBlockEvent(ClientboundBlockEventPacket packet, CallbackInfo ci) {
        BaseScoutModule.captureBlockEvent(packet.getPos(), packet.getBlock(),
                packet.getB0(), packet.getB1());
    }
}
