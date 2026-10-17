package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.sound.SoundEngine;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SoundEngine.class)
public interface SoundEngineDeviceInvoker
{
    @Invoker("openDeviceOrFallback")
    static long bbs$openDevice(String name)
    {
        throw new UnsupportedOperationException();
    }
}
