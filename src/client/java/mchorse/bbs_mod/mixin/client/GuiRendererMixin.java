package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.graphics.GlState;

import net.minecraft.client.gui.render.GuiRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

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
        if (GlState.isOpenGl())
        {
            GL11.glFlush();
        }
    }

    @ModifyArgs(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Projection;setupOrtho(FFFFZ)V"))
    private void bbs$hudProjection(Args args)
    {
        if (this.bbs$hudColor != null)
        {
            args.set(2, this.bbs$hudWidth);
            args.set(3, this.bbs$hudHeight);
        }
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
