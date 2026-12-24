package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.glint.render.GlintAlphaMask;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * The outline of a flat form (a billboard, an image, an extruded one) made from the exact shape of its image, as the flat parts of a mob and the labels have it: the sheet (the area of the
 * silhouette grown by the width, as rectangles on the grid of the texels) and, with the option "Walls in flat parts", the walls along its boundary. Only for an image that never changes: the
 * shape is read from the texels once and kept, so a video or a framebuffer keep the shell of {@link OutlineFlatPass}.
 */
final class OutlineFlatWalls
{
    /** The pull toward the viewer of a redraw, as polygon offset (as the one of the text of a label). */
    /** Half the distance between the two layers of the sheet, in blocks: the slab of the shells of a mob is made for its units (sixteen times smaller than a block), so here it is as thin. */
    private static final float SHEET = OutlineMobShells.SLAB / 16F;
    private static final float PULL_UNITS = 128F;
    private static final float PULL_SLOPE = 1F;

    private OutlineFlatWalls()
    {}

    /** @return whether the layer is drawn by the exact shape: the option on and an image that is read once */
    static boolean eligible(OutlineGeometryStyle style, OutlineFlatImage texture, boolean still)
    {
        return (style.walls() || sheetsOnly) && texture != null && still;
    }

    /** Whether the layers drawn now are made from the exact shape even with the option off, then with the sheet only, with no walls (see {@link #withSheetsOnly}). */
    private static boolean sheetsOnly;

    /**
     * Runs a draw of flat outlines whose layers are made from the exact shape of the image whatever the option "Walls in flat parts" says, which only decides the walls. For the sprites of the
     * items, whose atlas the old way (a field of the silhouette of the image) cannot read at their size.
     */
    static void withSheetsOnly(Runnable draw)
    {
        boolean previous = sheetsOnly;

        sheetsOnly = true;

        try
        {
            draw.run();
        }
        finally
        {
            sheetsOnly = previous;
        }
    }

    /**
     * Draws one layer (the program is already set up for it by {@link OutlineImmediateLayers}).
     *
     * @param matrix the matrix of the rectangle (the plane of the form)
     * @param grow   the width, in the units of the rectangle
     * @param color  the color of the layer
     */
    static void draw(ShaderProgram program, boolean pack, Matrix4f matrix, Matrix4f normals, float[] quadXY, float[] uvXY, OutlineFlatImage image, int light, OutlineGeometryStyle style, float opacity, float grow, float[] color)
    {
        /* The outline is in the plane of the image, so it is only the ring around it: nothing of it under the image, where it would fight with it for the depth */
        boolean hollow = true;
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
            float emission = pack ? OutlineGeometryRenderer.emissionOf(style, opacity) : 0F;
            boolean boosted = emission > 0F && PackEmission.supports(program);
            float[] tinted = !boosted ? color : new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
            boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;
            int bound = ShaderDrawScope.getShaderTexture(0);
            Matrix4f toForm = new Matrix4f(matrix).invert();
            Matrix4f walled = walls(matrix, grow);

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
                    ShaderDrawScope.setShaderTexture(0, OutlineGradientTexture.of(spread));
                }

                /* A layer with a texture mode: the sheet carries the coordinates of the image grown by the width, which the program combines with the color */
                OutlineFlatField.Result field = textured ? OutlineFlatPass.silhouetteOf(image, quadXY, uvXY, grow, true, true, hollow) : null;
                OutlineMobWalls.Uv uv = field == null ? null : OutlineMobWalls.uvOf(quadXY, uvXY, field);

                if (uv != null)
                {
                    ShaderDrawScope.setShaderTexture(0, field.texture());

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

                OutlineMobWalls.drawSheet(program, behind(matrix), toForm, shape.rects(), SHEET, sheetColor, light, luminous, faces, sideColors, uv != null ? uv : along, normals);

                if (uv != null)
                {
                    ShaderDrawScope.setShaderTexture(0, bound);

                    if (!pack)
                    {
                        OutlineGeometryPaint.noTexture(program);
                    }
                }

                if (style.walls())
                {
                    OutlineMobWalls.draw(program, walled, toForm, shape.segments(), grow / 2F, gradient ? sheetColor : tinted, light, luminous, faces, sideColors, along, normals);
                }

                if (along != null)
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
    }

    /**
     * The sheet and the walls of a layer for a glow or a redraw, in the color of a pass at full light and pulled a little toward the viewer: they share the plane of the layer, which they
     * would fight with otherwise.
     */
    static void redraw(ShaderProgram program, Matrix4f matrix, float[] quadXY, float[] uvXY, OutlineFlatImage image, float opacity, float grow, float[] color)
    {
        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, quadXY, uvXY, grow, true);
        Matrix4f toForm = new Matrix4f(matrix).invert();
        Matrix4f walled = walls(matrix, grow);
        int bound = ShaderDrawScope.getShaderTexture(0);

