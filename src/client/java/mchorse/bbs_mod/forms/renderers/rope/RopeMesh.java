package mchorse.bbs_mod.forms.renderers.rope;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.modifiers.rope.RopeGeometry;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.rope.RopeSettings;
import mchorse.bbs_mod.modifiers.rope.RopeStyle;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/**
 * Builds and draws one rope between two points that are already resolved. The ribbon is the one of
 * the game's lead (two crossed passes of a strip, its colors alternating by segment); the thread is
 * a strip turned to the camera, as wide on screen as the line of the game's fishing rod at the default
 * thickness and growing with it.
 */
final class RopeMesh
{
    /** How wide a thread is where there is no camera to measure a pixel with (the editor previews). */
    private static final float PREVIEW_THREAD = 0.0125F;
    /** The width of the game's lines in pixels, and the screen width from which it grows. */
    private static final float THREAD_PIXELS = 2.5F;
    private static final float THREAD_SCREEN = 1920F;
    /** What a rope without a picture takes of one, for the glints that are laid on it. */
    private static final Identifier WHITE = new Identifier("textures/misc/white.png");
    /** The length of the picture a block of rope takes, as the flat forms do. */
    private static final float UV_PER_BLOCK = 2F;
    /** Below this a rope is too faint to cast a shadow. */
    private static final float SHADOW_ALPHA = 0.5F;

    /**
     * Where the rope is drawn.
     *
     * @param matrix      what the points are multiplied by ({@code null} when they are measured from the camera of the world)
     * @param place       for points of the world, what takes them to the space of the model view, else {@code null}
     * @param fov         the field of view of the camera in radians, 0 when there is no camera
     * @param holderLight the packed light at the holder end
     * @param endLight    the packed light at the destination end
     * @param tint        the packed color of the draw, which fades the copies of a Trail
     * @param ui          whether the form is drawn into an interface, where nothing is put off to be sorted
     */
    record Space(Matrix4f matrix, Matrix4f place, float fov, int holderLight, int endLight, int tint, boolean ui)
    {
        /** What the vertices are multiplied by, {@code null} for none. */
        Matrix4f vertices()
        {
            return this.matrix == null ? this.place : this.matrix;
        }
    }

    private RopeMesh()
    {}

    /**
     * Draws the rope from the destination to the holder, both in the space the {@link Space} describes. A see-through rope
     * waits for the sorted pass of the see-through forms, and in the shadow pass of a shader pack a faint one casts none.
     */
    static void draw(RopeSettings settings, Vector3f destination, Vector3f holder, Space space, RopePaint paint)
    {
        float opacity = paint.alpha(settings.opacity());
        float alpha = Math.max(settings.color() >>> 24, settings.color2() >>> 24) / 255F * opacity * (space.tint >>> 24) / 255F;

        if (alpha <= 0F)
        {
            return;
        }

        Runnable draw = () -> emit(settings, destination, holder, space, paint, opacity);

        if (BBSRendering.isIrisShadowPass())
        {
            if (alpha >= SHADOW_ALPHA)
            {
                draw.run();
            }

            return;
        }

        if (!SoftFlatDraw.tryDefer(alpha, space.ui, false, false, () -> distanceSq(destination, holder, space), draw))
        {
            draw.run();
        }
    }

    /** The squared distance from the eye to the middle of the rope, to sort it among the see-through draws. */
    private static double distanceSq(Vector3f destination, Vector3f holder, Space space)
    {
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix());

        if (space.vertices() != null)
        {
            view.mul(space.vertices());
        }

