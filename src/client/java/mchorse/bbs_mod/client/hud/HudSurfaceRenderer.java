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

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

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
        try (HudRenderScope scope = new HudRenderScope(stack))
        {
            Framebuffer framebuffer = surface(link);
            if (framebuffer.getMainTexture().width != width * HudDrawContext.SCALE || framebuffer.getMainTexture().height != height * HudDrawContext.SCALE)
            {
                framebuffer.resize(width * HudDrawContext.SCALE, height * HudDrawContext.SCALE);
            }
            RenderSystem.disableScissor();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.clearColor(0F, 0F, 0F, 0F);
            framebuffer.applyClear();
            RenderSystem.setProjectionMatrix(new Matrix4f().ortho(0F, width, height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            DrawContext context = new HudDrawContext(width, height);
            scope.bindSurface(framebuffer);
            painter.accept(context);
            context.draw();
            scope.restoreTarget();
            layout.overlay.texture = link;
            layout.overlay.premultipliedTexture = true;
            UIImageRenderer.renderImage(stack, batcher, layout.overlay);
            batcher.flush();
        }
    }
}
