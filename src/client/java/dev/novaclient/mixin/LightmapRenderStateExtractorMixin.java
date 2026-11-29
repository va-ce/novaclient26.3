package dev.novaclient.mixin;

import dev.novaclient.modules.FullbrightModule;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapRenderStateExtractorMixin {
    private static final Vector3f NOVA$WHITE_NIGHT_VISION = new Vector3f(1.0F, 1.0F, 1.0F);

    @Inject(method = "extract", at = @At("RETURN"))
    private void nova$applyNightVisionFullbright(LightmapRenderState renderState,
                                                  float partialTicks,
                                                  CallbackInfo ci) {
        if (!FullbrightModule.isActive()) {
            return;
        }

        // 26.3's lightmap shader has a native NightVisionFactor/NightVisionColor path.
        // Setting these is materially different from raising the gamma/brightness slider.
        renderState.nightVisionEffectIntensity = FullbrightModule.intensity();
        renderState.nightVisionColor = NOVA$WHITE_NIGHT_VISION;
        renderState.needsUpdate = true;
    }
}
