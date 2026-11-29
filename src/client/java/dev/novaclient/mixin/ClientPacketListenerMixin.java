package dev.novaclient.mixin;

import dev.novaclient.modules.BaseScoutModule;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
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

    @Inject(method = "handleBlockUpdate", at = @At("HEAD"))
    private void nova$captureBlockUpdate(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        BaseScoutModule.captureBlockUpdate(packet.getPos(), packet.getBlockState());
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("HEAD"))
    private void nova$captureSectionBlockUpdates(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        // Multi-block updates (often used for piston/redstone activity) are observed before
        // the client mutates its chunk. This is still only information sent by the server.
        packet.runUpdates(BaseScoutModule::captureBlockUpdate);
    }
}
