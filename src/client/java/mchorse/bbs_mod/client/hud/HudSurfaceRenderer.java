package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.function.Consumer;

/** Composes a vanilla HUD surface through the existing image overlay pipeline. */
public final class HudSurfaceRenderer
{
    private HudSurfaceRenderer()
    {}

    private static Framebuffer surface(Link link)
    {
        return BBSModClient.getFramebuffers().getFramebuffer(link, framebuffer ->
        {
            Texture texture = BBSModClient.getTextures().createTexture(link);
            texture.setFilter(GL11.GL_NEAREST);
            framebuffer.deleteTextures();
            framebuffer.attach(texture, GL30.GL_COLOR_ATTACHMENT0);
            framebuffer.attach(new Renderbuffer());
            framebuffer.unbind();
        });
    }

    public static void render(MatrixStack stack, Batcher2D batcher, Link link, HudLayout layout, Consumer<DrawContext> painter)
    {
        render(stack, batcher, link, layout, layout.nativeWidth, layout.nativeHeight, painter);
    }

    public static void render(MatrixStack stack, Batcher2D batcher, Link link, HudLayout layout, int width, int height, Consumer<DrawContext> painter)
    {
        BBSRendering.renderOffscreen(() -> renderSurface(stack, batcher, link, layout, width, height, painter));
    }

    private static void renderSurface(MatrixStack stack, Batcher2D batcher, Link link, HudLayout layout, int width, int height, Consumer<DrawContext> painter)
    {
        batcher.flush();
        try (HudRenderScope scope = new HudRenderScope())
        {
            Framebuffer framebuffer = surface(link);
            if (framebuffer.getMainTexture().width != width * 2 || framebuffer.getMainTexture().height != height * 2)
            {
                framebuffer.resize(width * 2, height * 2);
            }
            RenderSystem.disableScissor();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.clearColor(0F, 0F, 0F, 0F);
            framebuffer.applyClear();
            RenderSystem.setProjectionMatrix(new Matrix4f().ortho(0F, width, height, 0F, -1000F, 1000F), VertexSorter.BY_Z);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            DrawContext context = new DrawContext(MinecraftClient.getInstance(), MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers());
            painter.accept(context);
            context.draw();
            scope.restoreTarget();
            layout.overlay.texture = link;
            UIImageRenderer.renderImage(stack, batcher, layout.overlay);
            batcher.flush();
        }
    }
}
