package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The outline of a label made from the exact silhouette of its text ({@link OutlineTextGrid}) instead of shifted copies of it: the sheet (the area of the silhouette grown by the width, as
 * rectangles on the grid, with exact corners) and, with the option "Walls in flat parts", the walls along its boundary, each perpendicular to the sheet and reaching half the width of the
 * layer to each side of it. The meshes are the ones of the flat parts of a mob ({@link OutlineMobWalls}), drawn with the own program in the space of the draw.
 */
public final class OutlineTextGeometry
{
    /** How far behind the plane of the text the sheet of the innermost layer is, and how much farther for each layer outside, in pixels of the font. */
    private static final float BEHIND = 0.1F;
    private static final float LAYER = 0.1F;
    /** The distance of the two faces of the sheet from its plane (as the sheet of a flat part of a mob), in pixels of the font: a sixteenth of a pixel. */
    private static final float SLAB = 1F / 16F;

    /** The sheet and the walls of a grid grown by a width, in pixels of the font: four floats a rectangle or a segment. */
    private record Shape(float[] rects, float[] segments)
    {}

    private static final Map<OutlineTextGrid, Map<Float, Shape>> SHAPES = new WeakHashMap<>();

    private OutlineTextGeometry()
    {}

    /**
     * Draws a layer of the outline of a label.
     *
     * @param matrix  the one that takes pixels of the font to the space of the draw (the stack of the text)
     * @param toForm  from the space of the draw to the one of the form (in blocks, before the pixels are scaled)
     * @param box     the box of the text in the space of the form, which the gradient is measured over
     * @param index   the place of the layer among {@code count} (0 the outermost, which is the farthest back)
     */
    public static void draw(OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, Matrix4f matrix, Matrix4f toForm, ColorBounds box, float opacity, int light)
    {
        OutlineGeometryStyle style = layer.style();
        float width = layer.inflate();
        Shape shape = shapeOf(grid, width);

        if (shape.rects().length == 0)
        {
            return;
        }

        /* Behind is away from the viewer: the outline is behind the text from the front and, seen from the back, on the other side of the plane (or it would cover the text) */
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix);
        boolean front = view.transformDirection(new Vector3f(0F, 0F, 1F)).dot(view.transformPosition(new Vector3f())) < 0F;
        Matrix4f placed = new Matrix4f(matrix).translate(0F, 0F, (front ? -1F : 1F) * (BEHIND + LAYER * (count - 1 - index)));
        boolean pack = BBSRendering.useIrisWorldEntityShader(true);
        OutlineImmediateLayers.Space space = new OutlineImmediateLayers.Space()
        {
            @Override
            public Matrix4f toForm()
            {
                return toForm;
            }

            @Override
            public ColorBounds bounds(float grow)
            {
                return new ColorBounds(box.minX() - grow, box.minY() - grow, box.minZ(), box.maxX() + grow, box.maxY() + grow, box.maxZ());
            }
        };

        OutlineImmediateLayers.run(List.of(layer), opacity, true, space, (program, grow, color, drawn) ->
        {
            if (!pack)
            {
                OutlineGeometryPaint.noTexture(program);
                OutlineGeometryPaint.lit(program, !style.luminous());
            }

            try
            {
                boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
                float[] sideColors = faces && pack ? OutlineGeometryPaint.sides(style, opacity, false) : null;

                if (faces && pack && sideColors == null)
                {
                    return;
                }

                /* Under a pack whose program takes the emission boost the layer blooms in its own color, as for the flat parts of a mob */
                float emission = pack ? OutlineGeometryRenderer.emissionOf(style) : 0F;
                boolean boosted = emission > 0F && PackEmission.supports(program);
                float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};

                /* Under a pack the program reads the color of the vertices only: a gradient or a rainbow goes in as the texture of the gradient and the coordinate along it on each vertex */
                OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
                boolean gradient = spread != null && spread.isVisible() && sideColors == null;
                OutlineMobWalls.Uv along = null;
                int bound = RenderSystem.getShaderTexture(0);

                if (gradient)
                {
                    along = OutlineMobWalls.along(OutlineGradientPaint.row(spread, space.bounds(grow), new Matrix4f(toForm).mul(placed)));
                    tinted = new float[] {1F, 1F, 1F, color[3]};
                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                }

                try (PackEmission boost = boosted ? new PackEmission(program, emission) : null)
                {
                    OutlineMobWalls.drawSheet(program, placed, toForm, shape.rects(), SLAB, tinted, light, style.luminous(), faces, sideColors, along);

                    if (style.walls())
                    {
                        OutlineMobWalls.draw(program, placed, toForm, shape.segments(), width / 2F, tinted, light, style.luminous(), faces, sideColors, along);
                    }
                }
                finally
                {
                    if (gradient)
                    {
                        RenderSystem.setShaderTexture(0, bound);
                    }
                }
            }
            finally
            {
                if (!pack)
                {
                    OutlineGeometryPaint.lit(program, false);
                }
            }
        });
    }

    /** @return the sheet and the walls of the grid grown by the width, in pixels of the font, kept while the grid lives */
    private static Shape shapeOf(OutlineTextGrid grid, float width)
    {
        return SHAPES.computeIfAbsent(grid, (key) -> new HashMap<>()).computeIfAbsent(width, (key) ->
        {
            float grow = width / grid.cell;
            float[] rects = OutlineMobContour.rects(grid.cells(), grid.width, grid.height, grow, grow, false);
            float[] segments = OutlineMobContour.boundary(grid.cells(), grid.width, grid.height, grow, grow);

            toFont(grid, rects);
            toFont(grid, segments);

            return new Shape(rects, segments);
        });
    }

    /** Takes points in cells of the grid (x to the right, y down) to pixels of the font. */
    private static void toFont(OutlineTextGrid grid, float[] points)
    {
        for (int i = 0; i < points.length; i += 2)
        {
            points[i] = grid.originX + points[i] * grid.cell;
            points[i + 1] = grid.originY + points[i + 1] * grid.cell;
        }
    }
}
