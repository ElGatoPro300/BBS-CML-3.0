package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;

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

        OutlineImmediateLayers.run(layers, opacity, !replay, (program, grow, color, layer) -> drawLayer(program, pack, drawStack, matrix, quadXY, uvXY, texture, still, light, layer.style().luminous(), grow, color));
    }

    private static void drawLayer(ShaderProgram program, boolean pack, MatrixStack drawStack, Matrix4f matrix, float[] quadXY, float[] uvXY, Texture texture, boolean still, int light, boolean luminous, float grow, float[] color)
    {
        OutlineFlatShell.Mesh mesh = null;
        OutlineFlatField.Result silhouette = null;

        if (texture != null && OutlineFlatField.available())
        {
            float width = Math.max(quadXY[2] - quadXY[0], quadXY[6] - quadXY[4]);
            float texels = Math.abs(uvXY[2] - uvXY[0]) * texture.width;

            silhouette = width <= 0F ? null : OutlineFlatField.grow(texture, uvXY, texels / width, grow, still);
        }

        if (silhouette != null)
        {
            /* The box with the UV going on past the image, taken to the buffer of the silhouette, which is the image with a margin of the width */
            mesh = OutlineFlatShell.build(quadXY, uvXY, grow, Math.min(grow, SILHOUETTE_DEPTH), true, true);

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
                OutlineGeometryPaint.silhouette(program);
            }
        }
        else
        {
            /* The whole box of the rectangle */
            mesh = OutlineFlatShell.build(quadXY, uvXY, grow, false, false);

            if (pack)
            {
                RenderSystem.setShaderTexture(0, OutlineGeometryPaint.WHITE);
            }
            else
            {
                OutlineGeometryPaint.noTexture(program);
            }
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
                    .color(color[0], color[1], color[2], color[3])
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
