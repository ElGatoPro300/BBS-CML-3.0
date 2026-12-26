package mchorse.bbs_mod.forms.renderers.motionlines;

import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.strip.RenderStrip;
import mchorse.bbs_mod.forms.renderers.strip.StripDraw;
import mchorse.bbs_mod.modifiers.motionlines.MotionLine;
import mchorse.bbs_mod.modifiers.motionlines.MotionLines;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesSettings;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.List;

/** Draws the lines behind a form once it is drawn: each one is a strip turned to the camera, along the points that were worked out. */
public final class MotionLinesRenderer
{
    private MotionLinesRenderer()
    {}

    /**
     * @param lines {@code null} for none
     * @param root  from the space of the root of the form, where the lines are, to the one of the stack
     */
    public static void render(FormRenderer<?> renderer, FormRenderingContext context, MotionLines lines, Matrix4f root)
    {
        if (lines == null || lines.groups().isEmpty())
        {
            return;
        }

        Eye eye = Eye.now();

        for (MotionLines.Group group : lines.groups())
        {
            MotionLinesSettings settings = group.entry().settings();
            int average = settings.textured() ? renderer.averageColor() : -1;
            int start = average < 0 ? settings.startColor() : StripDraw.tinted(settings.startColor(), 1F, Colors.opaque(average));
            int end = average < 0 ? settings.endColor() : StripDraw.tinted(settings.endColor(), 1F, Colors.opaque(average));

            draw(strip(settings, group.lines(), root, eye, start, end, context.color, settings.luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : context.light));
        }
    }

    private static RenderStrip strip(MotionLinesSettings settings, List<MotionLine> lines, Matrix4f root, Eye eye, int start, int end, int tint, int light)
    {
        RenderStrip strip = new RenderStrip();
        Vector3f point = new Vector3f();
        Vector3f before = new Vector3f();
        Vector3f after = new Vector3f();
        Vector3f view = new Vector3f();

        for (MotionLine line : lines)
        {
            strip.cut();

            for (int i = 0; i < line.size(); i++)
            {
                float along = line.along()[i];
                int color = StripDraw.tinted(Colors.interpolate(start, end, along), line.opacity(), tint);

                root.transformPosition(line.point(i, point));
                root.transformPosition(line.point(Math.max(0, i - 1), before));
                root.transformPosition(line.point(Math.min(line.size() - 1, i + 1), after));

                StripDraw.facing(strip, point, after.sub(before), eye.to(point, view), settings.width() * (1F - settings.taper() * along), along, 1F, color, light);
            }
        }

        return strip;
    }

    private static void draw(RenderStrip strip)
    {
        StripDraw.asEntity(() ->
        {
            boolean depth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

            /* The far end is not seen, and would hide what is drawn behind it later */
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, StripDraw.white());
            RenderSystem.setShader(GameRenderer::getRenderTypeEntityTranslucentProgram);
            StripDraw.emit(strip, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, null, Color.white(), -1, true);
            RenderSystem.depthMask(depth);
        });
    }

    /**
     * Who looks at the draw in course, in the space of the stack.
     *
     * @param place where it is, or {@code null} when everything is seen from the same side (the interface)
     * @param side  the way it looks then
     */
    private record Eye(Vector3f place, Vector3f side)
    {
        private static Eye now()
        {
            Matrix4f back = new Matrix4f(RenderSystem.getModelViewMatrix()).invert();
            /* The depth of a point does not change its size on the screen */
            boolean flat = RenderSystem.getProjectionMatrix().m23() == 0F;

            return new Eye(flat ? null : back.transformPosition(new Vector3f()), back.transformDirection(new Vector3f(0F, 0F, -1F)));
        }

        private Vector3f to(Vector3f point, Vector3f dest)
        {
            return this.place == null ? dest.set(this.side) : dest.set(point).sub(this.place);
        }
    }
}
