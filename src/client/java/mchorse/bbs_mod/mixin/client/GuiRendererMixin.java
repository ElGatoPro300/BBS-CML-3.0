package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.hud.HudGuiRenderer;

import net.minecraft.client.gui.render.GuiRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin implements HudGuiRenderer.Target
{
    @Unique private GpuTextureView bbs$hudColor;
    @Unique private float bbs$hudWidth;
    @Unique private float bbs$hudHeight;

    @Override
    public void bbs$setHudTarget(GpuTextureView color, float width, float height)
    {
        this.bbs$hudColor = color;
        this.bbs$hudWidth = width;
        this.bbs$hudHeight = height;
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At("HEAD"))
    private void bbs$submitPendingGuiCommands(GpuBufferSlice fog, CallbackInfo callback)
    {
        /* Multiple GUI passes can reuse all three buffers before the frame's swap submits their fences. */
        GL11.glFlush();
    }

    @ModifyArgs(method = "renderPreparedDraws", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/ProjectionMatrix2;set(FF)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private void bbs$hudProjection(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(0, this.bbs$hudWidth);
            args.set(1, this.bbs$hudHeight);
        }
    }

    @ModifyArgs(method = "render(Ljava/util/function/Supplier;Lnet/minecraft/client/gl/Framebuffer;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lcom/mojang/blaze3d/buffers/GpuBuffer;Lcom/mojang/blaze3d/vertex/VertexFormat$IndexType;II)V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalInt;Lcom/mojang/blaze3d/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/blaze3d/systems/RenderPass;"))
    private void bbs$hudSurface(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(1, this.bbs$hudColor);
            args.set(3, null);
        }
    }
}
