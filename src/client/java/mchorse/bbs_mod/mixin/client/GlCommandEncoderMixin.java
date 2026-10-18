package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.FormUtilsClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.renderpearl.backend.opengl.GlCommandEncoder;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

/** Applies scoped form culling after the command encoder has installed its pipeline. */
@Mixin(GlCommandEncoder.class)
public class GlCommandEncoderMixin
{
    @Inject(method = "setupDraw", at = @At("TAIL"))
    private void bbs$applyDoubleSidedForm(CallbackInfo info)
    {
        if (FormUtilsClient.getProvider().isDrawingDoubleSided())
        {
            GlStateManager._disableCull();
        }
    }
}
