package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.FormRenderCommands;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.textures.FilterMode;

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
            texture.setFilter(FilterMode.NEAREST);
            framebuffer.deleteTextures();
            framebuffer.attach(texture);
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
            GlState._disableScissorTest();
            framebuffer.applyClear();
            BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, width, height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
            GlState._enableBlend();
            GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);
            GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);
            scope.bindSurface(framebuffer);
            FormRenderCommands.get().getHudGui().render(framebuffer, width, height, local -> painter.accept(local.getContext()));
            scope.restoreTarget();
            layout.overlay.texture = link;
            layout.overlay.premultipliedTexture = true;
            UIImageRenderer.renderImage(stack, batcher, layout.overlay);
            batcher.flush();
        }
    }
}
