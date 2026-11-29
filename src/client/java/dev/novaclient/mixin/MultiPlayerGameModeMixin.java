package dev.novaclient.mixin;

import dev.novaclient.modules.BaseScoutModule;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.InteractionResult;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Unique private BlockPos nova$pendingPlacementPos;
    @Unique private BlockState nova$previousPlacementState;
    @Unique private boolean nova$wasBlockPlacementAttempt;

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void nova$beforeUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                      CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos clicked = hit.getBlockPos().immutable();
        BlockPos adjacent = clicked.relative(hit.getDirection()).immutable();
        BlockState clickedState = player.level().getBlockState(clicked);
        // Vanilla uses the clicked position if it is replaceable; otherwise it targets the
        // neighbouring position. Mirror that choice so own placements are suppressed reliably.
        BlockPos target = clickedState.canBeReplaced() ? clicked : adjacent;
        nova$pendingPlacementPos = target;
        nova$previousPlacementState = player.level().getBlockState(target);
        nova$wasBlockPlacementAttempt = player.getItemInHand(hand).getItem() instanceof BlockItem
                && nova$previousPlacementState.canBeReplaced();
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void nova$afterUseItemOn(LocalPlayer player, InteractionHand hand, BlockHitResult hit,
                                     CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos target = nova$pendingPlacementPos;
        boolean wasBlockPlacementAttempt = nova$wasBlockPlacementAttempt;
        nova$pendingPlacementPos = null;
        nova$previousPlacementState = null;
        nova$wasBlockPlacementAttempt = false;
        // In 26.3 only Success.wasItemInteraction() marks a successful item use. This avoids
        // mistaking a chest opening or other block interaction for a block placement.
        // Record the predicted target immediately, before the later server correction/update.
        if (target != null && wasBlockPlacementAttempt
                && cir.getReturnValue() instanceof InteractionResult.Success success
                && success.wasItemInteraction()) {
            BaseScoutModule.recordLocalPlace(target);
        }
    }

    @Inject(method = "dropItem", at = @At("HEAD"))
    private void nova$beforeDropItem(LocalPlayer player, boolean all, CallbackInfo ci) {
        BaseScoutModule.recordLocalDrop(player.getX(), player.getY(), player.getZ());
    }
}
