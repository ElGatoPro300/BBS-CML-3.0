package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.renderpearl.backend.api.GpuDeviceBackend;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;

@Mixin(FrontendGpuDevice.class)
public interface GpuDeviceAccessor
{
    @Accessor("backend")
    GpuDeviceBackend bbs$getBackend();
}
