package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.framework.elements.utils.UISharpText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GlyphGuiElementRenderState;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.util.Window;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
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

            return;
        }

        if (UIScreenScale.isFractional())
        {
            Window window = MinecraftClient.getInstance().getWindow();
            float scale = (float) UIScreenScale.activeScale();

            args.set(0, window.getFramebufferWidth() / scale);
            args.set(1, window.getFramebufferHeight() / scale);
        }
    }

    @Inject(method = "enableScissor", at = @At("HEAD"), cancellable = true)
    private void bbs$fractionalScissor(ScreenRect rect, RenderPass renderPass, CallbackInfo ci)
    {
        if (this.bbs$hudColor != null || !UIScreenScale.isFractional())
        {
            return;
        }

        Window window = MinecraftClient.getInstance().getWindow();
        double scale = UIScreenScale.activeScale();
        int fbHeight = window.getFramebufferHeight();
        int x = (int) Math.floor(rect.getLeft() * scale);
        int y = (int) Math.floor(fbHeight - rect.getBottom() * scale);
        int width = (int) Math.ceil(rect.width() * scale);
        int height = (int) Math.ceil(rect.height() * scale);

        renderPass.enableScissor(Math.max(0, x), Math.max(0, y), Math.max(0, width), Math.max(0, height));
        ci.cancel();
    }

    @ModifyVariable(method = "prepareSimpleElement", at = @At("HEAD"), argsOnly = true)
    private SimpleGuiElementRenderState bbs$sharpGlyphElement(SimpleGuiElementRenderState state)
    {
        if (this.bbs$hudColor == null && UIScreenScale.isFractional() && BBSShaders.uiTextSharpPipeline != null && state instanceof GlyphGuiElementRenderState glyph)
        {
            return UISharpText.wrap(glyph);
        }

        return state;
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
