package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.irisshaders.iris.pathways.HandRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HandRenderer.class)
public class HandRendererMixin
{
    @Inject(method = "isActive", at = @At("HEAD"), cancellable = true, remap = false)
    private void onIsActive(CallbackInfoReturnable<Boolean> info)
    {
        if (IrisUtils.isRenderingOffscreen())
        {
            info.setReturnValue(false);
        }
    }
}
