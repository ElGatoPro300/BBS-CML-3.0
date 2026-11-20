package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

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

    public static void render(PoseStack stack, Batcher2D batcher, Link link, HudLayout layout, Consumer<GuiGraphicsExtractor> painter)
    {
        render(stack, batcher, link, layout, layout.nativeWidth, layout.nativeHeight, painter);
    }

    public static void render(PoseStack stack, Batcher2D batcher, Link link, HudLayout layout, int width, int height, Consumer<GuiGraphicsExtractor> painter)
    {
        BBSRendering.renderOffscreen(() -> renderSurface(stack, batcher, link, layout, width, height, painter));
    }

    private static void renderSurface(PoseStack stack, Batcher2D batcher, Link link, HudLayout layout, int width, int height, Consumer<GuiGraphicsExtractor> painter)
    {
        batcher.flush();
        try (HudRenderScope scope = new HudRenderScope(stack))
        {
            Framebuffer framebuffer = surface(link);
            if (framebuffer.getMainTexture().width != width * HudDrawContext.SCALE || framebuffer.getMainTexture().height != height * HudDrawContext.SCALE)
            {
                framebuffer.resize(width * HudDrawContext.SCALE, height * HudDrawContext.SCALE);
            }
            GlStateManager._disableScissorTest();
            GlStateManager._depthMask(true);
            BBSRendering.colorMask(true, true, true, true);
            GL11.glClearColor(0F, 0F, 0F, 0F);
            framebuffer.applyClear();
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, width, height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
            GlStateManager._enableBlend(0);
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            scope.bindSurface(framebuffer);
            FormRenderCommands.get().getHudGui().render(framebuffer,
                layout.nativeWidth, layout.nativeHeight, local -> painter.accept(local.getContext()));
            scope.restoreTarget();
            layout.overlay.texture = link;
            layout.overlay.premultipliedTexture = true;
            UIImageRenderer.renderImage(stack, batcher, layout.overlay);
            batcher.flush();
        }
    }
}
