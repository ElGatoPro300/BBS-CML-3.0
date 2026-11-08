package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGradient;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineTextureMode;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.List;

/**
 * The Outline (Geometry) of a form that is a rectangle (a billboard, an image, a video, a framebuffer): the shell of each layer is the box of the
 * rectangle ({@link OutlineFlatShell}), drawn in the space of the draw. It goes <b>before</b> the body, in the same draw: the body is drawn over it,
 * so only the rim past the edges and, seen from the side, the thickness of the box show. The same draw is the one a soft queue replays, so the shell
 * follows the form into the queue and leaves depth alone there.
 *
 * <p>Limits of this first version: the color of the layer is solid (or the color mode of the layer without a texture); the shell is the whole box of
 * the rectangle, not cut to the opaque pixels of the image, so a sprite with transparent corners shows the shell behind them; and the glow, the halo
 * and the paint modes are not made yet.</p>
 */
public final class OutlineFlatPass
{
    /** How far the shell stands behind the plane when it is cut by the silhouette of the image: a thin slab, so the alpha does not drift away from the image. */
    private static final float SILHOUETTE_DEPTH = 1F / 256F;

    /** How many cells a side of a face is cut into when a gradient is given to the vertices. */
    private static final int GRADIENT_DIVISIONS = 16;

    private OutlineFlatPass()
    {}

