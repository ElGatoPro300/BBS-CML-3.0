package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextQuads;
import mchorse.bbs_mod.text.depth.GlyphSides;
import mchorse.bbs_mod.text.render.GlyphSidesCache;
import mchorse.bbs_mod.text.render.ITextArt;

import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The sides of the letters of a {@link LabelForm} with thickness. They are part of the text: they go in its layers and take their color from a full pixel of each letter, so everything that is
 * done to the text is done to them.
 */
public final class LabelSides
{
    private static final LabelSides NONE = new LabelSides(Map.of(), 0F);
    /** How much light each side has, as the ones of a block. */
    private static final float TOP = 1F;
    private static final float BOTTOM = 0.6F;
    private static final float SIDE = 0.8F;

    private final Map<RenderType, List<Wall>> walls;
    private final float thickness;

    /** In pixels of the font. The alpha is the one of its letter. */
    private record Wall(float x1, float y1, float x2, float y2, float u, float v, float shade, int alpha)
    {}

    /** @return the sides of the letters as they are now, which are none without thickness */
    public static LabelSides of(LabelForm form, ITextArt art)
    {
        float thickness = form.thickness.get();

        if (thickness <= 0F)
        {
            return NONE;
        }

        Map<RenderType, Letters> letters = new LinkedHashMap<>();

        art.draw(0F, 0F, 0xFFFFFFFF, new Matrix4f(), (layer) -> letters.computeIfAbsent(layer, (key) -> new Letters()), LightTexture.FULL_BRIGHT);

        Map<RenderType, List<Wall>> walls = new LinkedHashMap<>();
        GlyphSidesCache cache = BBSModClient.getFonts().getSides();

        try (OutlineTextQuads.Atlases atlases = new OutlineTextQuads.Atlases())
        {
            letters.forEach((layer, drawn) ->
            {
                List<Wall> out = new ArrayList<>();

                for (int i = 0; i + 3 < drawn.corners.size(); i += 4)
                {
                    float[] a = drawn.corners.get(i);
                    float[] c = drawn.corners.get(i + 2);

                    addLetter(out, cache.get(layer, a[2], a[3], c[2], c[3], atlases), a, drawn.corners.get(i + 1), drawn.corners.get(i + 3), c);
                }

                walls.put(layer, out);
            });
        }

        return new LabelSides(walls, thickness);
    }

    /**
     * @param a the corner where its picture starts
     * @param b the one under it
     * @param d the one at its right
     * @param c the one across
     */
    private static void addLetter(List<Wall> out, GlyphSides sides, float[] a, float[] b, float[] d, float[] c)
    {
        float rightX = d[0] - a[0];
        float rightY = d[1] - a[1];
        float downX = b[0] - a[0];
        float downY = b[1] - a[1];
        float u = a[2] + (c[2] - a[2]) * sides.u();
        float v = a[3] + (c[3] - a[3]) * sides.v();

        for (GlyphSides.Edge edge : sides.edges())
        {
            /* Where it looks at, as a letter can be turned or leaning */
            float lookX = edge.x() == 0 ? -rightY * edge.y() : downY * edge.x();
            float lookY = edge.x() == 0 ? rightX * edge.y() : -downX * edge.x();
            float down = lookY / Math.max(0.0001F, (float) Math.sqrt(lookX * lookX + lookY * lookY));
            float shade = SIDE + (down < 0F ? (SIDE - TOP) * down : (BOTTOM - SIDE) * down);

            out.add(new Wall(
                a[0] + rightX * edge.x1() + downX * edge.y1(), a[1] + rightY * edge.x1() + downY * edge.y1(),
                a[0] + rightX * edge.x2() + downX * edge.y2(), a[1] + rightY * edge.x2() + downY * edge.y2(),
                u, v, shade, (int) a[4]
            ));
        }
    }

    private static int shade(int argb, Wall wall, boolean shaded)
    {
        float shade = shaded ? wall.shade() : 1F;
        int alpha = (argb >>> 24) * wall.alpha() / 255;

        return alpha << 24 | (int) ((argb >> 16 & 0xFF) * shade) << 16 | (int) ((argb >> 8 & 0xFF) * shade) << 8 | (int) ((argb & 0xFF) * shade);
    }

    private LabelSides(Map<RenderType, List<Wall>> walls, float thickness)
    {
        this.walls = walls;
        this.thickness = thickness;
    }

    /** How far behind the letters their back is, in pixels of the font. */
    public float getThickness()
    {
        return this.thickness;
    }

    /** @param shaded whether the ones that look down are darker than the ones that look up */
    public void draw(int argb, boolean shaded, Matrix4f matrix, MultiBufferSource provider, int light)
    {
        this.walls.forEach((layer, walls) ->
        {
            if (walls.isEmpty())
            {
                return;
            }

            VertexConsumer consumer = provider.getBuffer(layer);

            for (Wall wall : walls)
            {
                int color = shade(argb, wall, shaded);

                if ((color >>> 24) == 0)
                {
                    continue;
                }

                consumer.addVertex(matrix, wall.x1(), wall.y1(), 0F).setColor(color).setUv(wall.u(), wall.v()).setLight(light);
                consumer.addVertex(matrix, wall.x2(), wall.y2(), 0F).setColor(color).setUv(wall.u(), wall.v()).setLight(light);
                consumer.addVertex(matrix, wall.x2(), wall.y2(), -this.thickness).setColor(color).setUv(wall.u(), wall.v()).setLight(light);
                consumer.addVertex(matrix, wall.x1(), wall.y1(), -this.thickness).setColor(color).setUv(wall.u(), wall.v()).setLight(light);
            }
        });
    }

    /** Takes the corners of the letters as they are drawn: x, y, u, v and alpha, four for each one. */
    private static final class Letters implements VertexConsumer
    {
        private final List<float[]> corners = new ArrayList<>();
        private float[] current;

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            this.current = new float[] {x, y, 0F, 0F, 255F};
            this.corners.add(this.current);

            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {
            this.current[4] = alpha;

            return this;
        }

        @Override
        public VertexConsumer setColor(int argb)
        {
            return this.setColor(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
        }

        @Override
        public VertexConsumer setLineWidth(float width)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            this.current[2] = u;
            this.current[3] = v;

            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v)
        {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            return this;
        }
    }
}
