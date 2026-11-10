package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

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
    /** How far in front of its layer a redraw is drawn, in pixels of the font: less than the distance between layers. */
    private static final float REDRAW_LIFT = 0.03F;

    /** The sheet and the walls of a grid grown by a width, in pixels of the font: four floats a rectangle or a segment. */
    private record Shape(float[] rects, float[] segments)
    {}

    private static final Map<OutlineTextGrid, Map<Float, Shape>> SHAPES = new WeakHashMap<>();

    private OutlineTextGeometry()
    {}

    /** @return whether the layer is drawn from the silhouette (the option on, no glow of its own): the others keep the copies */
    public static boolean eligible(OutlineGeometryLayer layer)
    {
        return layer.style().walls() && layer.style().glow() == 0F && layer.inflate() > 0F;
    }

    /** @return whether the text is seen from its front (the normal of its plane points to the viewer) */
    private static boolean frontOf(Matrix4f matrix)
    {
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(matrix);

        return view.transformDirection(new Vector3f(0F, 0F, 1F)).dot(view.transformPosition(new Vector3f())) < 0F;
    }

    /** @return the matrix of the sheet of a layer: behind the plane of the text, away from the viewer, {@code lift} pixels nearer to it (a redraw is a little in front of what it covers) */
    private static Matrix4f placedOf(Matrix4f matrix, boolean front, int index, int count, float lift)
    {
        float behind = BEHIND + LAYER * (count - 1 - index) - lift;

        return new Matrix4f(matrix).translate(0F, 0F, (front ? -1F : 1F) * behind);
    }

    /**
     * Draws a layer of the outline of a label.
     *
     * @param matrix  the one that takes pixels of the font to the space of the draw (the stack of the text)
     * @param toForm  from the space of the draw to the one of the form (in blocks, before the pixels are scaled)
     * @param box     the box of the text in the space of the form, which the gradient and the masks of the color effects are measured over
     * @param steps   the tint, paint and grade of the form (with their masks), which the program draws the layer with while the scope of their uniforms is open
     * @param root    the stack of the form, where the masks are measured
     * @param index   the place of the layer among {@code count} (0 the outermost, which is the farthest back)
     */
    public static void draw(OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, Matrix4f matrix, Matrix4f toForm, ColorBounds box, ColorPassPlan steps, MatrixStack root, float opacity, int light)
    {
        OutlineGeometryStyle style = layer.style();
        float width = layer.inflate();
        Shape shape = shapeOf(grid, width);

        if (shape.rects().length == 0)
        {
            return;
        }

        /* Behind is away from the viewer: the outline is behind the text from the front and, seen from the back, on the other side of the plane (or it would cover the text) */
        Matrix4f placed = placedOf(matrix, frontOf(matrix), index, count, 0F);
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

                try (PackEmission boost = boosted ? new PackEmission(program, emission) : null; OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, steps, box, root))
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

    /**
     * The redraws of the effects of the form that are not baked into a layer: the luminous paints, and the glows that a mask or a limb restricts, over the layers that are drawn from the
     * silhouette (the others have copies, see {@link OutlineTextGlow}). Each is a pass of the modifier (the halo and the brighter redraw of a glow, the flat color of a paint) with the program of
     * the effect, which holds its masks (in the box of the text, as the text is), and the sheet and walls are drawn in it a little in front of the layer, as the flat parts of a mob.
     */
    public static void redraw(OutlineTextGrid grid, Form form, ColorPassPlan plan, ColorBounds box, MatrixStack root, Matrix4f matrix, Matrix4f toForm, float opacity)
    {
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(OutlineImmediateLayers.layersOf(form, false), plan);
        boolean pack = BBSRendering.useIrisWorldEntityShader(true);
        Supplier<ShaderProgram> program = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;
        boolean front = frontOf(matrix);
        OutlineGlState saved = null;

        for (ColorPassPlan.Step step : plan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F)
            {
                continue;
            }

            saved = saved == null ? OutlineGlState.capture() : saved;

            RenderSystem.enableCull();
            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), box, root, program, new Color().set(1F, 1F, 1F, opacity), (selected, shade, light) ->
            {
                ShaderProgram shader = selected.get();

                if (shader == null)
                {
                    return;
                }

                for (int i = 0; i < layers.size(); i++)
                {
                    if (eligible(layers.get(i)))
                    {
                        redrawLayer(shader, grid, layers.get(i), i, layers.size(), front, matrix, toForm, opacity, shade);
                    }
                }
            });
        }

        if (saved != null)
        {
            saved.restore();
        }
    }

    /** One layer of a redraw: its sheet and walls in the color of the layer times the brightness of the pass, at full light. */
    private static void redrawLayer(ShaderProgram program, OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, boolean front, Matrix4f matrix, Matrix4f toForm, float opacity, Color shade)
    {
        OutlineGeometryStyle style = layer.style();
        float[] base = OutlineGeometryPaint.flat(style, opacity);
        Shape shape = shapeOf(grid, layer.inflate());

        if (base == null || shape.rects().length == 0)
        {
            return;
        }

        Matrix4f placed = placedOf(matrix, front, index, count, REDRAW_LIFT);
        boolean capture = FlatQuadGlow.isCapturing();
        float factor = FlatQuadGlow.factor(shade);
        int passes = capture ? 1 : FlatQuadGlow.passes(factor);
        float modulator = FlatQuadGlow.modulator(capture, false, factor);
        int white = RenderSystem.getShaderTexture(0);

        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        try
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color weighted = capture ? FlatQuadGlow.scaled(shade, factor) : FlatQuadGlow.pass(shade, factor, pass);
                float[] color = {base[0] * weighted.r, base[1] * weighted.g, base[2] * weighted.b, base[3]};

                OutlineMobWalls.drawSheet(program, placed, toForm, shape.rects(), SLAB, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
                OutlineMobWalls.draw(program, placed, toForm, shape.segments(), layer.inflate() / 2F, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
            }
        }
        finally
        {
            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }

            RenderSystem.setShaderTexture(0, white);
        }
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
