package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.OffscreenTarget;

import net.minecraft.client.gui.render.GuiItemAtlas;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import java.util.Optional;
import java.util.OptionalDouble;

/** Item forms drawn while a GUI item slot prepares belong in the item atlas, not the main target. */
@Mixin(GuiItemAtlas.class)
public abstract class GuiItemAtlasMixin
{
    @Unique private static final Vector4f BBS_CLEAR_COLOR = new Vector4f(0F, 0F, 0F, 0F);

    @Shadow @Final private GpuTexture texture;
    @Shadow @Final private GpuTextureView textureView;
    @Shadow @Final private GpuTexture depthTexture;
    @Shadow @Final private GpuTextureView depthTextureView;
    @Shadow @Final private int textureSize;
    @Shadow @Final private int slotTextureSize;

    @Unique private RenderPass.RenderArea bbs$clearArea;
    @Unique private boolean bbs$preCleared;

    @Inject(method = "drawToSlot", at = @At("HEAD"))
    private void bbs$captureSlotClear(int slotX, int slotY, boolean clear, ItemStackRenderState state, CallbackInfo callback)
    {
        this.bbs$preCleared = false;

        if (clear)
        {
            int x = slotX * this.slotTextureSize;
            int yEnd = (slotY + 1) * this.slotTextureSize;

            this.bbs$clearArea = new RenderPass.RenderArea(x, this.textureSize - yEnd, this.slotTextureSize, this.slotTextureSize);
        }
        else
        {
            this.bbs$clearArea = null;
        }
    }

    @WrapOperation(method = "drawToSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
    private FeatureRenderDispatcher.PreparedFrame bbs$prepareIntoAtlas(FeatureRenderDispatcher dispatcher, SubmitNodeStorage storage, Operation<FeatureRenderDispatcher.PreparedFrame> original)
    {
        if (this.bbs$clearArea != null)
        {
            /* Clear the slot before BBS custom geometry draws during prepareFrame, so drawToSlot's own pass does not wipe it afterwards. */
            try (RenderPass clearPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                () -> "BBS GUI item atlas pre-clear",
                RenderPassLayouts.COLOR_DEPTH,
                this.textureView,
                Optional.of(BBS_CLEAR_COLOR),
                this.depthTextureView,
                OptionalDouble.of(DepthConvention.FARTHEST),
                this.bbs$clearArea))
            {
                this.bbs$preCleared = true;
            }
        }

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

    @ModifyArgs(method = "drawToSlot", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;Lcom/mojang/renderpearl/api/commands/RenderPass$RenderArea;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private void bbs$preservePreClearedSlot(Args args)
    {
        if (this.bbs$preCleared)
        {
            args.set(3, Optional.empty());
            args.set(5, OptionalDouble.empty());
        }
    }

    @Inject(method = "drawToSlot", at = @At("RETURN"))
    private void bbs$clearSlotState(int slotX, int slotY, boolean clear, ItemStackRenderState state, CallbackInfo callback)
    {
        this.bbs$clearArea = null;
        this.bbs$preCleared = false;
    }
}