        return view.transformPosition(new Vector3f(destination).lerp(holder, 0.5F)).lengthSquared();
    }

    /** Builds the strip and draws it now. */
    private static void emit(RopeSettings settings, Vector3f destination, Vector3f holder, Space space, RopePaint paint, float opacity)
    {
        double[] points = RopeGeometry.points(settings.curve(), holder.x - destination.x, holder.y - destination.y, holder.z - destination.z, settings.segments(), settings.extraSag());

        /*
         * The shadow of a thread is cast by a line of the game: a strip as thin as it is on screen is under a texel of a
         * shadow map, and one made wider does not look as the line of a rod of the game does beside it.
         */
        if (settings.style() == RopeStyle.THREAD && space.matrix == null && BBSRendering.isIrisShadowPass())
        {
            line(settings, destination, points, space, opacity);

            return;
        }

        RopeStrip strip = new RopeStrip();

        if (settings.style() == RopeStyle.THREAD)
        {
            thread(strip, settings, destination, points, space, opacity);
        }
        else
        {
            ribbon(strip, settings, destination, points, space, opacity);
        }

        if (paint.paints())
        {
            int white = MinecraftClient.getInstance().getTextureManager().getTexture(WHITE).getGlId();

            paint.draw(strip, white, space.vertices(), space.endLight, opacity);

            return;
        }

        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR_LIGHT);

        for (int i = 0; i < strip.size(); i++)
        {
            vertex(builder, space, strip.x(i), strip.y(i), strip.z(i), strip.color(i), strip.light(i));
        }

        BufferBuilder.BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        LightmapTextureManager lightmap = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();

        /* The ropes of a part are drawn in the middle of the draw of its owner: the state it runs with is put back */
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.setShader(GameRenderer::getRenderTypeLeashProgram);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        lightmap.enable();

        BufferRenderer.drawWithGlobalProgram(built);

        lightmap.disable();

        if (cull)
        {
            RenderSystem.enableCull();
        }

        if (!blend)
        {
            RenderSystem.disableBlend();
        }
    }

    /** The thread drawn as the game draws the line of a rod, the thickness scaling its width. */
    private static void line(RopeSettings settings, Vector3f from, double[] points, Space space, float opacity)
    {
        int segments = points.length / 3 - 1;
        int color = tinted(settings.color(), opacity, space.tint);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.LINE_STRIP, VertexFormats.LINES);
        Vector3f point = new Vector3f();
        Vector3f along = new Vector3f();

        for (int i = 0; i <= segments; i++)
        {
            int start = Math.min(i, segments - 1) * 3;

            point.set(from.x + (float) points[i * 3], from.y + (float) points[i * 3 + 1], from.z + (float) points[i * 3 + 2]);
            along.set((float) (points[start + 3] - points[start]), (float) (points[start + 4] - points[start + 1]), (float) (points[start + 5] - points[start + 2]));

            if (space.place != null)
            {
                space.place.transformPosition(point);
                space.place.transformDirection(along);
            }

            if (along.lengthSquared() > 0F)
            {
                along.normalize();
            }

            builder.vertex(point.x, point.y, point.z).color(color).normal(along.x, along.y, along.z).next();
        }

        BufferBuilder.BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        float pixels = Math.max(THREAD_PIXELS, MinecraftClient.getInstance().getWindow().getFramebufferWidth() / THREAD_SCREEN * THREAD_PIXELS);
        float width = RenderSystem.getShaderLineWidth();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.setShader(GameRenderer::getRenderTypeLinesProgram);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        RenderSystem.lineWidth(pixels * settings.thickness() / RopeModifier.DEFAULT_THICKNESS);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        BufferRenderer.drawWithGlobalProgram(built);

        RenderSystem.lineWidth(width);

        if (cull)
        {
            RenderSystem.enableCull();
        }
    }

    private static void ribbon(RopeStrip strip, RopeSettings settings, Vector3f from, double[] points, Space space, float opacity)
    {
        int segments = points.length / 3 - 1;
        float width = settings.thickness();
        double length = Math.sqrt(points[segments * 3] * points[segments * 3] + points[segments * 3 + 2] * points[segments * 3 + 2]);
        /* The strip is widened across the rope, flat; a rope that hangs straight down has no "across" and takes X */
        float acrossX = length < 1.0E-4D ? width / 2F : (float) (points[segments * 3 + 2] / length) * width / 2F;
        float acrossZ = length < 1.0E-4D ? 0F : (float) (points[segments * 3] / length) * width / 2F;

        for (int i = 0; i <= segments; i++)
        {
            ribbonPair(strip, settings, from, points, space, i, segments, acrossX, acrossZ, width, 0, opacity);
        }

        for (int i = segments; i >= 0; i--)
        {
            ribbonPair(strip, settings, from, points, space, i, segments, acrossX, acrossZ, 0F, 1, opacity);
        }
    }

    private static void ribbonPair(RopeStrip strip, RopeSettings settings, Vector3f from, double[] points, Space space, int i, int segments, float acrossX, float acrossZ, float rise, int dark, float opacity)
    {
        float x = from.x + (float) points[i * 3];
        float y = from.y + (float) points[i * 3 + 1];
        float z = from.z + (float) points[i * 3 + 2];
        /* A piece takes the color of the vertex that closes it, which the way back reaches from the other side: the
         * colors of the second pass are shifted by one so both passes paint the same pieces, as in the game */
        int color = tinted(i % 2 == dark ? settings.color2() : settings.color(), opacity, space.tint);
        int light = light(space, i / (float) segments);
        float u = along(points, i);
        float v = settings.thickness() * UV_PER_BLOCK;

        strip.add(x - acrossX, y + rise, z + acrossZ, u, 0F, color, light);
        strip.add(x + acrossX, y + settings.thickness() - rise, z - acrossZ, u, v, color, light);
    }

    private static void thread(RopeStrip strip, RopeSettings settings, Vector3f from, double[] points, Space space, float opacity)
    {
        int segments = points.length / 3 - 1;
        int color = tinted(settings.color(), opacity, space.tint);
        /* A thread has no width in blocks: the thickness scales the width it has by default */
        float scale = settings.thickness() / RopeModifier.DEFAULT_THICKNESS;
        float pixel = space.fov > 0F ? threadSpread(space.fov) * scale : 0F;
        Vector3f point = new Vector3f();
        Vector3f along = new Vector3f();
        Vector3f view = new Vector3f();

        for (int i = 0; i <= segments; i++)
        {
            int before = Math.max(0, i - 1);
            int after = Math.min(segments, i + 1);

            point.set(from.x + (float) points[i * 3], from.y + (float) points[i * 3 + 1], from.z + (float) points[i * 3 + 2]);
            along.set(
                (float) (points[after * 3] - points[before * 3]),
                (float) (points[after * 3 + 1] - points[before * 3 + 1]),
                (float) (points[after * 3 + 2] - points[before * 3 + 2])
            );

            /* With a camera the points are measured from it; without one the viewer is along Z */
            if (space.matrix == null)
            {
                view.set(point);
            }
            else
            {
                view.set(0F, 0F, 1F);
            }

            float width = space.fov > 0F ? point.length() * pixel : PREVIEW_THREAD * scale;
            Vector3f side = along.cross(view, new Vector3f());

            if (side.lengthSquared() < 1.0E-12F)
            {
                side.set(1F, 0F, 0F);
            }

            side.normalize(width / 2F);

            int light = light(space, i / (float) segments);

            float u = along(points, i);

            strip.add(point.x + side.x, point.y + side.y, point.z + side.z, u, 0F, color, light);
            strip.add(point.x - side.x, point.y - side.y, point.z - side.z, u, width * UV_PER_BLOCK, color, light);
        }
    }

    /** The place of a point on the picture of the rope: its distance from the start, straight from it. */
    private static float along(double[] points, int i)
    {
        double x = points[i * 3];
        double y = points[i * 3 + 1];
        double z = points[i * 3 + 2];

        return (float) Math.sqrt(x * x + y * y + z * z) * UV_PER_BLOCK;
    }

    private static void vertex(BufferBuilder builder, Space space, float x, float y, float z, int color, int light)
    {
        if (space.vertices() == null)
        {
            builder.vertex(x, y, z).color(color).light(light).next();
        }
        else
        {
            builder.vertex(space.vertices(), x, y, z).color(color).light(light).next();
        }
    }

    /**
     * The width of a thread one block away from the camera. It is measured on what is being drawn into, which is not
     * the window while a video is exported.
     */
    private static float threadSpread(float fov)
    {
        int[] viewport = new int[4];

        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

        float pixels = Math.max(THREAD_PIXELS, viewport[2] / THREAD_SCREEN * THREAD_PIXELS);

        return (float) (2D * Math.tan(fov / 2F) * pixels / Math.max(1, viewport[3]));
    }

    private static int tinted(int argb, float opacity, int tint)
    {
        int a = Math.round((argb >>> 24) * opacity * (tint >>> 24) / 255F);
        int r = (argb >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 255;
        int g = (argb >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 255;
        int b = (argb & 0xFF) * (tint & 0xFF) / 255;

        return a << 24 | r << 16 | g << 8 | b;
    }

    /** The light a fraction of the way from the destination to the holder, as the game blends it along a lead. */
    private static int light(Space space, float f)
    {
        int block = Math.round(LightmapTextureManager.getBlockLightCoordinates(space.endLight) * (1F - f) + LightmapTextureManager.getBlockLightCoordinates(space.holderLight) * f);
        int sky = Math.round(LightmapTextureManager.getSkyLightCoordinates(space.endLight) * (1F - f) + LightmapTextureManager.getSkyLightCoordinates(space.holderLight) * f);

        return LightmapTextureManager.pack(block, sky);
    }
}
