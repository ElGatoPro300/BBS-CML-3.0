package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryLayer;
import mchorse.bbs_mod.resources.Link;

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
    private OutlineFlatPass()
    {}

    /**
     * @param drawStack the stack of the draw, with the matrix of the rectangle (already turned to the camera for a billboard)
     * @param quadXY    the corners of the rectangle: top left, top right, bottom left, bottom right
     * @param uvXY      the UV of the same corners
     * @param texture   the image of the form when it does not change (the shell is then cut to its opaque texels), or {@code null} for the whole box
     * @param opacity   the opacity the form is drawn with
     * @param inert     whether the draw is a picking pass or a preview: nothing is drawn
     */
    public static void draw(Form form, MatrixStack drawStack, float[] quadXY, float[] uvXY, Link texture, float opacity, boolean inert)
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

        OutlineImmediateLayers.run(layers, opacity, !replay, (program, grow, color) -> drawLayer(program, matrix, quadXY, uvXY, texture, grow, color));
    }

    private static void drawLayer(ShaderProgram program, Matrix4f matrix, float[] quadXY, float[] uvXY, Link texture, float grow, float[] color)
    {
        /* Cut to the opaque texels of the image when it can be; otherwise the whole box of the rectangle */
        OutlineFlatShell.Mesh mesh = OutlineFlatClip.mesh(texture, quadXY, uvXY, grow);

        if (mesh == null)
        {
            mesh = OutlineFlatShell.build(quadXY, uvXY, grow, false, false);
        }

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
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                    .normal(0F, 1F, 0F);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.setShader(() -> program);
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }
}
