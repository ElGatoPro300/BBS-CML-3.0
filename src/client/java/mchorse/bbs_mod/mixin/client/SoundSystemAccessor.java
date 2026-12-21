package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** The sounds that are playing now, which the sound system keeps in a private map. */
@Mixin(SoundEngine.class)
public interface SoundSystemAccessor
{
    @Accessor("instanceToChannel")
    Map<SoundInstance, ChannelAccess.ChannelHandle> bbs$getSources();
}
