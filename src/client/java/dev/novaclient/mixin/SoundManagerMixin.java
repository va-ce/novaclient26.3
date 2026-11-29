package dev.novaclient.mixin;

import dev.novaclient.modules.BaseScoutModule;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @Inject(method = "play", at = @At("RETURN"))
    private void nova$capturePlayedLocalSound(SoundInstance sound,
                                              CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (cir.getReturnValue() != null
                && cir.getReturnValue() != SoundEngine.PlayResult.NOT_STARTED) {
            BaseScoutModule.captureSound(sound);
        }
    }
}
