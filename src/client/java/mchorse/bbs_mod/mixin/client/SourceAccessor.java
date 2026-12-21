package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.sound.Source;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The OpenAL source of a sound that is playing, to set where in its file it is. */
@Mixin(Source.class)
public interface SourceAccessor
{
    @Accessor("pointer")
    int bbs$getPointer();
}
