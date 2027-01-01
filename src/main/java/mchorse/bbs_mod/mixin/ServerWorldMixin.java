package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerLevel.class)
public class ServerWorldMixin
{
    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void bbs$recordSound(Player excluded, double x, double y, double z, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed, CallbackInfo info)
    {
        ServerLevel world = (ServerLevel) (Object) this;

        if (BBSMod.getActions().suppressCapturedSound(world))
        {
            info.cancel();
            return;
        }

        BBSMod.getActions().playedSound(world, x, y, z, sound.value(), category, volume, pitch, seed);
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void bbs$recordEntitySound(Player excluded, Entity entity, Holder<SoundEvent> sound, SoundSource category, float volume, float pitch, long seed, CallbackInfo info)
    {
        ServerLevel world = (ServerLevel) (Object) this;

        if (BBSMod.getActions().suppressCapturedSound(world))
        {
            info.cancel();
            return;
        }

        BBSMod.getActions().playedSound(world, entity.getX(), entity.getY(), entity.getZ(), sound.value(), category, volume, pitch, seed);
    }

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
