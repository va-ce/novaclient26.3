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
    @Inject(method = "play", at = @At("HEAD"))
    private void nova$captureSoundBeforeAudioFiltering(SoundInstance sound,
                                                       CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        // This runs before SoundEngine volume/attenuation/start decisions. It still only
        // sees sounds delivered to this client or produced locally by vanilla.
        BaseScoutModule.captureSound(sound);
    }
}