        ShaderDrawScope.setShaderTexture(0, OutlineGeometryPaint.WHITE);
        GlStateManager._enablePolygonOffset();
        GlStateManager._polygonOffset(-PULL_SLOPE, -FramebufferEmission.pull(PULL_UNITS));

        try
        {
            OutlineMobWalls.drawSheet(program, behind(matrix), toForm, shape.rects(), SHEET, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
            OutlineMobWalls.draw(program, walled, toForm, shape.segments(), grow / 2F, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true, false, null);
        }
        finally
        {
            GlStateManager._disablePolygonOffset();
            GlStateManager._polygonOffset(0F, 0F);
            ShaderDrawScope.setShaderTexture(0, bound);
        }
    }

    /**
     * The glint over the layers: their meshes again with the program the glint hands out (its own, or the one of the game under a pack), the coverage of the slot 1 being white for the
     * exact shape (which is all of it) and the silhouette of the shell for the others. It tests less or equal, pulled toward the viewer, as the one of a label.
     */
    static void glint(GlintTable table, List<OutlineGeometryLayer> layers, MatrixStack drawStack, float[] quadXY, float[] uvXY, OutlineFlatImage image, boolean still, float opacity, int light, FlatGlintSpace space)
    {
        Matrix4f matrix = new Matrix4f(drawStack.peek().getPositionMatrix());
        /* A form that faces the camera measures the pattern in the space it had before: the program is given that space and the normals that go with it */
        Matrix3f toStack = space != null ? space.fromPosition() : normalsToStack(matrix, drawStack.peek().getNormalMatrix());
        Matrix4f toForm = space != null ? space.toForm() : new Matrix4f(matrix).invert();
        Runnable draw = () -> GlintModelPass.withDerivedNormals(() -> GlintModelPass.supportingFormUv(() -> GlintModelPass.mirroringFormUv(() -> GlintModelPass.render(table, opacity, GlintFamily.ENTITY, null, drawStack, 0, light, (selected, tint, illumination) ->
            glintLayers(selected.get(), layers, matrix, toForm, toStack, quadXY, uvXY, image, still, tint.r, tint.g, tint.b, illumination, opacity)))));

        OutlineGeometryPaint.prepareGroup(layers);

        if (space == null)
        {
            draw.run();
        }
        else
        {
            GlintModelPass.withViewToForm(space.viewToForm(), draw);
        }
    }

    /**
     * The matrix that takes a normal written in the space of the draw (turned by the position matrix) to the space the normals of the stack are in (turned by its normal matrix, which is
     * the one the vertices of the form itself carry). The glint program reads the normals as the second ones: the two are the same for a form placed in the world, but a form that faces
     * the camera (a framebuffer) bakes the view in its position matrix and not in its normal matrix, so the normals of its outline pointed to another side than the ones of its face and
     * the program projected the pattern on the wrong plane (it stayed still).
     *
     * @return the matrix, or {@code null} when the position matrix has no inverse
     */
    static Matrix3f normalsToStack(Matrix4f position, Matrix3f stackNormal)
    {
        Matrix3f turn = new Matrix3f(position);

        if (Math.abs(turn.determinant()) < 1.0E-8F)
        {
            return null;
        }

        return new Matrix3f(stackNormal).mul(turn.invert());
    }

    /** Takes the normals (three floats a vertex) of a mesh made in the space of the draw to the space of the normals of the stack, see {@link #normalsToStack}. */
    private static void toStack(float[] normals, Matrix3f toStack)
    {
        if (toStack == null)
        {
            return;
        }

        Vector3f normal = new Vector3f();

        for (int i = 0; i + 2 < normals.length; i += 3)
        {
            toStack.transform(normal.set(normals[i], normals[i + 1], normals[i + 2]));

            if (normal.lengthSquared() > 0F)
            {
                normal.normalize();
            }

            normals[i] = normal.x;
            normals[i + 1] = normal.y;
            normals[i + 2] = normal.z;
        }
    }

