package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    /** The units of polygon offset a redraw or a glint is pulled toward the viewer by: the walls cannot be lifted (they are perpendicular to the lift), so they win the depth test by this. */
    private static final float PULL_UNITS = 128F;
    /** The slope part of the same pull: a wall seen at a grazing angle has a depth that changes fast across a pixel, and the units alone are lost in it. */
    private static final float PULL_SLOPE = 1F;

    /** The sheet and the walls of a grid grown by a width, in pixels of the font: four floats a rectangle or a segment. */
    private record Shape(float[] rects, float[] segments)
    {}

    /** @param ring whether the sheet leaves the letters out */
    private record ShapeKey(float growX, float growY, boolean ring)
    {}

    /** The most shapes of a text that are kept: while it is stretched there is one for each step of the way. */
    private static final int KEPT_SHAPES = 64;

    private static final Map<OutlineTextGrid, Map<ShapeKey, Shape>> SHAPES = new WeakHashMap<>();

    private OutlineTextGeometry()
    {}

    /**
     * @return whether the layer is drawn from the silhouette: every layer with a width, the walls being what the option "Walls in flat parts" adds to the sheet. The copies are the fallback of a
     *         text whose silhouette cannot be made. Its own glow is a redraw over it ({@link #redraw}) or the bloom of a pack, and the glint is drawn over it.
     */
    public static boolean eligible(OutlineGeometryLayer layer)
    {
        return layer.inflate() > 0F;
    }

    /** @return whether the text is seen from its front (the normal of its plane points to the viewer) */
    private static boolean frontOf(Matrix4f matrix)
    {
        Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(matrix);

        return view.transformDirection(new Vector3f(0F, 0F, 1F)).dot(view.transformPosition(new Vector3f())) < 0F;
    }

    /** @return where the sheet of a layer is: behind the text, away from the viewer, {@code lift} pixels nearer to it (a redraw is a little in front of what it covers) */
    private static FlatMesh.Placed placedOf(Matrix4f matrix, FlatMesh surface, boolean front, int index, int count, float lift)
    {
        float behind = BEHIND + LAYER * (count - 1 - index) - lift;

        return surface.at(matrix, (front ? -1F : 1F) * behind);
    }

    /**
     * The box the masks of the color effects are measured in for the sheet and the walls: the box of the text with its depth made to reach the outline. The text is a thin slab (so a mask
     * relative to the form has a depth to measure against) and the sheet stands behind it and the walls reach half the width of the layer to each side of the sheet: outside of the slab a
     * mask has no weight, and the effect would not reach them. Only the depth changes, so a mask cuts the outline in the plane of the text where it cuts the text.
     *
     * @param reach how far from the plane of the text the geometry goes, in pixels of the font
     */
    private static ColorBounds thick(ColorBounds box, float reach)
    {
        double half = Math.max(Math.max(box.maxZ(), -box.minZ()), reach / 16D * 1.25D);

        return new ColorBounds(box.minX(), box.minY(), -half, box.maxX(), box.maxY(), half);
    }

    /**
     * Draws the exact silhouette of the text, flat, into the silhouette of a group of forms that is being made (see {@link OutlineGroupShells}): the picking draw of a label does not reach the
     * mask with a shader pack, and a contour of another form was drawn over the text.
     *
     * @param matrix  the one that takes pixels of the font to the space of the draw (the stack of the text)
     * @param whole   what the text is on, in pixels of the font
     */
    public static void drawIntoMask(OutlineTextGrid grid, Matrix4f matrix, FlatMesh whole)
    {
        FlatMesh surface = whole.outlined();
        float[] rects = shapeOf(grid, surface, 0F).rects();
        OutlineMobShells.Scope.Mesh mesh = OutlineMobWalls.sheetMesh(matrix, surface.sheet(), rects, 0F, 1F, 0);

        if (mesh.at() > 0)
        {
            OutlineMobMask.drawInto(List.of(new OutlineMobMask.Part(0, mesh.drawn(), new float[mesh.at() * 2], mesh.faceOf(), mesh.at(), mesh.holes())));
        }
    }

    /**
     * Draws a layer of the outline of a label.
     *
     * @param matrix  the one that takes pixels of the font to the space of the draw (the stack of the text)
     * @param whole   what the text is on, in pixels of the font
     * @param toForm  from the space of the draw to the one of the form (in blocks, before the pixels are scaled)
     * @param box     the box of the text in the space of the form, which the gradient and the masks of the color effects are measured over
     * @param steps   the tint, paint and grade of the form (with their masks), which the program draws the layer with while the scope of their uniforms is open
     * @param root    the stack of the form, where the masks are measured
     * @param index   the place of the layer among {@code count} (0 the outermost, which is the farthest back)
     */
    public static void draw(OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, Matrix4f matrix, FlatMesh whole, Matrix4f toForm, ColorBounds box, ColorPassPlan steps, MatrixStack root, float opacity, int light)
    {
        BBSModClient.getSoftTransparency().getFade().during(opacity * layer.style().lowestAlpha(), () -> drawFaded(grid, layer, index, count, matrix, whole, toForm, box, steps, root, opacity, light));
    }

    private static void drawFaded(OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, Matrix4f matrix, FlatMesh whole, Matrix4f toForm, ColorBounds box, ColorPassPlan steps, MatrixStack root, float opacity, int light)
    {
        FlatMesh surface = whole.outlined();
        OutlineGeometryStyle style = layer.style();
        float width = layer.inflate();
        Shape shape = shapeOf(grid, surface, width);

        if (shape.rects().length == 0)
        {
            return;
        }

        /* Behind is away from the viewer: the outline is behind the text from the front and, seen from the back, on the other side of the plane (or it would cover the text) */
        FlatMesh.Placed placed = placedOf(matrix, surface, frontOf(matrix), index, count, 0F);
        boolean pack = OutlineAfterComposite.usesPackProgram();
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
                float emission = pack ? OutlineGeometryRenderer.emissionOf(style, opacity) : 0F;
                boolean boosted = emission > 0F && PackEmission.supports(program);

                float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};

                /* Under a pack the program reads the color of the vertices only: a gradient or a rainbow goes in as the texture of the gradient and the coordinate along it on each vertex */
                OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
                boolean gradient = spread != null && spread.isVisible() && sideColors == null;
                OutlineMobWalls.Uv along = null;
                int bound = ShaderDrawScope.getShaderTexture(0);

                if (gradient)
                {
                    along = OutlineMobWalls.along(OutlineGradientPaint.row(spread, space.bounds(grow), new Matrix4f(toForm).mul(placed.matrix())));
                    tinted = new float[] {1F, 1F, 1F, color[3]};
                    ShaderDrawScope.setShaderTexture(0, OutlineGradientTexture.of(spread));
                }

                try (PackEmission boost = boosted ? new PackEmission(program, emission) : null; OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, steps, thick(box, BEHIND + LAYER * count + width / 2F + SLAB), root))
                {
                    OutlineMobWalls.drawSheet(program, placed.matrix(), toForm, placed.sheet(), shape.rects(), SLAB, tinted, light, style.luminous(), faces, sideColors, along);

                    if (style.walls())
                    {
                        OutlineMobWalls.draw(program, placed.matrix(), toForm, placed.sheet(), shape.segments(), surface.growZ(width) / 2F, tinted, light, style.luminous(), faces, sideColors, along);
                    }
                }
                finally
                {
                    if (gradient)
                    {
                        ShaderDrawScope.setShaderTexture(0, bound);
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

    /** @return whether there is something to redraw over the layers made from the silhouette: a glow of a layer, or a luminous paint or a glow with a mask of the plan */
    public static boolean needsRedraw(Form form, ColorPassPlan plan)
    {
        for (ColorPassPlan.Step step : plan.steps())
        {
            if (step.kind() == ColorPassPlan.Kind.GLOW || step.kind() == ColorPassPlan.Kind.LUMINOUS)
            {
                return true;
            }
        }

        for (OutlineGeometryLayer layer : OutlineFlatPass.withFormGlow(OutlineImmediateLayers.layersOf(form, false), plan))
        {
            if (eligible(layer) && layer.style().glow() != 0F)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * The redraws over the layers that are drawn from the silhouette (the others have copies, see {@link OutlineTextGlow}): the glow of the layers themselves (and the one of a color modifier
     * that reaches the whole form, which is added to theirs), and the luminous paints and the glows that a mask or a limb restricts. Each is a pass of the modifier (the halo and the brighter
     * redraw of a glow, the flat color of a paint) with the program of the effect, which holds its masks (in the box of the text, as the text is), and the sheet and walls are drawn in it a
     * little in front of the layer, as the flat parts of a mob. With a pack the positive glow of a layer is the bloom of its draw and only the halo is made here.
     */
    public static void redraw(OutlineTextGrid grid, Form form, ColorPassPlan plan, ColorBounds box, MatrixStack root, Matrix4f matrix, FlatMesh surface, Matrix4f toForm, float opacity)
    {
        List<OutlineGeometryLayer> layers = OutlineFlatPass.withFormGlow(OutlineImmediateLayers.layersOf(form, false), plan);
        boolean pack = OutlineAfterComposite.usesPackProgram();
        boolean emitted = pack && PackEmission.supports(BBSShaders.program(RenderPipelines.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL));
        Supplier<ShaderProgram> program = pack ? BBSShaders.vanilla(RenderPipelines.RENDERTYPE_ITEM_ENTITY_TRANSLUCENT_CULL) : VanillaFormColorPass.PLAIN;
        boolean front = frontOf(matrix);
        float reach = 0F;
        Set<List<Object>> keys = new LinkedHashSet<>();
        Set<List<Object>> luminous = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            if (eligible(layer))
            {
                reach = Math.max(reach, BEHIND + LAYER * layers.size() + layer.inflate() / 2F + SLAB);

                if (layer.style().glow() != 0F)
                {
                    keys.add(List.of(layer.style().glow(), layer.style().glowRadius(), layer.style().glowTint(), false));
                }

                /* Inside a framebuffer form with a second attachment a luminous layer emits as a glow of its base intensity, with no halo; first, so a negative glow darkens it after */
                if (FramebufferEmission.filling() && layer.style().luminous() && !OutlineGeometryPaint.varies(layer.style(), false))
                {
                    luminous.add(List.of(1F, 0F, layer.style().glowTint(), true));
                }
            }
        }

        luminous.addAll(keys);
        keys = luminous;

        ColorBounds thick = thick(box, reach);
        OutlineGlState saved = OutlineGlState.capture();

        try
        {
            GlStateManager._enableCull();

            for (List<Object> key : keys)
            {
                float intensity = (Float) key.get(0);
                float radius = (Float) key.get(1);
                int tint = (Integer) key.get(2);
                boolean base = (Boolean) key.get(3);
                ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());

                FramebufferEmission.emissionOnly(base);
                try
                {
                    ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), thick, root, program, new Color().set(1F, 1F, 1F, opacity), (selected, shade, light) ->
                    {
                        ShaderProgram shader = selected.get();

                        /* The brightness is the bloom of the layer under a pack that takes it: only the halo (the capture) is drawn here */
                        if (shader == null || emitted && intensity > 0F && !FlatQuadGlow.isCapturing())
                        {
                            return;
                        }

                        for (int i = 0; i < layers.size(); i++)
                        {
                            OutlineGeometryStyle style = layers.get(i).style();

                            if (eligible(layers.get(i)) && (base ? style.luminous() && style.glowTint() == tint : style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == tint))
                            {
                                int index = i;

                                OutlineGeometryPaint.layer(style, () -> redrawLayer(shader, grid, layers.get(index), index, layers.size(), front, matrix, surface, toForm, opacity, shade, tint));
                            }
                        }
                    });
                }
                finally
                {
                    FramebufferEmission.emissionOnly(false);
                }
            }

            for (ColorPassPlan.Step step : plan.steps())
            {
                boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

                if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F)
                {
                    continue;
                }

                ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), thick, root, program, new Color().set(1F, 1F, 1F, opacity), (selected, shade, light) ->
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
                            int index = i;

                            OutlineGeometryPaint.layer(layers.get(i).style(), () -> redrawLayer(shader, grid, layers.get(index), index, layers.size(), front, matrix, surface, toForm, opacity, shade, 0xFFFFFF));
                        }
                    }
                });
            }
        }
        finally
        {
            saved.restore();
        }
    }

    /** Pulls what is drawn next a little toward the viewer: the depth of a wall is the one of the wall under it (they share the plane, so no shift of the geometry separates them). */
    private static void pull()
    {
        GlStateManager._enablePolygonOffset();
        GlStateManager._polygonOffset(-PULL_SLOPE, -FramebufferEmission.pull(PULL_UNITS));
    }

    private static void unpull()
    {
        GlStateManager._disablePolygonOffset();
        GlStateManager._polygonOffset(0F, 0F);
    }

    /** One layer of a redraw: its sheet and walls in the color of the layer times the tint and the brightness of the pass, at full light. */
    private static void redrawLayer(ShaderProgram program, OutlineTextGrid grid, OutlineGeometryLayer layer, int index, int count, boolean front, Matrix4f matrix, FlatMesh whole, Matrix4f toForm, float opacity, Color shade, int tint)
    {
        FlatMesh surface = whole.outlined();
        OutlineGeometryStyle style = layer.style();
        float[] base = OutlineGeometryPaint.flat(style, opacity);
        Shape shape = shapeOf(grid, surface, layer.inflate());

        if (base == null || shape.rects().length == 0)
        {
            return;
        }

        FlatMesh.Placed placed = placedOf(matrix, surface, front, index, count, REDRAW_LIFT);
        boolean capture = FlatQuadGlow.isCapturing();
        float factor = FlatQuadGlow.factor(shade);
        boolean single = capture || FramebufferEmission.filling() && program == BBSShaders.getSurfaceEmission(false);
        /* Inside a framebuffer form the glow is one pass with the whole brightness in the color of the program: the second attachment blends with "over", so the passes that add up in the world would replace each other */
        int passes = single ? 1 : FlatQuadGlow.passes(factor);
        float modulator = FlatQuadGlow.modulator(single, false, factor);
        float tr = (tint >> 16 & 255) / 255F;
        float tg = (tint >> 8 & 255) / 255F;
        float tb = (tint & 255) / 255F;
        int white = ShaderDrawScope.getShaderTexture(0);

        ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);

        if (modulator > 1F)
        {
            ShaderDrawScope.setColor(modulator, modulator, modulator, 1F);
        }

        pull();

        try
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color weighted = single ? FlatQuadGlow.scaled(shade, factor) : FlatQuadGlow.pass(shade, factor, pass);
                float[] color = {base[0] * tr * weighted.r, base[1] * tg * weighted.g, base[2] * tb * weighted.b, base[3]};

                OutlineMobWalls.drawSheet(program, placed.matrix(), toForm, placed.sheet(), shape.rects(), SLAB, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
                if (style.walls())
                {
                    OutlineMobWalls.draw(program, placed.matrix(), toForm, placed.sheet(), shape.segments(), surface.growZ(layer.inflate()) / 2F, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
                }
            }
        }
        finally
        {
            unpull();

            if (modulator > 1F)
            {
                ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
            }

            ShaderDrawScope.setShaderTexture(0, white);
        }
    }

    /**
     * The glint of the modifiers of the form over the sheet and the walls of the layers made from the silhouette: the same meshes as the layers (a sheet of two faces and the walls, with a UV of
     * the glint that follows the plane of the text), drawn with the program of the glint through the pass of the glint of the entities, as a flat part of a mob.
     */
    public static void glint(GlintTable table, OutlineTextGrid grid, Form form, MatrixStack root, Matrix4f matrix, FlatMesh surface, float opacity, int light)
    {
        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, false);
        boolean front = frontOf(matrix);

        OutlineGeometryPaint.prepareGroup(layers);
        GlintModelPass.mirroringFormUv(() -> GlintModelPass.render(table, opacity, GlintFamily.ENTITY, null, root, 0, light, (selected, tint, illumination) ->
            glintLayers(selected.get(), grid, layers, front, matrix, surface, tint.r, tint.g, tint.b, illumination, opacity)));
    }

    private static void glintLayers(ShaderProgram program, OutlineTextGrid grid, List<OutlineGeometryLayer> layers, boolean front, Matrix4f matrix, FlatMesh whole, float r, float g, float b, int light, float opacity)
    {
        if (program == null)
        {
            return;
        }

        FlatMesh surface = whole.outlined();

        OutlineGlState saved = OutlineGlState.capture();
        int white = ShaderDrawScope.getTextureGlId(OutlineGeometryPaint.WHITE);

        /* The glint of a mob tests the depth the color wrote for an equal one; another program rounds the position of a vertex differently, and the layers of the sheet are a
         * sixteenth of a pixel apart, so an exact test shows the glint at random pixels and of both layers. It tests less or equal, pulled a little toward the viewer */
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        pull();

        try
        {
            for (int i = 0; i < layers.size(); i++)
            {
                OutlineGeometryLayer layer = layers.get(i);
                float[] flat = OutlineGeometryPaint.flat(layer.style(), opacity);
                Shape shape = eligible(layer) ? shapeOf(grid, surface, layer.inflate()) : null;

                if (flat == null || shape == null || shape.rects().length == 0)
                {
                    continue;
                }

                FlatMesh.Placed placed = placedOf(matrix, surface, front, i, layers.size(), 0F);
                float uvPerPixel = 1F / 16F;
                /* Only the far layer of the sheet, the one the color shows (from the front of the text, the one at -depth): the other one is not seen, and the glint over it is what fought */
                OutlineMobShells.Scope.Mesh sheet = OutlineMobWalls.sheetMesh(placed.matrix(), placed.sheet(), shape.rects(), SLAB, uvPerPixel, front ? 0 : 1);

                /* The glint stays inside the outline by the coverage of the slot 1: a white texture, which covers all of it */
                GlStateManager._disableCull();
                ShaderDrawScope.setShaderTexture(1, white);

                /* The glint is hidden where the outline is: by the silhouette of the group of forms the label belongs to */
                try (OutlineCut.Scope cut = OutlineGeometryPaint.groupCut(layer.style()).open(program, 1))
                {
                    OutlineMobGlint.draw(program, sheet, r, g, b, flat[3], light);

                    if (layer.style().walls())
                    {
                        OutlineMobShells.Scope.Mesh walls = OutlineMobWalls.wallMesh(placed.matrix(), placed.sheet(), shape.segments(), surface.growZ(layer.inflate()) / 2F, uvPerPixel, true);

                        OutlineMobGlint.draw(program, walls, r, g, b, flat[3], light);
                    }
                }
            }
        }
        finally
        {
            unpull();
            saved.restore();
        }
    }

    /** @return the sheet and the walls of the grid grown by the width, in pixels of the font, kept while the grid lives */
    private static Shape shapeOf(OutlineTextGrid grid, FlatMesh surface, float width)
    {
        Map<ShapeKey, Shape> shapes = SHAPES.computeIfAbsent(grid, (key) -> new LinkedHashMap<>(KEPT_SHAPES, 0.75F, true));
        ShapeKey key = new ShapeKey(surface.growX(width) / grid.cell, surface.growY(width) / grid.cell, width > 0F && OutlineMobWalls.isRing(surface, 1F));
        Shape kept = shapes.get(key);

        if (kept != null)
        {
            return kept;
        }

        float[] rects = OutlineMobContour.rects(grid.cells(), grid.width, grid.height, key.growX(), key.growY(), key.ring());
        float[] segments = OutlineMobContour.boundary(grid.cells(), grid.width, grid.height, key.growX(), key.growY());

        toFont(grid, rects);
        toFont(grid, segments);

        if (shapes.size() >= KEPT_SHAPES)
        {
            shapes.remove(shapes.keySet().iterator().next());
        }

        Shape shape = new Shape(rects, segments);

        shapes.put(key, shape);

        return shape;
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
