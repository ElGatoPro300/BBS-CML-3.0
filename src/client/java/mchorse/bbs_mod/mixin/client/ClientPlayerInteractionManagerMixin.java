package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.blocks.ModelBlock;
import mchorse.bbs_mod.client.ItemUseRenderState;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.ModelBlockBreakHint;
import mchorse.bbs_mod.film.capture.MobCaptureHooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class ClientPlayerInteractionManagerMixin
{
    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$keepFirstPersonReplayItemUse(Player player, CallbackInfo info)
    {
        if (ItemUseRenderState.isDrivingLocalPlayerUse())
        {
            info.cancel();
        }
    }

    @Inject(method = "attack", at = @At("HEAD"))
    private void bbs$captureMobOnAttack(Player player, Entity target, CallbackInfo info)
    {
        MobCaptureHooks.onEntityInteraction(target);
    }

    @Inject(method = "interact", at = @At("HEAD"))
    private void bbs$captureMobOnInteract(Player player, Entity entity, InteractionHand hand, CallbackInfoReturnable<InteractionResult> info)
    {
        MobCaptureHooks.onEntityInteraction(entity);
    }

    @Inject(method = "interactAt", at = @At("HEAD"))
    private void bbs$captureMobOnInteractAt(Player player, Entity entity, EntityHitResult hitResult, InteractionHand hand, CallbackInfoReturnable<InteractionResult> info)
    {
        MobCaptureHooks.onEntityInteraction(entity);
    }

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelAttack(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelProgress(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"), cancellable = true)
    private void bbs$blockLockedModelBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir)
    {
        if (this.bbs$isLockedModelBlock(pos))
        {
            cir.setReturnValue(false);
        }
    }

    private boolean bbs$isLockedModelBlock(BlockPos pos)
    {
        Minecraft client = Minecraft.getInstance();

        if (pos == null || client.level == null || client.player == null)
        {
            return false;
        }

        if (!(client.level.getBlockState(pos).getBlock() instanceof ModelBlock))
        {
            return false;
        }

        String id = AssetLockManager.modelBlockId(client.level, pos);

        if (AssetLockClient.canEdit(AssetLockType.MODEL_BLOCK, id))
        {
            return false;
        }

        ModelBlockBreakHint.showLocked();

        return true;
    }
}
