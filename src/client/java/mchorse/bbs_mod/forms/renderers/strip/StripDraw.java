package mchorse.bbs_mod.forms.renderers.strip;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/** What everything drawn as a strip shares: the ropes of a form, and the lines behind it. */
public final class StripDraw
{
    /** What a strip without a picture takes of one: the programs of the entities need it. */
    private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/misc/white.png");
    /** A side shorter than this (squared) has no direction: the strip is seen from its end. */
    private static final float NO_SIDE = 1.0E-12F;

    private StripDraw()
    {}

    /** @return the texture of a strip without a picture */
    public static int white()
    {
        return ShaderDrawScope.getTextureGlId(WHITE);
    }

    /** The color of a vertex with its opacity, and the color of the draw it is a part of; all of them ARGB. */
    public static int tinted(int argb, float opacity, int tint)
    {
        int a = Math.round((argb >>> 24) * opacity * (tint >>> 24) / 255F);
        int r = (argb >> 16 & 0xFF) * (tint >> 16 & 0xFF) / 255;
        int g = (argb >> 8 & 0xFF) * (tint >> 8 & 0xFF) / 255;
        int b = (argb & 0xFF) * (tint & 0xFF) / 255;

        return a << 24 | r << 16 | g << 8 | b;
    }

    /**
     * Adds the two sides of a line at a point, turned to who looks at it.
     *
     * @param along where the line goes there: from the point before to the one after, so the pieces are joined at a bend
     * @param view  from the eye to the point, of any length
     * @param v     the place of the second side on the picture
     */
    public static void facing(RenderStrip strip, Vector3f point, Vector3f along, Vector3f view, float width, float u, float v, int color, int light)
    {
        Vector3f side = along.cross(view, new Vector3f());

        if (side.lengthSquared() < NO_SIDE)
        {
            side.set(1F, 0F, 0F);
        }

        side.normalize(width / 2F);

        strip.add(point.x + side.x, point.y + side.y, point.z + side.z, u, 0F, color, light);
        strip.add(point.x - side.x, point.y - side.y, point.z - side.z, u, v, color, light);
    }

    /** Runs a draw with the state the programs of the entities need, and puts back the one there was: a strip is drawn in the middle of other draws. */
    public static void asEntity(Runnable draw)
    {
        Boolean blend = GlState.getBlendEnabledOverride();
        BlendFunction function = GlState.getBlendFunctionOverride();
        boolean cull = GlState.isCullEnabled();

        ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
        GlState._enableDepthTest();
        GlState._enableBlend();
        GlState._blendFuncSeparate(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ZERO);
        GlState._disableCull();

        draw.run();

        if (cull)
        {
            GlState._enableCull();
        }

        GlState.setBlendEnabledOverride(blend);
        GlState.setBlendFunctionOverride(function);
    }

    /**
     * @param shade what the colors of the strip are multiplied by, {@code null} for white (the glint takes no color of the element)
     * @param matrix what the points are multiplied by, {@code null} for none
     * @param light one light for all the strip, or -1 for the one of each vertex
     * @param smooth whether the color goes from a vertex to the next one; if not, each triangle takes the one of the vertex that closes it, as the lead of the game does
     * @param preserveBlend whether it is blended as whoever draws it has set, and not as its program does
     */
    public static void emit(RenderStrip strip, RenderPipeline shader, VertexFormat format, Matrix4f matrix, Color shade, int light, boolean smooth, boolean preserveBlend)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, format);
        Matrix4f place = matrix == null ? new Matrix4f() : matrix;

        for (int i = 2; i < strip.size(); i++)
        {
            int color = shade == null ? -1 : shaded(strip.color(i), shade);

            for (int vertex = i - 2; vertex <= i; vertex++)
            {
                int own = smooth && shade != null ? shaded(strip.color(vertex), shade) : color;

                vertex(builder, format, place, strip, vertex, own, light < 0 ? strip.light(vertex) : light);
            }
        }

        MeshData built = builder.build();

        if (built != null)
        {
            ImmediateDraw.draw(built, BBSShaders.pipelineOf(shader), preserveBlend);
        }
    }

    private static void vertex(VertexConsumer builder, VertexFormat format, Matrix4f matrix, RenderStrip strip, int i, int color, int light)
    {
        VertexConsumer vertex = builder.addVertex(matrix, strip.x(i), strip.y(i), strip.z(i));

        if (format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
        {
            vertex.setUv(strip.u(i), strip.v(i)).setLight(light).setColor(color);
        }
        else if (format == DefaultVertexFormat.POSITION_TEX_COLOR)
        {
            vertex.setUv(strip.u(i), strip.v(i)).setColor(color);
        }
        else
        {
            vertex.setColor(color).setUv(strip.u(i), strip.v(i)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0F, 1F, 0F);
        }
    }

    private static int shaded(int argb, Color shade)
    {
        int a = Math.round((argb >>> 24) * MathUtils.clamp(shade.a, 0F, 1F));
        int r = Math.round((argb >> 16 & 0xFF) * MathUtils.clamp(shade.r, 0F, 1F));
        int g = Math.round((argb >> 8 & 0xFF) * MathUtils.clamp(shade.g, 0F, 1F));
        int b = Math.round((argb & 0xFF) * MathUtils.clamp(shade.b, 0F, 1F));

        return a << 24 | r << 16 | g << 8 | b;
    }
}