    private static void glintLayers(ShaderProgram program, List<OutlineGeometryLayer> layers, Matrix4f matrix, Matrix4f toForm, Matrix3f toStack, float[] quadXY, float[] uvXY, OutlineFlatImage image, boolean still, float r, float g, float b, int light, float opacity)
    {
        if (program == null)
        {
            return;
        }

        OutlineGlState saved = OutlineGlState.capture();
        int white = ShaderDrawScope.getTextureGlId(OutlineGeometryPaint.WHITE);

        GlStateManager._disableCull();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._enablePolygonOffset();
        GlStateManager._polygonOffset(-PULL_SLOPE, -FramebufferEmission.pull(PULL_UNITS));

        try
        {
            for (OutlineGeometryLayer layer : layers)
            {
                float[] flat = OutlineGeometryPaint.flat(layer.style(), opacity);
                float grow = layer.inflate() / 16F;

                if (flat == null || layer.inflate() <= 0F)
                {
                    continue;
                }

                /* The glint is hidden where the outline is: by the silhouette of the group of forms the form belongs to */
                try (OutlineCut.Scope cut = OutlineGeometryPaint.groupCut(layer.style()).open(program, 1))
                {
                    if (eligible(layer.style(), image, still))
                    {
                        OutlineGeometryStyle style = layer.style();
                        OutlineMobWalls.Shape shape = OutlineMobWalls.shape(image, quadXY, uvXY, grow, true);
                        /* Both layers of the sheet are made, wound as the ones of the color are, and drawn with the culling on: only the one that faces the viewer is seen, which is the one the color shows (the
                         * other one is not, and the glint over it is what fought). Choosing the layer by where the plane looks left the sheet of an item without glint */
                        Matrix4f walled = walls(matrix, grow);
                        float[][] sheet = OutlineMobWalls.sheetMesh(behind(matrix), shape.rects(), SHEET, 1F);

                        toStack(sheet[1], toStack);
                        ShaderDrawScope.setShaderTexture(1, white);
                        GlStateManager._enableCull();
                        mesh(program, sheet, r, g, b, flat[3], light);
                        GlStateManager._disableCull();

                        /* The walls are the ones of the option "Walls in flat parts": with it off the exact shape is made for the sheet alone (the sprites of the items) and there is no glint over them */
                        if (style.walls())
                        {
                            float[][] walls = OutlineMobWalls.wallMesh(walled, shape.segments(), grow / 2F, 1F, true);

                            toStack(walls[1], toStack);
                            mesh(program, walls, r, g, b, flat[3], light);
                        }
                    }
                    else if (image != null)
                    {
                        OutlineFlatPass.Sheet sheet = OutlineFlatPass.sheet(matrix, quadXY, uvXY, image, still, grow, true, false);

                        toStack(sheet.normals(), toStack);
                        ShaderDrawScope.setShaderTexture(1, sheet.texture());

                        /* The shell is an inverted box: with the culling on, only its far face is drawn (as the color of the layer is), not the near one that would stand in front of the image */
                        GlStateManager._enableCull();

                        /* Under a shader pack the program of the pack cuts the glint by this silhouette too (the own program reads it from the slot 1): the shell is the whole rectangle where the image has no
                         * texel, and the glint showed over the transparent ones */
                        try (GlintAlphaMask mask = new GlintAlphaMask(program, sheet.texture(), GlintModelPass.isFormUv() ? toForm : null))
                        {
                            OutlineMobGlint.draw(program, new OutlineMobShells.Scope.Mesh(sheet.positions(), sheet.uvs(), sheet.normals(), new int[sheet.count()], null, sheet.count()), r, g, b, flat[3], light);
                        }

                        GlStateManager._disableCull();
                    }
                }
            }
        }
        finally
        {
            GlStateManager._disablePolygonOffset();
            GlStateManager._polygonOffset(0F, 0F);
            saved.restore();
        }
    }

    private static void mesh(ShaderProgram program, float[][] mesh, float r, float g, float b, float alpha, int light)
    {
        int count = mesh[0].length / 3;

        if (count > 0)
        {
            OutlineMobGlint.draw(program, new OutlineMobShells.Scope.Mesh(mesh[0], mesh[2], mesh[1], new int[count], null, count), r, g, b, alpha, light);
        }
    }

    /** @return whether the plane looks toward the viewer (its normal points against the position seen from the view), as the plane of a label */
    private static boolean frontOf(Matrix4f matrix)
    {
        Matrix4f view = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(matrix);

        return view.transformDirection(new Vector3f(0F, 0F, 1F)).dot(view.transformPosition(new Vector3f())) < 0F;
    }

    /**
     * The matrix of the sheet of a layer: its near layer in the plane of the form and its far one a slab behind (away from the viewer), so the outline starts where the image does. An opaque
     * image hides it (it runs under the image, and no gap is left at its edge); a translucent one is cut to the ring.
     */
    private static Matrix4f behind(Matrix4f matrix)
    {
        return new Matrix4f(matrix).translate(0F, 0F, (frontOf(matrix) ? -1F : 1F) * SHEET);
    }

    /** The matrix of the walls of a layer: the plane of the form, which is the middle of the walls (they reach half the width to each side). */
    private static Matrix4f walls(Matrix4f matrix, float grow)
    {
        return matrix;
    }
}
