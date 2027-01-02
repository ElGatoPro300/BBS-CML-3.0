package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisExternalResources;

import net.irisshaders.iris.pipeline.transform.PatchedShader;
import net.irisshaders.iris.pipeline.transform.vulkan.VulkanShaderPatcher;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VulkanShaderPatcher.class)
public abstract class IrisVulkanShaderPatcherMixin
{
    @Inject(method = "discover", at = @At("RETURN"), cancellable = true, remap = false)
    private static void bbs$filterExternalResources(CallbackInfoReturnable<PatchedShader> info)
    {
        PatchedShader filtered = IrisExternalResources.filterDiscovered(info.getReturnValue());

        if (filtered != info.getReturnValue())
        {
            info.setReturnValue(filtered);
        }
    }
}
