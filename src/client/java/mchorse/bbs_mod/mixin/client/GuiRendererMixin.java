package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.ui.framework.UIScreenScale;
import mchorse.bbs_mod.ui.framework.elements.utils.UISharpText;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.mojang.blaze3d.platform.Window;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;

@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin implements HudGuiRenderer.Target
{
    @Unique private GpuTextureView bbs$hudColor;
    @Unique private float bbs$hudWidth;
    @Unique private float bbs$hudHeight;
    @Unique private boolean bbs$preserveOversizedItems;

    @Override
    public void bbs$setHudTarget(GpuTextureView color, float width, float height)
    {
        this.bbs$hudColor = color;
        this.bbs$hudWidth = width;
        this.bbs$hudHeight = height;
    }

    @Override
    public void bbs$renderPreservingOversizedItems()
    {
        boolean previous = this.bbs$preserveOversizedItems;

        this.bbs$preserveOversizedItems = true;

        try
        {
            ((GuiRenderer) (Object) this).render();
        }
        finally
        {
            this.bbs$preserveOversizedItems = previous;
        }
    }

    @Inject(method = "clearUnusedOversizedItemRenderers", at = @At("HEAD"), cancellable = true)
    private void bbs$keepOversizedItemsDuringSecondaryFlush(CallbackInfo callback)
    {
        if (this.bbs$preserveOversizedItems)
        {
            callback.cancel();
        }
    }

    @Inject(method = "render()V", at = @At("HEAD"))
    private void bbs$submitPendingGuiCommands(CallbackInfo callback)
    {
        /* Multiple GUI passes can reuse all three buffers before the frame's swap submits their fences. */
        GL11.glFlush();
    }

    @ModifyArgs(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Projection;setupOrtho(FFFFZ)V"))
    private void bbs$hudProjection(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(2, this.bbs$hudWidth);
            args.set(3, this.bbs$hudHeight);

            return;
        }

        if (UIScreenScale.isFractional())
        {
            Window window = Minecraft.getInstance().getWindow();
            float scale = (float) UIScreenScale.activeScale();

            args.set(2, window.getWidth() / scale);
            args.set(3, window.getHeight() / scale);
        }
    }

    @Inject(method = "enableScissor", at = @At("HEAD"), cancellable = true)
    private void bbs$fractionalScissor(ScreenRectangle rect, RenderPass renderPass, CallbackInfo ci)
    {
        if (this.bbs$hudColor != null || !UIScreenScale.isFractional())
        {
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        double scale = UIScreenScale.activeScale();
        int fbHeight = window.getHeight();
        int x = (int) Math.floor(rect.left() * scale);
        int y = (int) Math.floor(fbHeight - rect.bottom() * scale);
        int width = (int) Math.ceil(rect.width() * scale);
        int height = (int) Math.ceil(rect.height() * scale);

        renderPass.enableScissor(Math.max(0, x), Math.max(0, y), Math.max(0, width), Math.max(0, height));
        ci.cancel();
    }

    @ModifyVariable(method = "addElementToMesh", at = @At("HEAD"), argsOnly = true)
    private GuiElementRenderState bbs$sharpGlyphElement(GuiElementRenderState state)
    {
        if (this.bbs$hudColor == null && UIScreenScale.isFractional() && BBSShaders.uiTextSharpPipeline != null && state instanceof GlyphRenderState glyph)
        {
            return UISharpText.wrap(glyph);
        }

        return state;
    }

    @ModifyArgs(method = "executeDrawRange", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private void bbs$hudSurface(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(1, this.bbs$hudColor);
            args.set(3, null);
        }
    }
}
