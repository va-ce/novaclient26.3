package dev.novaclient.mixin;

import dev.novaclient.modules.FullbrightModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapRenderStateExtractorMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void nova$applyFullbright(LightmapRenderState renderState, float partialTicks, CallbackInfo ci) {
        if (FullbrightModule.isActive()) {
            renderState.brightness = FullbrightModule.brightness();
        } else if (FullbrightModule.consumeRestoreVanillaBrightness()) {
            renderState.brightness = Minecraft.getInstance().options.gamma().get().floatValue();
        }
    }
}
