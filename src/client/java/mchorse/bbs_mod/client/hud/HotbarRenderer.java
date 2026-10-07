package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarLayout;
import mchorse.bbs_mod.camera.clips.hud.HotbarMotion;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.Renderbuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.UIImageRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.clips.ClipContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.List;

/** Composes a vanilla HUD surface through the existing image overlay pipeline. */
public final class HotbarRenderer
{
    private HotbarRenderer()
    {}

    public static void render(MatrixStack stack, Batcher2D batcher, List<HotbarClip.Frame> frames, Film film)
    {
        for (HotbarClip.Frame frame : frames)
        {
            renderFrame(stack, batcher, frame, film);
        }
    }

    public static Film resolveFilm(ClipContext context)
    {
        return context.clips != null && context.clips.getParent() instanceof Film film ? film : null;
    }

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

    public static void renderFrame(MatrixStack stack, Batcher2D batcher, HotbarClip.Frame frame, Film film)
    {
        BBSRendering.renderOffscreen(() -> renderSurface(stack, batcher, frame, film));
    }

    private static void renderSurface(MatrixStack stack, Batcher2D batcher, HotbarClip.Frame frame, Film film)
    {
        batcher.flush();
        try (HotbarRenderScope scope = new HotbarRenderScope())
        {
            Link link = Link.bbs("hotbar_surface");
            Framebuffer framebuffer = surface(link);
            if (framebuffer.getMainTexture().width != HotbarLayout.WIDTH * 2 || framebuffer.getMainTexture().height != HotbarLayout.HEIGHT * 2)
            {
                framebuffer.resize(HotbarLayout.WIDTH * 2, HotbarLayout.HEIGHT * 2);
            }
            RenderSystem.disableScissor();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.clearColor(0F, 0F, 0F, 0F);
            framebuffer.applyClear();
            RenderSystem.setProjectionMatrix(new Matrix4f().ortho(0F, HotbarLayout.WIDTH, HotbarLayout.HEIGHT, 0F, -1000F, 1000F), VertexSorter.BY_Z);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            DrawContext context = new DrawContext(MinecraftClient.getInstance(), MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers());
            HotbarAnimationSampler animation = new HotbarAnimationSampler(frame, film);
            HotbarMotion motion = animation.motion();
            new HotbarPainter(context, animation.state(), frame.filmTick(), motion).draw();
            context.draw();
            scope.restoreTarget();
            frame.clip().getOverlay().texture = link;
            UIImageRenderer.renderImage(stack, batcher, frame.clip().getOverlay());
            batcher.flush();
        }
    }
}
