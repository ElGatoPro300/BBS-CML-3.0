package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.blocks.BreakBlockActionClip;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerWorld.class)
public class ServerWorldMixin
{
    @Inject(method = "playSound(Lnet/minecraft/entity/player/PlayerEntity;DDDLnet/minecraft/registry/entry/RegistryEntry;Lnet/minecraft/sound/SoundCategory;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void bbs$recordSound(PlayerEntity excluded, double x, double y, double z, RegistryEntry<SoundEvent> sound, SoundCategory category, float volume, float pitch, long seed, CallbackInfo info)
    {
        ServerWorld world = (ServerWorld) (Object) this;

        if (BBSMod.getActions().suppressCapturedSound(world))
        {
            info.cancel();
            return;
        }

        BBSMod.getActions().playedSound(world, x, y, z, sound.value(), category, volume, pitch, seed);
    }

    @Inject(method = "playSoundFromEntity(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/entity/Entity;Lnet/minecraft/registry/entry/RegistryEntry;Lnet/minecraft/sound/SoundCategory;FFJ)V", at = @At("HEAD"), cancellable = true)
    private void bbs$recordEntitySound(PlayerEntity excluded, Entity entity, RegistryEntry<SoundEvent> sound, SoundCategory category, float volume, float pitch, long seed, CallbackInfo info)
    {
        ServerWorld world = (ServerWorld) (Object) this;

        if (BBSMod.getActions().suppressCapturedSound(world))
        {
            info.cancel();
            return;
        }

        BBSMod.getActions().playedSound(world, entity.getX(), entity.getY(), entity.getZ(), sound.value(), category, volume, pitch, seed);
    }

    @Inject(method = "spawnEntity", at = @At("HEAD"), cancellable = true)
    private void bbs$suppressCapturedSpawn(Entity entity, CallbackInfoReturnable<Boolean> info)
    {
        if (BBSMod.getActions().suppressCapturedSpawn(entity))
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "setBlockBreakingInfo", at = @At("HEAD"))
    public void onSetBlockBreakingInfo(int entityId, BlockPos pos, int progress, CallbackInfo info)
    {
        ServerWorld serverWorld = (ServerWorld) (Object) this;
        Entity entity = serverWorld.getEntityById(entityId);

        if (entity instanceof ServerPlayerEntity player)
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

    @Inject(method = "spawnEntity", at = @At("RETURN"))
    public void onSpawnEntity(Entity entity, CallbackInfoReturnable<Boolean> info)
    {
        if (info.getReturnValueZ())
        {
            BBSMod.getActions().spawnedEntity(entity);

            if (entity instanceof ProjectileEntity projectile)
            {
                BBSMod.getActions().launchedProjectile(projectile);
            }
        }
    }
}
