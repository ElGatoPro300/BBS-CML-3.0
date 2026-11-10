package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The outline of a flat form (a billboard, an image, an extruded one) made from the exact shape of its image, as the flat parts of a mob and the labels have it: the sheet (the area of the
 * silhouette grown by the width, as rectangles on the grid of the texels) and, with the option "Walls in flat parts", the walls along its boundary. Only for an image that never changes: the
 * shape is read from the texels once and kept, so a video or a framebuffer keep the shell of {@link OutlineFlatPass}.
 */
final class OutlineFlatWalls
{
    /** The pull toward the viewer of a redraw, as polygon offset (as the one of the text of a label). */
    private static final float PULL_UNITS = 128F;
    private static final float PULL_SLOPE = 1F;

    private OutlineFlatWalls()
    {}

    /** @return whether the layer is drawn by the exact shape: the option on and an image that is read once */
    static boolean eligible(OutlineGeometryStyle style, OutlineFlatImage texture, boolean still)
    {
        return style.walls() && texture != null && still;
    }

    /**
     * Draws one layer (the program is already set up for it by {@link OutlineImmediateLayers}).
     *
     * @param matrix the matrix of the rectangle (the plane of the form)
     * @param grow   the width, in the units of the rectangle
     * @param color  the color of the layer
     */
    static void draw(ShaderProgram program, boolean pack, Matrix4f matrix, float[] quadXY, float[] uvXY, OutlineFlatImage image, int light, OutlineGeometryStyle style, float opacity, float grow, float[] color)
    {
        boolean hollow = opacity < 0.999F;
        boolean luminous = style.luminous();
        boolean faces = style.mode() == OutlineGeometryColorMode.FACES;
        float[] sideColors = faces && pack ? OutlineGeometryPaint.sides(style, opacity, false) : null;

        if (faces && pack && sideColors == null)
        {
            return;
        }

        if (!pack)
        {
            OutlineGeometryPaint.noTexture(program);
            OutlineGeometryPaint.lit(program, !luminous);
        }

        try
        {
            float emission = pack ? OutlineGeometryRenderer.emissionOf(style) : 0F;
            boolean boosted = emission > 0F && PackEmission.supports(program);
            float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
            boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;
            int bound = RenderSystem.getShaderTexture(0);
            Matrix4f toForm = new Matrix4f(matrix).invert();

            /* Under a pack the program reads the color of the vertices only: a gradient or a rainbow goes in as the texture of the gradient and the coordinate along it on each vertex */
            OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
            boolean gradient = spread != null && spread.isVisible() && sideColors == null && !textured;

            try (PackEmission boost = boosted ? new PackEmission(program, emission) : null)
            {
                OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, quadXY, uvXY, grow, hollow);
                float[] sheetColor = tinted;
                OutlineMobWalls.Uv along = null;

                if (gradient)
                {
                    Vector4f row = OutlineGradientPaint.row(spread, OutlineFlatPass.gradientBounds(quadXY, grow), new Matrix4f());

                    along = OutlineMobWalls.along(row);
                    sheetColor = new float[] {1F, 1F, 1F, color[3]};
                    RenderSystem.setShaderTexture(0, OutlineGradientTexture.of(spread));
                }

                /* A layer with a texture mode: the sheet carries the coordinates of the image grown by the width, which the program combines with the color */
                OutlineFlatField.Result field = textured ? OutlineFlatPass.silhouetteOf(image, quadXY, uvXY, grow, true, true, hollow) : null;
                OutlineMobWalls.Uv uv = field == null ? null : OutlineMobWalls.uvOf(quadXY, uvXY, field);

                if (uv != null)
                {
                    RenderSystem.setShaderTexture(0, field.texture());

                    if (!pack)
                    {
                        OutlineGeometryPaint.silhouette(program, style);
                    }
                    else
                    {
                        /* The program of a pack multiplies the texture by the color of the vertices */
                        float[] own = OutlineGeometryPaint.flat(style, opacity, true);

                        if (own == null)
                        {
                            return;
                        }

                        sheetColor = boosted ? new float[] {own[0] * (style.glowTint() >> 16 & 255) / 255F, own[1] * (style.glowTint() >> 8 & 255) / 255F, own[2] * (style.glowTint() & 255) / 255F, own[3]} : own;
                    }
                }

                OutlineMobWalls.drawSheet(program, matrix, toForm, shape.rects(), OutlineMobShells.SLAB, sheetColor, light, luminous, faces, sideColors, uv != null ? uv : along);

                if (uv != null)
                {
                    RenderSystem.setShaderTexture(0, bound);

                    if (!pack)
                    {
                        OutlineGeometryPaint.noTexture(program);
                    }
                }

                OutlineMobWalls.draw(program, matrix, toForm, shape.segments(), grow, gradient ? sheetColor : tinted, light, luminous, faces, sideColors, along);

                if (along != null)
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
    }

    /**
     * The sheet and the walls of a layer for a glow or a redraw, in the color of a pass at full light and pulled a little toward the viewer: they share the plane of the layer, which they
     * would fight with otherwise.
     */
    static void redraw(ShaderProgram program, Matrix4f matrix, float[] quadXY, float[] uvXY, OutlineFlatImage image, float opacity, float grow, float[] color)
    {
        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, quadXY, uvXY, grow, opacity < 0.999F);
        Matrix4f toForm = new Matrix4f(matrix).invert();
        int bound = RenderSystem.getShaderTexture(0);

        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-PULL_SLOPE, -PULL_UNITS);

        try
        {
            OutlineMobWalls.drawSheet(program, matrix, toForm, shape.rects(), OutlineMobShells.SLAB, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
            OutlineMobWalls.draw(program, matrix, toForm, shape.segments(), grow, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
        }
        finally
        {
            RenderSystem.disablePolygonOffset();
            RenderSystem.polygonOffset(0F, 0F);
            RenderSystem.setShaderTexture(0, bound);
        }
    }
}
