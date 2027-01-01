package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.ModelSurfaceColorPass;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.utils.FlatMesh;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryColorMode;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;
import mchorse.bbs_mod.modifiers.outlinegradient.OutlineGradient;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The Outline (Geometry) of a form that is a rectangle (a billboard, an image, a video, a framebuffer, an extruded image): the shell of each layer is
 * the box of the rectangle ({@link OutlineFlatShell}), cut to the silhouette of the image by its field ({@link OutlineFlatField}), drawn in the space of
 * the draw. It goes <b>before</b> the body, in the same draw: the body is drawn over it, so only the rim past the edges shows. The same draw is the one a
 * soft queue replays, so the shell follows the form into the queue and leaves depth alone there.
 *
 * <p>The glow of a layer (its intensity, its radius, its tint) is made as the model form makes it: a halo captured with the glow renderer, and the
 * redraw of the shell at full brightness (or the darkening); under a shader pack the program that takes the emission boost ({@link PackEmission}) makes
 * the pack bloom the layer, and then the positive glow is that boost.</p>
 */
public final class OutlineFlatPass
{
    /**
     * How far the shell stands behind the plane when it is cut by the silhouette of the image: a thin slab, so the alpha does not drift away from the image and the outline starts where the
     * image does (a slab that is farther shows a gap at a grazing angle). The depth test keeps the two apart by a polygon offset, not by distance.
     */
    private static final float SILHOUETTE_DEPTH = 0F;
    /** The polygon offset that pushes the outline behind the image, which is in the same plane: slope and units. */
    private static final float PUSH_SLOPE = 1F;
    private static final float PUSH_UNITS = 2F;

    /** How many cells a side of a face is cut into when a gradient is given to the vertices. */
    private static final int GRADIENT_DIVISIONS = 16;

    private OutlineFlatPass()
    {}

    /**
     * The outline of a flat form is only the ring around the image, whatever its opacity: it stands in the plane of the image (no distance), so nothing of it may be under the image, where it
     * would fight with it for the depth.
     */
    private static boolean hollow(float opacity)
    {
        return true;
    }

    /** The sheet of a layer as triangles in the space of the draw (three floats and two UV a vertex) the texture its UV read (the silhouette, or white), and what is left out of it, if something is. */
    record Sheet(float[] positions, float[] normals, float[] uvs, int count, int texture, ShellHoles holes)
    {}

    /**
     * The sheet of a layer for a draw that is not this pass (the glint over the outline of a flat part): the mesh of the silhouette grown by the width, the UV that read it
     * and its texture, which is the coverage the glint limits itself to.
     *
     * @param matrix the one that takes the rectangle to the space of the draw
     */
    /** @param still whether the image never changes (its field is kept): a framebuffer or a video asks for a new field every time, or the sheet stayed as it was the first time */
    static Sheet sheet(Matrix4f matrix, FlatMesh surface, OutlineFlatImage image, boolean still, float grow, boolean hollow, boolean rim)
    {
        int previous = RenderSystem.getShaderTexture(0);

        /* The passes of the field draw into their own buffers with the state they find: the glint that asks for this sheet has set the blend of its own, which keeps the alpha
         * of the buffer (the coverage) at what it was cleared to: the field is made with the plain state, and the one of the caller is put back */
        OutlineGlState saved = OutlineGlState.capture();
        int[] blend = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
        Prepared prepared;

        try
        {
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, true);
            /* Inside a framebuffer form the extra attachments stay closed for what is not the program of the model (see FramebufferEmission) */
            FramebufferEmission.afterDraw();
            prepared = prepare(null, true, false, hollow, null, surface, image, still, grow, 1, rim, null);
        }
        finally
        {
            saved.restore();
            RenderSystem.blendFuncSeparate(blend[0], blend[1], blend[2], blend[3]);
        }

        int texture = RenderSystem.getShaderTexture(0);

        RenderSystem.setShaderTexture(0, previous);

        OutlineFlatShell.Mesh mesh = prepared.mesh();
        float[] positions = new float[mesh.count() * 3];
        float[] normals = new float[mesh.count() * 3];
        Vector3f position = new Vector3f();

        for (int i = 0; i < mesh.count(); i++)
        {
            matrix.transformPosition(position.set(mesh.vertices()[i * 3], mesh.vertices()[i * 3 + 1], mesh.vertices()[i * 3 + 2]));
            positions[i * 3] = position.x;
            positions[i * 3 + 1] = position.y;
            positions[i * 3 + 2] = position.z;

            /* The normal the shell has (into the box) in the space of the draw: the glint reads it (a zero one would make its projections NaN) */
            matrix.transformDirection(position.set(mesh.normals()[i * 3], mesh.normals()[i * 3 + 1], mesh.normals()[i * 3 + 2]));

            if (position.lengthSquared() > 0F)
            {
                position.normalize();
            }

            normals[i * 3] = position.x;
            normals[i * 3 + 1] = position.y;
            normals[i * 3 + 2] = position.z;
        }

