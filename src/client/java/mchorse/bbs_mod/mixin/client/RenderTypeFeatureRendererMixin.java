package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.forms.FormUtilsClient;

import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;

import java.util.List;

/**
 * Routes vanilla feature geometry submitted by BBS forms through the BBS vertex provider.
 *
 * <p>Before 26.2 BBS handed its provider to the feature dispatcher as the buffer source, so
 * form recoloring, picking, custom textures, outlines and the bound BBS framebuffer applied to
 * vanilla models. 26.2 dispatchers stage into their own GPU buffers instead; while a BBS
 * dispatcher runs, vertices go to the provider and its batch draws them, as before.</p>
 */
@Mixin(RenderTypeFeatureRenderer.class)
public abstract class RenderTypeFeatureRendererMixin
{
    @Inject(method = "getVertexBuilder", at = @At("HEAD"), cancellable = true)
    private void bbs$routeToFormProvider(RenderType renderType, CallbackInfoReturnable<VertexConsumer> info)
    {
        if (FormRenderCommands.get().isRenderingFeatures())
        {
            MultiBufferSource target = FormRenderCommands.get().getTargetOverride();

            info.setReturnValue((target != null ? target : FormUtilsClient.getProvider()).getBuffer(renderType));
        }
    }

    @Inject(method = "executeGroup", at = @At("HEAD"), cancellable = true)
    private void bbs$skipStagedDraws(FeatureFrameContext context, OitStage stage, RenderPass pass, int index, List<?> submits, boolean translucent, CallbackInfo info)
    {
        /* Nothing was staged: the provider's batch draws the geometry instead. */
        if (FormRenderCommands.get().isRenderingFeatures())
        {
            info.cancel();
        }
    }
}