    /**
     * @param drawStack the stack of the draw, with the matrix of the rectangle (already turned to the camera for a billboard)
     * @param quadXY    the corners of the rectangle: top left, top right, bottom left, bottom right
     * @param uvXY      the UV of the same corners
     * @param texture   the texels the form draws now (an image, a frame of a video, a framebuffer): the shell is cut to their silhouette grown by the
     *                  width, found with two passes over a small buffer, or {@code null} for the whole box
     * @param image     the image of the form when it does not change: the shell is cut to its opaque rectangles when the passes cannot be made
     * @param light     the light the form is drawn with, which a layer that is not luminous is lit by
     * @param opacity   the opacity the form is drawn with
     * @param inert     whether the draw is a picking pass or a preview: nothing is drawn
     */
    public static void draw(Form form, MatrixStack drawStack, float[] quadXY, float[] uvXY, Texture texture, boolean still, int light, float opacity, boolean inert)
    {
        if (inert || opacity <= 0F)
        {
            return;
        }

        List<OutlineGeometryLayer> layers = OutlineImmediateLayers.layersOf(form, false);

        if (layers.isEmpty())
        {
            return;
        }

        /* A draw replayed from a queue leaves depth to the order of the queue */
        boolean replay = BBSModClient.getSoftTransparency().getQueue().isFlushing() || BBSModClient.getSoftTransparency().getPostComposite().isFlushing();
        Matrix4f matrix = new Matrix4f(drawStack.peek().getPositionMatrix());
        boolean pack = BBSRendering.useIrisWorldEntityShader(true);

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
                return gradientBounds(quadXY, grow);
            }
        };

        OutlineImmediateLayers.run(layers, opacity, !replay, space, (program, grow, color, layer) -> drawLayer(program, pack, drawStack, matrix, quadXY, uvXY, texture, still, light, layer.style(), opacity, grow, color));
    }

    /** The box of the rectangle grown by the width, with a little depth: what the coordinate of the gradient is measured in. */
    private static ColorBounds gradientBounds(float[] quadXY, float grow)
    {
        double minX = Math.min(Math.min(quadXY[0], quadXY[2]), Math.min(quadXY[4], quadXY[6])) - grow;
        double maxX = Math.max(Math.max(quadXY[0], quadXY[2]), Math.max(quadXY[4], quadXY[6])) + grow;
        double minY = Math.min(Math.min(quadXY[1], quadXY[3]), Math.min(quadXY[5], quadXY[7])) - grow;
        double maxY = Math.max(Math.max(quadXY[1], quadXY[3]), Math.max(quadXY[5], quadXY[7])) + grow;

        return new ColorBounds(minX, minY, -grow, maxX, maxY, grow);
    }

    private static void drawLayer(ShaderProgram program, boolean pack, MatrixStack drawStack, Matrix4f matrix, float[] quadXY, float[] uvXY, Texture texture, boolean still, int light, OutlineGeometryStyle style, float opacity, float grow, float[] color)
    {
        boolean luminous = style.luminous();
        boolean textured = style.textureMode() != OutlineTextureMode.REPLACE;

        /* Under a pack the program reads only the color of the vertices, so a gradient is given to them: the faces are cut into cells that carry it */
        OutlineGradient spread = pack ? style.asGradient(OutlineGeometryPaint.clock(style)) : null;
        boolean gradient = spread != null && spread.isVisible();
        int divisions = gradient ? GRADIENT_DIVISIONS : 1;
        OutlineFlatShell.Mesh mesh = null;
        OutlineFlatField.Result silhouette = null;

        if (texture != null && OutlineFlatField.available())
        {
            float width = Math.max(quadXY[2] - quadXY[0], quadXY[6] - quadXY[4]);
            float texels = Math.abs(uvXY[2] - uvXY[0]) * texture.width;

            silhouette = width <= 0F ? null : OutlineFlatField.grow(texture, uvXY, texels / width, grow, still, textured);
        }

        if (silhouette != null)
        {
            /* The box with the UV going on past the image, taken to the buffer of the silhouette, which is the image with a margin of the width */
            mesh = OutlineFlatShell.build(quadXY, uvXY, grow, Math.min(grow, SILHOUETTE_DEPTH), true, true, divisions);

            OutlineFlatField.Result result = silhouette;

            for (int i = 0; i < mesh.count(); i++)
            {
                /* The own program reads the side of the face from the u (twice the side is added); the program of a pack reads it as it is */
                mesh.texCoords()[i * 2] = result.u(mesh.texCoords()[i * 2]) + (pack ? 0F : 2F * mesh.sides()[i]);
                mesh.texCoords()[i * 2 + 1] = result.v(mesh.texCoords()[i * 2 + 1]);
            }

            RenderSystem.setShaderTexture(0, result.texture());

            if (!pack)
            {
                if (textured)
                {
                    OutlineGeometryPaint.silhouette(program, style);
                }
                else
                {
                    OutlineGeometryPaint.silhouette(program);
                }
            }
            else if (textured)
            {
                /* The program of a pack multiplies the texture by the color of the vertices: the Texture mode asks for white, and the modes it cannot do (Add,
                 * Screen, Mix) are the Multiply one */
                color = OutlineGeometryPaint.flat(style, opacity, true);

                if (color == null)
                {
                    return;
                }
            }
        }
        else
        {
            /* The whole box of the rectangle */
            mesh = OutlineFlatShell.build(quadXY, uvXY, grow, grow, false, false, divisions);

            if (pack)
            {
                RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
            else
            {
                OutlineGeometryPaint.noTexture(program);
            }
        }

        byte[] colors = null;

        if (gradient)
        {
            /* The mesh is in the space of the form already, so the row of the gradient is taken with no matrix between */
            Vector4f row = OutlineGradientPaint.row(spread, gradientBounds(quadXY, grow), new Matrix4f());

            colors = OutlineGradientPaint.vertexColors(new OutlineGradientPaint.Vertices(spread, row, opacity, 1F, 1F, 1F, false, true), mesh.vertices());
        }

        /* A layer that is not luminous is lit like the form: the light it is drawn with and its normals; a luminous one ignores both */
        if (!pack)
        {
            OutlineGeometryPaint.lit(program, !luminous);
        }

        int vertexLight = luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
        Vector3f normal = new Vector3f();

        /* A mirrored matrix turns the winding the other way: the shell turns with it */
        boolean mirrored = matrix.determinant() < 0F;
        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        Vector3f position = new Vector3f();

        for (int triangle = 0; triangle < mesh.count() / 3; triangle++)
        {
            for (int corner = 0; corner < 3; corner++)
            {
                int at = triangle * 3 + (mirrored ? 2 - corner : corner);

                position.set(mesh.vertices()[at * 3], mesh.vertices()[at * 3 + 1], mesh.vertices()[at * 3 + 2]);
                matrix.transformPosition(position);

                builder.vertex(position.x, position.y, position.z)
                    .color(colors == null ? (int) (color[0] * 255F + 0.5F) : colors[at * 4] & 255, colors == null ? (int) (color[1] * 255F + 0.5F) : colors[at * 4 + 1] & 255,
                        colors == null ? (int) (color[2] * 255F + 0.5F) : colors[at * 4 + 2] & 255, colors == null ? (int) (color[3] * 255F + 0.5F) : colors[at * 4 + 3] & 255)
                    .texture(mesh.texCoords()[at * 2], mesh.texCoords()[at * 2 + 1])
                    .overlay(OutlineImmediateLayers.OVERLAY)
                    .light(vertexLight)
                    .normal(drawStack.peek(), luminous ? 0F : mesh.normals()[at * 3], luminous ? 1F : mesh.normals()[at * 3 + 1], luminous ? 0F : mesh.normals()[at * 3 + 2]);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.setShader(() -> program);

            /* A layer that is lit reads the lightmap in its program (the texture of the second slot, which the game sets up when its manager is turned on): without
             * it that texture is nothing and the outline is black */
            LightmapTextureManager manager = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();

            if (!luminous)
            {
                manager.enable();
            }

            try
            {
                BufferRenderer.drawWithGlobalProgram(built);
            }
            finally
            {
                if (!luminous)
                {
                    manager.disable();
                }
            }
        }
    }
}
