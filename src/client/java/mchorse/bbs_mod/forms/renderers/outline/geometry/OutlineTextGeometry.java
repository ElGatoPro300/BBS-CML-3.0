package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;

import org.joml.Matrix4f;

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

        Matrix4f placed = new Matrix4f(matrix).translate(0F, 0F, -(BEHIND + LAYER * (count - 1 - index)));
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
            OutlineGeometryPaint.noTexture(program);
            OutlineGeometryPaint.lit(program, !style.luminous());

            try
            {
                boolean faces = style.mode() == OutlineGeometryColorMode.FACES;

                OutlineMobWalls.drawSheet(program, placed, toForm, shape.rects(), SLAB, color, light, style.luminous(), faces, null);

                if (style.walls())
                {
                    OutlineMobWalls.draw(program, placed, toForm, shape.segments(), width / 2F, color, light, style.luminous(), faces, null);
                }
            }
            finally
            {
                OutlineGeometryPaint.lit(program, false);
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
