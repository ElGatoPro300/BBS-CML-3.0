package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.OffscreenTarget;

import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** Item forms drawn while a GUI item slot prepares belong in the item atlas, not the main target. */
@Mixin(GuiItemAtlas.class)
public abstract class GuiItemAtlasMixin
{
    @Shadow @Final private GpuTexture texture;
    @Shadow @Final private GpuTextureView textureView;
    @Shadow @Final private GpuTexture depthTexture;
    @Shadow @Final private GpuTextureView depthTextureView;

    @WrapOperation(method = "drawToSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private FeatureRenderDispatcher.PreparedFrame bbs$prepareIntoAtlas(FeatureRenderDispatcher dispatcher, SubmitNodeStorage storage, Operation<FeatureRenderDispatcher.PreparedFrame> original)
    {
        OffscreenTarget.push(new OffscreenTarget(this.texture, this.textureView, this.depthTexture, this.depthTextureView));

        try
        {
            return original.call(dispatcher, storage);
        }
        finally
        {
            OffscreenTarget.pop();
        }
    }
}
