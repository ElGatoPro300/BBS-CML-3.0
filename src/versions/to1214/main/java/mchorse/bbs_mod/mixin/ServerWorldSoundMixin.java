package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The sounds the server plays. What they leave out is a player until 1.21.4, and any entity after it. */
@Mixin(ServerLevel.class)
public class ServerWorldSoundMixin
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
}
