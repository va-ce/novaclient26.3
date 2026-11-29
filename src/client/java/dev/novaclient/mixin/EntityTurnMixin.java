package dev.novaclient.mixin;

import dev.novaclient.modules.FreecamModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Routes mouse-look from the real player entity to Nova's detached local camera while active. */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
    @Inject(method = "turn(DD)V", at = @At("HEAD"), cancellable = true)
    private void nova$redirectMouseLook(double xDelta, double yDelta, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player
                && FreecamModule.redirectMouseTurn(xDelta, yDelta)) {
            ci.cancel();
        }
    }
}
