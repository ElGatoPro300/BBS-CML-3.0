package mchorse.bbs_mod.forms.renderers.motionlines;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.strip.RenderStrip;
import mchorse.bbs_mod.forms.renderers.strip.StripDraw;
import mchorse.bbs_mod.forms.renderers.strip.StripPaint;
import mchorse.bbs_mod.modifiers.motionlines.MotionLine;
import mchorse.bbs_mod.modifiers.motionlines.MotionLines;
import mchorse.bbs_mod.modifiers.motionlines.MotionLinesSettings;
import mchorse.bbs_mod.rendering.soft.SoftOpacityPolicy;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Draws the lines behind a form once it is drawn: each one is a strip turned to the camera, along the points that were worked out. They fade, so they wait for the
 * sorted pass of the see-through forms; the luminous ones are drawn after a shader pack, that would light them. In the shadow pass of a pack only what is not faint casts one.
 */
public final class MotionLinesRenderer
{
    /** Below this a line is too faint to cast a shadow, as a rope. */
    private static final int SHADOW_ALPHA = 128;
    /** The length of the picture a block of line takes, for the glints: as the ropes. */
    private static final float UV_PER_BLOCK = 2F;
    /** The most a glint counts on lines that do not write their depth: over it, it would only be drawn where its depth is there. */
    private static final float MAX_SOFT = 0.99F;

    /**
     * The strips of a group.
     *
     * @param matrix  from the space of its points to the one of the stack
     * @param middle  the middle of them all, there
     * @param least   the opacity where there is the least, 0 to 1
     * @param average the one they have in all
     */
    private record Mesh(RenderStrip strip, Matrix4f matrix, Vector3f middle, float least, float average)
    {}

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
        boolean shadow = BBSRendering.isIrisShadowPass();

        for (MotionLines.Group group : lines.groups())
        {
            MotionLinesSettings settings = group.settings();
            StripPaint paint = StripPaint.of(renderer.getForm(), group.entry().layers().included(), true);
            int average = settings.textured() ? renderer.averageColor() : -1;
            int start = average < 0 ? settings.startColor() : StripDraw.tinted(settings.startColor(), 1F, Colors.opaque(average));
            int end = average < 0 ? settings.endColor() : StripDraw.tinted(settings.endColor(), 1F, Colors.opaque(average));
            int light = settings.luminous() ? LightmapTextureManager.MAX_LIGHT_COORDINATE : context.light;
            Mesh mesh = mesh(group, root, eye, start, end, paint.alpha(1F), context.color, light, shadow);

            if (mesh.strip().size() == 0)
            {
                continue;
            }

            if (shadow)
            {
                draw(mesh, StripPaint.NONE, light, GameRenderer::getRenderTypeEntityTranslucentProgram);
            }
            else
            {
                submit(mesh, paint, light, settings.luminous(), context.ui);
            }
        }
    }

    private static void submit(Mesh mesh, StripPaint paint, int light, boolean luminous, boolean ui)
    {
        /* The queues draw with the matrices of now */
        Vector3f middle = new Matrix4f(RenderSystem.getModelViewMatrix()).transformPosition(mesh.middle(), new Vector3f());
        DoubleSupplier distance = middle::lengthSquared;

        Runnable afterPack = () -> VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> draw(mesh, paint, light, BBSShaders::getModel)));

        if (luminous && SoftFlatDraw.deferPostComposite(ui, false, true, distance, afterPack))
        {
            return;
        }

        Runnable draw = () -> draw(mesh, paint, light, GameRenderer::getRenderTypeEntityTranslucentProgram);

        if (mesh.least() >= SoftOpacityPolicy.LIVE_DEPTH_WRITE)
        {
            draw.run();
        }
        else if (!SoftFlatDraw.tryDeferTranslucent(0F, ui, false, distance, draw))
        {
            boolean depth = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

            /* The far end is not seen, and would hide what is drawn behind it later */
            RenderSystem.depthMask(false);
            draw.run();
            RenderSystem.depthMask(depth);
        }
    }

    private static void draw(Mesh mesh, StripPaint paint, int light, Supplier<ShaderProgram> program)
    {
        float opacity = mesh.least() >= SoftOpacityPolicy.LIVE_DEPTH_WRITE ? 1F : Math.min(MAX_SOFT, mesh.average());

        paint.draw(mesh.strip(), StripDraw.white(), mesh.matrix(), light, opacity, program, true);
    }

    /** @param opacity what the effects that reach them leave of their opacity */
    private static Mesh mesh(MotionLines.Group group, Matrix4f root, Eye eye, int start, int end, float opacity, int tint, int light, boolean shadow)
    {
        MotionLinesSettings settings = group.settings();
        RenderStrip strip = new RenderStrip();
        Vector3f point = new Vector3f();
        Vector3f before = new Vector3f();
        Vector3f after = new Vector3f();
        Vector3f view = new Vector3f();
        Vector3f middle = new Vector3f();
        int points = 0;
        int least = 0xFF;
        long all = 0L;

        for (MotionLine line : group.lines())
        {
            float length = 0F;

            strip.cut();

            for (int i = 0; i < line.size(); i++)
            {
                float along = line.along()[i];
                int color = StripDraw.tinted(Colors.interpolate(start, end, along), line.opacity() * opacity, tint);
                int alpha = color >>> 24;

                root.transformPosition(line.point(i, point));
                root.transformPosition(line.point(Math.max(0, i - 1), before));
                root.transformPosition(line.point(Math.min(line.size() - 1, i + 1), after));
                length += point.distance(before);
                least = Math.min(least, alpha);
                all += alpha;
                points += 1;
                middle.add(point);

                if (shadow && alpha < SHADOW_ALPHA)
                {
                    strip.cut();

                    continue;
                }

                float width = settings.width() * (1F - settings.taper() * along);

                StripDraw.facing(strip, point, after.sub(before), eye.to(point, view), width, length * UV_PER_BLOCK, width * UV_PER_BLOCK, color, light);
            }
        }

        if (all == 0L)
        {
            return new Mesh(new RenderStrip(), root, middle, 0F, 0F);
        }

        /* The masks of the effects are laid along the form, so its points go back there. One with no size has no way back */
        Matrix4f back = new Matrix4f(root).invert();
        boolean toForm = back.isFinite();

        if (toForm)
        {
            strip.transform(back);
        }

        return new Mesh(strip, toForm ? new Matrix4f(root) : new Matrix4f(), middle.div(points), least / 255F, all / (255F * points));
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
