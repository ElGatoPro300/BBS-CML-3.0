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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.mojang.blaze3d.platform.Window;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;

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

    /** The draw is skipped when this returns {@code false}: nothing of it is inside the window. */
    @Inject(method = "tryEnableScissor", at = @At("HEAD"), cancellable = true)
    private void bbs$fractionalScissor(ScreenRectangle rect, RenderPass renderPass, CallbackInfoReturnable<Boolean> info)
    {
        if (this.bbs$hudColor != null || !UIScreenScale.isFractional())
        {
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        double scale = UIScreenScale.activeScale();
        int left = Math.max(0, (int) Math.floor(rect.left() * scale));
        int top = Math.max(0, (int) Math.floor(rect.top() * scale));
        int right = Math.min(window.getWidth(), (int) Math.ceil(rect.right() * scale));
        int bottom = Math.min(window.getHeight(), (int) Math.ceil(rect.bottom() * scale));

        if (right <= left || bottom <= top)
        {
            info.setReturnValue(false);

            return;
        }

        renderPass.enableScissor(left, window.getHeight() - bottom, right - left, bottom - top);
        info.setReturnValue(true);
    }

    @ModifyVariable(method = "addElementToMesh", at = @At("HEAD"), argsOnly = true)
    private GuiElementRenderState bbs$sharpGlyphElement(GuiElementRenderState state)
    {
        if (this.bbs$hudColor == null && UIScreenScale.isFractional() && BBSShaders.uiTextSharpGui != null && state instanceof GlyphRenderState glyph)
        {
            return UISharpText.wrap(glyph);
        }

        return state;
    }

    @ModifyArgs(method = "executeDrawRange", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;[Lcom/mojang/renderpearl/api/textures/GpuTextureView;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
    private void bbs$hudSurface(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(2, this.bbs$hudColor);
        }
    }
}
