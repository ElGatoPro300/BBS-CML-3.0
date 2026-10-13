package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.audio.Library;

@Mixin(Library.class)
public interface SoundEngineDeviceInvoker
{
    @Invoker("openDeviceOrFallback")
    static long bbs$openDevice(String name, String fallbackName)
    {
        throw new UnsupportedOperationException();
    }
}
