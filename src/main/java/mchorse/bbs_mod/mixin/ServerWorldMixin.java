package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public class ServerWorldMixin
{
    @Inject(method = "addFreshEntity", at = @At("HEAD"), cancellable = true)
    private void bbs$suppressCapturedSpawn(Entity entity, CallbackInfoReturnable<Boolean> info)
    {
        if (BBSMod.getActions().suppressCapturedSpawn(entity))
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "destroyBlockProgress", at = @At("HEAD"))
    public void onSetBlockBreakingInfo(int entityId, BlockPos pos, int progress, CallbackInfo info)
    {
        ServerLevel serverWorld = (ServerLevel) (Object) this;
        Entity entity = serverWorld.getEntity(entityId);

        if (entity instanceof ServerPlayer player)
        {
            BBSMod.getActions().addAction(player, () ->
            {
                BreakBlockActionClip clip = new BreakBlockActionClip();

                clip.x.set(pos.getX());
                clip.y.set(pos.getY());
                clip.z.set(pos.getZ());
                clip.progress.set(progress);

                return clip;
            });
        }
    }

    @Inject(method = "addFreshEntity", at = @At("RETURN"))
    public void onSpawnEntity(Entity entity, CallbackInfoReturnable<Boolean> info)
    {
        if (info.getReturnValueZ())
        {
            BBSMod.getActions().spawnedEntity(entity);

            if (entity instanceof Projectile projectile)
            {
                BBSMod.getActions().launchedProjectile(projectile);
            }
        }
    }
}
