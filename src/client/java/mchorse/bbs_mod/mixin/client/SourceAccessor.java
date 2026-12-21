package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.audio.Channel;

/** The OpenAL source of a sound that is playing, to set where in its file it is. */
@Mixin(Channel.class)
public interface SourceAccessor
{
    @Accessor("source")
    int bbs$getPointer();
}
