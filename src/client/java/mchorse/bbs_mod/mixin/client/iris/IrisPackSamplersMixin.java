package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisExternalResources;

import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.pipeline.transform.ShaderResourceLayout;
import net.irisshaders.iris.samplers.PackSamplers;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import java.util.List;
import java.util.Map;

@Mixin(PackSamplers.class)
public abstract class IrisPackSamplersMixin
{
    @Inject(method = "getBufferBindings", at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$skipExternalStorageBuffers(ShaderResourceLayout layout, CallbackInfoReturnable<Map<String, List<GpuBufferSlice>>> info)
    {
        if (GraphicsBackend.isOpenGL())
        {
            info.setReturnValue(IrisExternalResources.getKnownBufferBindings((PackSamplers) (Object) this, layout));
        }
    }
}
