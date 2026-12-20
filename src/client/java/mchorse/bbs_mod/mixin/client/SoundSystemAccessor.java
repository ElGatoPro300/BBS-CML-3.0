package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.sound.Channel;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** The sounds that are playing now, which the sound system keeps in a private map. */
@Mixin(SoundSystem.class)
public interface SoundSystemAccessor
{
    @Accessor("sources")
    Map<SoundInstance, Channel.SourceManager> bbs$getSources();
}