        return new Sheet(positions, normals, mesh.texCoords(), mesh.count(), texture, ShellHoles.of(surface.sheet(), spotsOf(surface.sheet(), mesh)));
    }

    /** @return where each vertex of a mesh is on the picture of the holes of the sheet it was put on */
    private static int[] spotsOf(GeometrySheet sheet, OutlineFlatShell.Mesh mesh)
    {
        int[] spots = new int[mesh.count()];

        for (int i = 0; i < spots.length; i++)
        {
            spots[i] = sheet.spot(mesh.rest()[i * 3], mesh.rest()[i * 3 + 1], OutlineImmediateLayers.OVERLAY);
        }

        return spots;
    }

    /**
     * Gives the faces of a mesh the sides the caller says (the side each face of the box has in the space of the form, for the Faces mode of a part of a mob).
     *
     * @param encoded whether the u of the mesh already carries twice the old side (the own program), so it is moved to the new one
     */
    private static void remap(OutlineFlatShell.Mesh mesh, int[] sideMap, boolean encoded)
    {
        if (sideMap == null)
        {
            return;
        }

        for (int i = 0; i < mesh.count(); i++)
        {
            int old = mesh.sides()[i];

            mesh.sides()[i] = (byte) sideMap[old];

            if (encoded)
            {
                mesh.texCoords()[i * 2] += 2F * (sideMap[old] - old);
            }
        }
    }

    /** A mesh made for a layer and whether it uses the silhouette of the image (and so a texture is bound for it). */
    record Prepared(OutlineFlatShell.Mesh mesh, boolean silhouette)
    {}

    /**
     * @param drawStack the stack of the draw, with the matrix of the rectangle (already turned to the camera for a billboard)
     * @param quadXY    the corners of the rectangle: top left, top right, bottom left, bottom right
     * @param uvXY      the UV of the same corners
     * @param texture   the texels the form draws now (an image, a frame of a video, a framebuffer): the shell is cut to their silhouette grown by the
     *                  width, or {@code null} for the whole box
     * @param still     whether the image never changes (a video and a framebuffer do), so the field of its silhouette is kept
     * @param light     the light the form is drawn with, which a layer that is not luminous is lit by
     * @param opacity   the opacity the form is drawn with
     * @param inert     whether the draw is a picking pass or a preview: nothing is drawn
     */
    public static void draw(Form form, ColorPassPlan formPlan, MatrixStack drawStack, FlatMesh surface, Texture texture, boolean still, int light, float opacity, boolean inert)
    {
        if (inert || opacity <= 0F)
        {
            return;
        }

        List<OutlineGeometryLayer> own = OutlineImmediateLayers.layersOf(form, false);

        /* No outline: nothing is drawn, and the light of the pass that asked for the form (the flat one of an item in the inventory) must stay as it is */
        if (own.isEmpty())
        {
            return;
        }

        /* The world's light, whatever was set last (the previews of the forms list set theirs, turned by the cursor): the form, the shell and the sheet are lit with it */
        BBSRendering.setupMatchingWorldDiffuseLighting();

        OutlineFlatImage image = texture == null ? null : OutlineFlatImage.of(texture);

        /* The tint, paint and grade of the form (with their masks, measured in the rectangle) are run by the program of the outline, as the shells of a mob take them */
        ColorPassPlan steps = formPlan == null || formPlan.isEmpty() ? ColorPassPlan.EMPTY : formPlan.forLimb(null).visibleIn(VanillaFormColorPass.quadBounds(surface.quadXY())).shaderSteps();

        /* The form is the owner of its group (it leaves its box and its matrix for the parts that draw after it) or a part of one (it takes where its gradients are laid) */
        OutlineGradientAnchor anchor = own.isEmpty() ? null : OutlineGroupShells.anchorFor(form, () -> gradientBounds(surface.quadXY(), 0F), drawStack.peek().getPositionMatrix());

        OutlineGradientAnchor.with(anchor, () ->
        {
            drawLayers(withFormGlow(own, formPlan), drawStack, surface, image, still, light, opacity, false, null, null, steps, true);
            restricted(own, formPlan, drawStack, surface, image, still, opacity);
        });
    }

    /**
     * The layers of the outline with no glow, for a draw that only writes the depth (the caller masks the colors): what is drawn after the frame is composed tests it, and a soft form wrote none.
     */
    public static void drawDepth(Form form, MatrixStack drawStack, FlatMesh surface, Texture texture, boolean still, int light, float opacity, boolean inert)
    {
        if (inert || opacity <= 0F)
        {
            return;
        }

        drawLayers(OutlineImmediateLayers.layersOf(form, false), drawStack, surface, texture == null ? null : OutlineFlatImage.of(texture), still, light, opacity, false, null, null, ColorPassPlan.EMPTY, false);
    }

    /**
     * The same for the layers it is given (outermost first), and a texture of the game that has no {@link Texture} (the outline of a flat part of a mob).
     */
    public static void drawLayers(List<OutlineGeometryLayer> layers, MatrixStack drawStack, FlatMesh whole, OutlineFlatImage texture, boolean still, int light, float opacity, boolean rimAllowed, OutlineImmediateLayers.Space formSpace, int[] sideMap, ColorPassPlan steps, boolean glows)
    {
        BBSModClient.getSoftTransparency().getFade().during(opacity * OutlineGeometryPaint.lowestAlpha(layers), () -> layers(layers, drawStack, whole, texture, still, light, opacity, rimAllowed, formSpace, sideMap, steps, glows));
    }

    private static void layers(List<OutlineGeometryLayer> layers, MatrixStack drawStack, FlatMesh whole, OutlineFlatImage texture, boolean still, int light, float opacity, boolean rimAllowed, OutlineImmediateLayers.Space formSpace, int[] sideMap, ColorPassPlan steps, boolean glows)
    {
        if (opacity <= 0F || layers.isEmpty())
        {
            return;
        }

        FlatMesh surface = whole.outlined();

        /* A draw replayed from a queue leaves depth to the order of the queue */
        boolean replay = BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing();
        Matrix4f matrix = new Matrix4f(drawStack.peek().getPositionMatrix());
        boolean pack = BBSRendering.useIrisWorldEntityShader(true) && !FramebufferEmission.inFill() && OutlineGroupShells.packReadsMask();

        /* The space the gradient and the hue of the rainbow are measured in: the rectangle of the form, in its own units (the geometry is drawn in the space of
         * the stack, so the way back to the form is the inverse of its matrix) */
        Matrix4f toForm = new Matrix4f(matrix).invert();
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
                return gradientBounds(surface.quadXY(), grow);
            }
        };

        /* A part of a mob measures the gradient and the Rainbow over the whole mob, not over its own rectangle */
        OutlineImmediateLayers.Space measured = formSpace != null ? formSpace : space;

        /* The silhouette of the group is made now, before the program of the shells is set up: making it draws other forms with the same program, which leave it with no texture and no cut by the alpha of
         * the image (the shell would then be the whole rectangle) */
        OutlineGeometryPaint.prepareGroup(layers);

        /* The outline is in the plane of the image: the depth test pushes it behind the image (it is not moved), so it starts where the image does */
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(PUSH_SLOPE, PUSH_UNITS);

        try
        {
            /* A replayed draw leaves the depth to the order of its queue, but the draw with no glow is the one that only writes the depth (see drawDepth): it writes it */
            OutlineImmediateLayers.run(layers, opacity, !replay || !glows, measured, (program, grow, color, layer) ->
            {
                try (OutlineMobEffects.Scope effects = OutlineMobEffects.open(program, steps, effectBounds(surface.quadXY(), grow), drawStack))
                {
                    drawLayer(program, pack, drawStack, matrix, surface, texture, still, light, layer.style(), opacity, grow, color, rimAllowed, formSpace, sideMap);
                }
            });
        }
        finally
        {
            RenderSystem.disablePolygonOffset();
            RenderSystem.polygonOffset(0F, 0F);
        }

        if (glows)
        {
            glow(layers, drawStack, matrix, surface, texture, still, opacity, pack, rimAllowed);
        }
    }

    /**
     * The glow of a color modifier that reaches the whole form is made by the outline too, with its own glow (as the outline of a model does): its intensity,
     * radius and color are added to the glow of every layer, so the outline is as bright as the form.
     */
    static List<OutlineGeometryLayer> withFormGlow(List<OutlineGeometryLayer> layers, ColorPassPlan formPlan)
    {
        if (layers.isEmpty() || formPlan == null)
        {
            return layers;
        }

        float intensity = 0F;
        float radius = 0F;
        float[] weighted = new float[3];

        for (ColorPassPlan.Step step : formPlan.passes(ColorPassPlan.Kind.GLOW))
        {
            if (step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty())
            {
                intensity += step.d();
                radius = Math.max(radius, step.e());
                weighted[0] += step.a() * step.d();
                weighted[1] += step.b() * step.d();
                weighted[2] += step.c() * step.d();
            }
        }

        if (intensity <= 0F)
        {
            return layers;
        }

        int tint = 0;

        for (int i = 0; i < 3; i++)
        {
            tint |= Math.round(Math.max(0F, Math.min(1F, weighted[i] / intensity)) * 255F) << (16 - i * 8);
        }

        List<OutlineGeometryLayer> summed = new ArrayList<>();

        for (OutlineGeometryLayer layer : layers)
        {
            summed.add(new OutlineGeometryLayer(layer.style().withExtraGlow(intensity, radius, tint), layer.inflate(), layer.membership()));
        }

        return summed;
    }

    /**
     * The box the masks of the color effects of the outline are measured in: the box of the form itself (so a mask cuts the outline where it cuts the form, and the fractions of the box
     * are the ones the form has), with a depth that reaches the sheet and the walls, which stand behind the plane. Only the depth changes.
     *
     * @param grow the width of the layer, in the units of the rectangle
     */
    static ColorBounds effectBounds(float[] quadXY, float grow)
    {
        ColorBounds box = VanillaFormColorPass.quadBounds(quadXY);
        double half = Math.max(Math.max(box.maxZ(), -box.minZ()), (2D * grow + OutlineMobShells.SLAB) * 1.25D);

        return new ColorBounds(box.minX(), box.minY(), -half, box.maxX(), box.maxY(), half);
    }

    /** The box of the rectangle grown by the width, with a little depth: what the coordinate of the gradient is measured in. */
    static ColorBounds gradientBounds(float[] quadXY, float grow)
    {
        double minX = Math.min(Math.min(quadXY[0], quadXY[2]), Math.min(quadXY[4], quadXY[6])) - grow;
        double maxX = Math.max(Math.max(quadXY[0], quadXY[2]), Math.max(quadXY[4], quadXY[6])) + grow;
        double minY = Math.min(Math.min(quadXY[1], quadXY[3]), Math.min(quadXY[5], quadXY[7])) - grow;
        double maxY = Math.max(Math.max(quadXY[1], quadXY[3]), Math.max(quadXY[5], quadXY[7])) + grow;

        return new ColorBounds(minX, minY, -grow, maxX, maxY, grow);
    }

    /** @return the image grown by the width (see {@link OutlineFlatField}), or {@code null} when it cannot be made */
    static OutlineFlatField.Result silhouetteOf(OutlineFlatImage texture, FlatMesh surface, float grow, boolean still, boolean textured, boolean hollow)
    {
        if (texture == null || !OutlineFlatField.available())
        {
            return null;
        }

        float[] quadXY = surface.quadXY();
        float width = Math.max(quadXY[2] - quadXY[0], quadXY[6] - quadXY[4]);
        float texels = Math.abs(surface.uvXY()[2] - surface.uvXY()[0]) * texture.width;

        return width <= 0F ? null : OutlineFlatField.grow(texture, surface.uvXY(), texels / width, surface.growX(grow), surface.growY(grow), still, textured, hollow);
    }

    /**
     * Makes the mesh of a layer and sets what its program reads of the texture: the silhouette of the image grown by the width when it can be made, or the
     * whole box.
     *
     * @param plainUv  whether the UV are written as they are (a vanilla program, a glow program) or carry twice the side of the face (the own program)
     * @param textured whether the texture carries the colors of the image (a textured layer), or is white
     * @param hollow   whether the outline leaves out the image itself (a form that is translucent: the body does not cover it, so the outline would show through)
     * @param style    the style that sets the texture mode of the own program, or {@code null} for a program that reads none of it
     */
    static Prepared prepare(ShaderProgram program, boolean plainUv, boolean textured, boolean hollow, OutlineGeometryStyle style, FlatMesh surface, OutlineFlatImage texture, boolean still, float grow, int divisions, boolean rim, int[] sideMap)
    {
        OutlineFlatField.Result silhouette = silhouetteOf(texture, surface, grow, still, textured, hollow);


        if (silhouette != null)
        {
            /* The box with the UV going on past the image, taken to the buffer of the silhouette, which is the image with a margin of the width */
            OutlineFlatShell.Mesh mesh = OutlineFlatShell.build(surface.quadXY(), surface.uvXY(), surface.growX(grow), surface.growY(grow), Math.min(grow, SILHOUETTE_DEPTH), true, true, divisions, rim);

            remap(mesh, sideMap, false);

            for (int i = 0; i < mesh.count(); i++)
            {
                mesh.texCoords()[i * 2] = silhouette.u(mesh.texCoords()[i * 2]) + (plainUv ? 0F : 2F * mesh.sides()[i]);
                mesh.texCoords()[i * 2 + 1] = silhouette.v(mesh.texCoords()[i * 2 + 1]);
            }

            RenderSystem.setShaderTexture(0, silhouette.texture());

            if (!plainUv)
            {
                if (textured && style != null)
                {
                    OutlineGeometryPaint.silhouette(program, style);
                }
                else
                {
                    OutlineGeometryPaint.silhouette(program);
                }
            }

            return new Prepared(mesh.on(surface.sheet()), true);
        }

        /* The whole box of the rectangle */
        RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);

        if (!plainUv)
        {
            OutlineGeometryPaint.noTexture(program);
        }

        OutlineFlatShell.Mesh whole = OutlineFlatShell.build(surface.quadXY(), surface.uvXY(), surface.growX(grow), surface.growY(grow), surface.growZ(grow), false, false, divisions, rim);

        remap(whole, sideMap, true);

        return new Prepared(whole.on(surface.sheet()), false);
    }

    private static void drawLayer(ShaderProgram program, boolean pack, MatrixStack drawStack, Matrix4f matrix, FlatMesh surface, OutlineFlatImage texture, boolean still, int light, OutlineGeometryStyle style, float opacity, float grow, float[] color, boolean rimAllowed, OutlineImmediateLayers.Space formSpace, int[] sideMap)
    {
        /* The option "Walls in flat parts": the sheet and the walls from the exact shape of the image, as the flat part of a mob has them */
        if (OutlineFlatWalls.eligible(style, texture, still) && formSpace == null && sideMap == null)
        {
            /* The normals are lit with the normal matrix of the stack, as the form and the shell are: a stack that has the camera in its position matrix (the editor) has it out of the normals */
            OutlineFlatWalls.draw(program, pack, matrix, new Matrix4f(drawStack.peek().getNormalMatrix()), surface, texture, light, style, opacity, grow, color);

            return;
        }

        boolean luminous = style.luminous();
        boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;

        /* Under a pack the program reads only the color of the vertices, so a gradient is given to them: the faces are cut into cells that carry it */
        OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
        boolean gradient = spread != null && spread.isVisible();
        Prepared prepared = prepare(program, pack, textured, hollow(opacity), style, surface, texture, still, grow, gradient ? GRADIENT_DIVISIONS : 1, rimAllowed, sideMap);
        OutlineFlatShell.Mesh mesh = prepared.mesh();

        if (pack && textured && prepared.silhouette())
        {
            /* The program of a pack multiplies the texture by the color of the vertices: the Texture mode asks for white, and the modes it cannot do (Add,
             * Screen, Mix) are the Multiply one */
            color = OutlineGeometryPaint.flat(style, opacity, true);

            if (color == null)
            {
                return;
            }
        }

        byte[] colors = null;

        /* The Faces mode through the program of a pack: the color of each side is on the vertices */
        float[] sideColors = pack && style.mode() == OutlineGeometryColorMode.FACES ? OutlineGeometryPaint.sides(style, opacity, textured) : null;

        if (pack && style.mode() == OutlineGeometryColorMode.FACES && sideColors == null)
        {
            return;
        }

        if (sideColors != null)
        {
            colors = new byte[mesh.count() * 4];

            for (int i = 0; i < mesh.count(); i++)
            {
                for (int channel = 0; channel < 4; channel++)
                {
                    colors[i * 4 + channel] = (byte) channel(sideColors[mesh.sides()[i] * 4 + channel]);
                }
            }
        }
        else if (gradient)
        {
            /* The mesh is in the space of the form already, so the row of the gradient is taken with no matrix between */
            Vector4f row = formSpace == null ? OutlineGradientPaint.row(spread, gradientBounds(surface.quadXY(), grow), new Matrix4f())
                : OutlineGradientPaint.row(spread, formSpace.bounds(grow), new Matrix4f(formSpace.toForm()).mul(matrix));

            colors = OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(spread, row, opacity, 1F, 1F, 1F, false, true), mesh.rest());
        }

        /* Under a pack whose program takes the emission boost, the layer blooms in its own color: the boost is its luminous base and its glow, and the tint of the
         * glow tints the layer (a gradient already has its colors) */
        float emission = pack ? OutlineGeometryRenderer.emissionOf(style, opacity) : 0F;
        boolean boosted = emission > 0F && PackEmission.supports(program);

        if (boosted && colors == null)
        {
            color = new float[] {color[0] * (style.glowTint() >> 16 & 255) / 255F, color[1] * (style.glowTint() >> 8 & 255) / 255F, color[2] * (style.glowTint() & 255) / 255F, color[3]};
        }

        /* A layer that is not luminous is lit like the form: the light it is drawn with and its normals; a luminous one ignores both */
        if (!pack)
        {
            OutlineGeometryPaint.lit(program, !luminous);
        }

        try (PackEmission boost = boosted ? new PackEmission(program, emission) : null)
        {
            emit(program, drawStack, matrix, surface.sheet(), mesh, colors, color, luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light, luminous);
        }
    }

    /** Draws the mesh in the space of the stack, with the colors of the vertices (or the one color), the light and, when it is lit, its normals. */
    private static void emit(ShaderProgram program, MatrixStack drawStack, Matrix4f matrix, GeometrySheet sheet, OutlineFlatShell.Mesh mesh, byte[] colors, float[] color, int vertexLight, boolean luminous)
    {
        BuiltBuffer built = buffer(drawStack, matrix, sheet, mesh, colors, color, vertexLight, luminous);

        if (built != null)
        {
            draw(program, sheet, built, luminous);
        }
    }

    /**
     * The mesh as a buffer of the vertex format the flat draws use, in the space of the stack; {@code null} when it has no triangle.
     *
     * @param sheet the one the mesh was put on, whose holes the vertices say their place in
     */
    static BuiltBuffer buffer(MatrixStack drawStack, Matrix4f matrix, GeometrySheet sheet, OutlineFlatShell.Mesh mesh, byte[] colors, float[] color, int vertexLight, boolean luminous)
    {
        /* A mirrored matrix turns the winding the other way: the shell turns with it */
        boolean mirrored = matrix.determinant() < 0F;
        boolean upNormals = OutlineGeometryPaint.upNormals(luminous);
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        Vector3f position = new Vector3f();

        for (int triangle = 0; triangle < mesh.count() / 3; triangle++)
        {
            for (int corner = 0; corner < 3; corner++)
            {
                int at = triangle * 3 + (mirrored ? 2 - corner : corner);

                position.set(mesh.vertices()[at * 3], mesh.vertices()[at * 3 + 1], mesh.vertices()[at * 3 + 2]);
                matrix.transformPosition(position);

                builder.vertex(position.x, position.y, position.z)
                    .color(colors == null ? channel(color[0]) : colors[at * 4] & 255, colors == null ? channel(color[1]) : colors[at * 4 + 1] & 255,
                        colors == null ? channel(color[2]) : colors[at * 4 + 2] & 255, colors == null ? channel(color[3]) : colors[at * 4 + 3] & 255)
                    .texture(mesh.texCoords()[at * 2], mesh.texCoords()[at * 2 + 1])
                    .overlay(sheet.spot(mesh.rest()[at * 3], mesh.rest()[at * 3 + 1], OutlineImmediateLayers.OVERLAY))
                    .light(vertexLight)
                    .normal(drawStack.peek().getNormalMatrix(), upNormals ? 0F : mesh.normals()[at * 3], upNormals ? 1F : mesh.normals()[at * 3 + 1], upNormals ? 0F : mesh.normals()[at * 3 + 2])
                    .next();
            }
        }

        return builder.endNullable();
    }

    private static void draw(ShaderProgram program, GeometrySheet sheet, BuiltBuffer built, boolean luminous)
    {
        RenderSystem.setShader(() -> program);

        /* A layer that is lit reads the lightmap in its program (the texture of the second slot, which the game sets up when its manager is turned on): without
         * it that texture is nothing and the outline is black */
        LightmapTextureManager manager = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();

        if (!luminous)
        {
            manager.enable();
        }

        boolean hidden = OutlineGeometryPaint.groupMask(program);

        /* A mask that is made just now draws with other programs: the one of the shell is set again */
        RenderSystem.setShader(() -> program);

        try
        {
            /* A framebuffer form being filled: the effect programs write (or darken) its second attachment and keep the alpha of the buffer (see FramebufferEmission) */
            FramebufferEmission.onProgram(program);
            ShellHoles.during(sheet, program, () -> BufferRenderer.drawWithGlobalProgram(built));
            FramebufferEmission.afterDraw();
        }
        finally
        {
            if (hidden)
            {
                OutlineGeometryPaint.groupMaskOff(program);
            }

            if (!luminous)
            {
                manager.disable();
            }
        }
    }

    private static int channel(float value)
    {
        return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
    }

    /**
     * Draws the image of a flat form, flat, into the silhouette of a group that is being made (see {@link OutlineGroupShells}): the texels it leaves transparent are not in it. The picking draw of
     * a flat form is not trusted for it, since with a shader pack it did not reach the mask; the quad is known here and drawn with the program the faces of a mob are drawn with.
     */
    public static void drawIntoMask(MatrixStack drawStack, FlatMesh surface, Texture texture)
    {
        drawIntoMask(drawStack, surface, texture == null ? 0 : texture.id);
    }

    /** The same for a texture of the game given by its GL id (0 for the whole rectangle). */
    public static void drawIntoMask(MatrixStack drawStack, FlatMesh surface, int texture)
    {
        OutlineMobMask.drawInto(List.of(maskPart(drawStack.peek().getPositionMatrix(), surface, texture)));
    }

    /** @return the image as a part of the silhouette of a group, where a matrix draws it */
    static OutlineMobMask.Part maskPart(Matrix4f matrix, FlatMesh whole, int texture)
    {
        FlatMesh surface = whole.outlined();

        List<Float> drawn = new ArrayList<>();
        List<Float> uvs = new ArrayList<>();
        List<Integer> spots = new ArrayList<>();
        Vector3f position = new Vector3f();

        surface.face(true, 1F, (quad) ->
        {
            for (int corner : FlatMesh.FRONT)
            {
                int at = corner * GeometrySheet.CORNER;

                matrix.transformPosition(position.set(quad[at], quad[at + 1], quad[at + 2]));
                drawn.addAll(List.of(position.x, position.y, position.z));
                uvs.addAll(List.of(surface.u(quad[at + 6], quad[at + 7]), surface.v(quad[at + 6], quad[at + 7])));
                spots.add(surface.sheet().spot(quad[at + 6], quad[at + 7], OutlineImmediateLayers.OVERLAY));
            }
        });

        int count = drawn.size() / 3;

        return new OutlineMobMask.Part(texture, CollectionUtils.toArray(drawn), CollectionUtils.toArray(uvs), new int[count], count, ShellHoles.of(surface.sheet(), spots.stream().mapToInt(Integer::intValue).toArray()));
    }

    /**
     * The glint of the modifiers over the outline of the form: the sheet and the walls of the layers drawn by the exact shape, and the sheet of the shell for the others, drawn with the
     * program the glint hands them (see {@link OutlineFlatWalls#glint}).
     */
    public static void glint(GlintTable table, Form form, MatrixStack drawStack, FlatMesh surface, Texture texture, boolean still, float opacity, int light, boolean inert)
    {
        glint(table, form, drawStack, surface, texture, still, opacity, light, inert, null);
    }

    /** @param space where the Form mapping of the glint is measured (see {@link FlatGlintSpace}), or {@code null} for the space of the stack */
    public static void glint(GlintTable table, Form form, MatrixStack drawStack, FlatMesh surface, Texture texture, boolean still, float opacity, int light, boolean inert, FlatGlintSpace space)
    {
        if (inert || table == null || table.isEmpty() || opacity <= 0F || texture == null)
        {
            return;
        }

        OutlineFlatWalls.glint(table, OutlineImmediateLayers.layersOf(form, false), drawStack, surface, OutlineFlatImage.of(texture), still, opacity, light, space);
    }

    /**
     * The luminous paints and the glows that a mask or a limb restricts, over the layers of the outline: each step of the plan is one pass of the modifier with the program of the effect, which
     * holds its masks (measured in the rectangle of the form), and the layers are drawn in it at full light. The unrestricted glow is already the glow of the layers ({@link #withFormGlow}).
     */
    private static void restricted(List<OutlineGeometryLayer> layers, ColorPassPlan plan, MatrixStack drawStack, FlatMesh whole, OutlineFlatImage texture, boolean still, float opacity)
    {
        if (plan == null || layers.isEmpty())
        {
            return;
        }

        FlatMesh surface = whole.outlined();

        boolean pack = BBSRendering.useIrisWorldEntityShader(true) && !FramebufferEmission.inFill() && OutlineGroupShells.packReadsMask();
        Supplier<ShaderProgram> program = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;
        Matrix4f matrix = new Matrix4f(drawStack.peek().getPositionMatrix());

        float reach = 0F;

        for (OutlineGeometryLayer layer : layers)
        {
            reach = Math.max(reach, layer.inflate() / 16F);
        }

        ColorBounds box = effectBounds(surface.quadXY(), reach);

        for (ColorPassPlan.Step step : plan.steps())
        {
            boolean glow = step.kind() == ColorPassPlan.Kind.GLOW && !(step.d() > 0F && step.masks().isEmpty() && step.limbs().isEmpty());

            /* A luminous paint under a pack would be lit again by it: the forms draw theirs after the frame */
            if (!(glow || step.kind() == ColorPassPlan.Kind.LUMINOUS) || !step.reaches(null) || step.d() == 0F || pack && step.kind() == ColorPassPlan.Kind.LUMINOUS)
            {
                continue;
            }

            ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), box, drawStack, program, new Color().set(1F, 1F, 1F, opacity), (selected, shade, light) ->
            {
                ShaderProgram shader = selected.get() == null ? BBSShaders.getOutlineGeometry() : selected.get();

                for (OutlineGeometryLayer layer : layers)
                {
                    if (layer.inflate() > 0F)
                    {
                        OutlineGeometryPaint.layer(layer.style(), () -> glowLayer(shader, drawStack, matrix, surface, texture, still, layer.style(), opacity, layer.inflate() / 16F, shade, false, 0xFFFFFF));
                    }
                }
            });
        }
    }

    /**
     * The glow of the layers: every distinct pair of intensity, radius and tint some layer asks for is one pass of the glow of the mod (the halo, captured
     * and added at the end of the frame, and the redraw of the shell at full brightness, or the darkening for a negative intensity), with only the layers
     * that ask for it. With the bloom of the pack the positive glow is the boost of the layer (see {@link #drawLayer}) and only the darkening is a pass.
     */
    private static void glow(List<OutlineGeometryLayer> layers, MatrixStack drawStack, Matrix4f matrix, FlatMesh surface, OutlineFlatImage texture, boolean still, float opacity, boolean pack, boolean rimAllowed)
    {
        boolean packEmission = pack && PackEmission.supports(GameRenderer.getRenderTypeEntityTranslucentCullProgram());
        Set<List<Object>> keys = new LinkedHashSet<>();
        Set<List<Object>> luminous = new LinkedHashSet<>();

        for (OutlineGeometryLayer layer : layers)
        {
            OutlineGeometryStyle style = layer.style();

            if (style.glow() != 0F && !(packEmission && style.glow() > 0F) && !(FramebufferEmission.filling() && style.glow() > 0F && OutlineGeometryPaint.varies(style, false)))
            {
                keys.add(List.of(style.glow(), style.glowRadius(), style.glowTint(), false));
            }

            /* Inside a framebuffer form with a second attachment a luminous layer emits as a glow of its base intensity, with no halo; first, so a negative glow darkens it after */
            if (FramebufferEmission.filling() && style.luminous() && !OutlineGeometryPaint.varies(style, false))
            {
                luminous.add(List.of(1F, 0F, style.glowTint(), true));
            }
        }

        luminous.addAll(keys);
        keys = luminous;

        for (List<Object> key : keys)
        {
            float intensity = (Float) key.get(0);
            float radius = (Float) key.get(1);
            int tint = (Integer) key.get(2);
            boolean base = (Boolean) key.get(3);
            ColorPassPlan.Step step = new ColorPassPlan.Step(ColorPassPlan.Kind.GLOW, 1F, 1F, 1F, intensity, radius, ColorPassPlan.TintMode.MULTIPLY, List.of());
            Supplier<ShaderProgram> program = pack ? GameRenderer::getRenderTypeEntityTranslucentCullProgram : VanillaFormColorPass.PLAIN;

            FramebufferEmission.emissionOnly(base);
            try
            {
                ModelSurfaceColorPass.renderAddedPasses(ColorPassPlan.of(step), gradientBounds(surface.quadXY(), 0F), drawStack, program, new Color().set(1F, 1F, 1F, opacity), (selected, shade, light) ->
                {
                    ShaderProgram shader = selected.get() == null ? BBSShaders.getOutlineGeometry() : selected.get();

                    for (OutlineGeometryLayer layer : layers)
                    {
                        OutlineGeometryStyle style = layer.style();

                        if (base ? style.luminous() && style.glowTint() == tint : style.glow() == intensity && style.glowRadius() == radius && style.glowTint() == tint)
                        {
                            OutlineGeometryPaint.layer(style, () -> glowLayer(shader, drawStack, matrix, surface, texture, still, style, opacity, layer.inflate() / 16F, shade, rimAllowed, style.glowTint()));
                        }
                    }
                });
            }
            finally
            {
                FramebufferEmission.emissionOnly(false);
            }
        }
    }

    /** One layer of a glow: its shell in the color of the layer times the tint of the glow and the brightness of the pass. */
    private static void glowLayer(ShaderProgram program, MatrixStack drawStack, Matrix4f matrix, FlatMesh surface, OutlineFlatImage texture, boolean still, OutlineGeometryStyle style, float opacity, float grow, Color shade, boolean rimAllowed, int tint)
    {
        float[] base = OutlineGeometryPaint.flat(style, opacity);

        if (base == null)
        {
            return;
        }

        OutlineFlatShell.Mesh mesh = prepare(program, true, false, hollow(opacity), null, surface, texture, still, grow, 1, rimAllowed, null).mesh();
        float tr = (tint >> 16 & 255) / 255F;
        float tg = (tint >> 8 & 255) / 255F;
        float tb = (tint & 255) / 255F;
        boolean exact = OutlineFlatWalls.eligible(style, texture, still);

        /* A glow asks for a color brighter than a vertex holds: the halo is captured in one draw with the brightness as the color of the program, and the
         * redraw (additive) in a pass for every unit of brightness */
        float factor = FlatQuadGlow.factor(shade);
        boolean capture = FlatQuadGlow.isCapturing();
        boolean single = capture || FramebufferEmission.filling() && program == BBSShaders.getSurfaceEmission(false);
        /* Inside a framebuffer form the glow is one pass with the whole brightness in the color of the program: the second attachment blends with "over", so the passes that add up in the world would replace each other */
        int passes = single ? 1 : FlatQuadGlow.passes(factor);

        float modulator = FlatQuadGlow.modulator(single, false, factor);

        if (modulator > 1F)
        {
            RenderSystem.setShaderColor(modulator, modulator, modulator, 1F);
        }

        try
        {
            for (int pass = 0; pass < passes; pass++)
            {
                Color weighted = single ? FlatQuadGlow.scaled(shade, factor) : FlatQuadGlow.pass(shade, factor, pass);
                float[] color = {base[0] * tr * weighted.r, base[1] * tg * weighted.g, base[2] * tb * weighted.b, base[3]};

                if (exact)
                {
                    /* The sheet and the walls are not in the shell: the glow is drawn from the same exact shape as the layer */
                    OutlineFlatWalls.redraw(program, matrix, surface, texture, opacity, grow, color);
                }
                else
                {
                    /* Inside a framebuffer form the redraw lies a little behind the plane of the forms (see FramebufferEmission#pull), as the layers it repeats do: at the plane it would pass the depth test over
                     * the forms that were drawn before it and are in front of its own */
                    if (FramebufferEmission.filling())
                    {
                        RenderSystem.enablePolygonOffset();
                        RenderSystem.polygonOffset(PUSH_SLOPE, -FramebufferEmission.pull(PUSH_UNITS));
                    }

                    emit(program, drawStack, matrix, surface.sheet(), mesh, null, color, LightmapTextureManager.MAX_LIGHT_COORDINATE, true);
                }
            }
        }
        finally
        {
            if (FramebufferEmission.filling())
            {
                RenderSystem.disablePolygonOffset();
                RenderSystem.polygonOffset(0F, 0F);
            }

            if (modulator > 1F)
            {
                RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            }
        }
    }
}
