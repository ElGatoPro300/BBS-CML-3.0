package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.OffscreenTarget;

import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** BBS forms drawn while a GUI picture prepares belong in its texture, not the main target. */
@Mixin(PictureInPictureRenderer.class)
public abstract class PictureInPictureRendererMixin
{
    @Shadow private GpuTexture texture;
    @Shadow private GpuTextureView textureView;
    @Shadow private GpuTexture depthTexture;
    @Shadow private GpuTextureView depthTextureView;

    /* Player morphs draw while the picture submits its contents */
    @WrapOperation(method = "prepare", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/pip/PictureInPictureRenderer;renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/PictureInPictureRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V"))
    private void bbs$submitIntoTexture(PictureInPictureRenderer<?> renderer, PictureInPictureRenderState state, PoseStack stack, SubmitNodeCollector collector, Operation<Void> original)
    {
        OffscreenTarget.push(this.bbs$target());

        try
        {
            original.call(renderer, state, stack, collector);
        }
        finally
        {
            OffscreenTarget.pop();
        }
    }

    /* Item forms draw while the picture prepares its frame */
    @WrapOperation(method = "prepare", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private FeatureRenderDispatcher.PreparedFrame bbs$prepareIntoTexture(FeatureRenderDispatcher dispatcher, SubmitNodeStorage storage, Operation<FeatureRenderDispatcher.PreparedFrame> original)
    {
        OffscreenTarget.push(this.bbs$target());

        try
        {
            return original.call(dispatcher, storage);
        }
        finally
        {
            OffscreenTarget.pop();
        }
    }

    @Unique
    private OffscreenTarget bbs$target()
    {
        return new OffscreenTarget(this.texture, this.textureView, this.depthTexture, this.depthTextureView);
    }
}
