package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.ModelBlockBreakHint;
import mchorse.bbs_mod.film.capture.MobCaptureHooks;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public class ClientPlayerInteractionManagerMixin
{
    @Inject(method = "stopUsingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$keepFirstPersonReplayItemUse(PlayerEntity player, CallbackInfo info)
    {
        if (ItemUseRenderState.isDrivingLocalPlayerUse())
        {
            info.cancel();
        }
    }

    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void bbs$captureMobOnAttack(PlayerEntity player, Entity target, CallbackInfo info)
    {
        MobCaptureHooks.onEntityInteraction(target);
    }

    @Inject(method = "interactEntity", at = @At("HEAD"))
    private void bbs$captureMobOnInteract(PlayerEntity player, Entity entity, Hand hand, CallbackInfoReturnable<ActionResult> info)
    {
        MobCaptureHooks.onEntityInteraction(entity);
    }

    @Inject(method = "interactEntityAtLocation", at = @At("HEAD"))
    private void bbs$captureMobOnInteractAt(PlayerEntity player, Entity entity, EntityHitResult hitResult, Hand hand, CallbackInfoReturnable<ActionResult> info)
    {
        MobCaptureHooks.onEntityInteraction(entity);
    }

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelAttack(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelProgress(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "breakBlock", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    private boolean bbs$isLockedModelBlock(BlockPos pos)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (pos == null || client.world == null || client.player == null)
        {
            return false;
        }

        if (!(client.world.getBlockState(pos).getBlock() instanceof ModelBlock))
        {
            return false;
        }

        String id = AssetLockManager.modelBlockId(client.world, pos);

        if (AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, id))
        {
            return false;
        }

        ModelBlockBreakHint.showLocked();

        return true;
    }
}
