package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.window.MeshMode;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Editor-only camera body and a short field-of-view pyramid.
 */
public final class FreeCameraMarker
{
    /** Closer than this the marker would be drawn over the whole view. */
    private static final double NEAREST = 0.5D;

    private FreeCameraMarker()
    {}

    static void render(SceneContext context, Position pose, float aspect)
    {
        render(context, pose, aspect, 0xff66e6ff);
    }

    public static void render(SceneContext context, Position pose, float aspect, int color)
    {
        if (SceneRenderBackend.cameraPosition(context.camera()).squaredDistanceTo(pose.point.x, pose.point.y, pose.point.z) < NEAREST * NEAREST)
        {
            return;
        }

        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        MatrixStack stack = context.matrixStack();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);
        stack.push();

        try (RenderPassState state = new RenderPassState())
        {
            stack.translate(pose.point.x - SceneRenderBackend.cameraPosition(context.camera()).x,
                pose.point.y - SceneRenderBackend.cameraPosition(context.camera()).y,
                pose.point.z - SceneRenderBackend.cameraPosition(context.camera()).z);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw() - 180F));
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-camera.getPitch()));
            stack.multiply(RotationAxis.NEGATIVE_Z.rotationDegrees(pose.angle.roll));
            RenderBackend.enableDepthTest();
            RenderBackend.colorShader();

            BufferBuilder builder = RenderBackend.begin(MeshMode.TRIANGLES, VertexFormats.POSITION_COLOR);

            Draw.fillBox(builder, stack, -0.16F, -0.1F, -0.12F, 0.16F, 0.1F, 0.14F, red * 0.5F, green * 0.7F, blue * 0.8F, 1F);
            Draw.fillBox(builder, stack, -0.08F, -0.06F, -0.22F, 0.08F, 0.06F, -0.12F, red, green, blue, 1F);

            float distance = 1.2F;
            float h = (float) Math.tan(Math.toRadians(pose.angle.fov) / 2D) * distance;
            float w = h * aspect;

            for (int x : new int[] {-1, 1})
            {
                for (int y : new int[] {-1, 1})
                {
                    segment(builder, stack, 0F, 0F, -0.22F, x * w, y * h, -distance, color);
                }
            }

            segment(builder, stack, -w, -h, -distance, w, -h, -distance, color);
            segment(builder, stack, -w, h, -distance, w, h, -distance, color);
            segment(builder, stack, -w, -h, -distance, -w, h, -distance, color);
            segment(builder, stack, w, -h, -distance, w, h, -distance, color);
            RenderBackend.drawColorBuffer(builder, MeshMode.TRIANGLES);
        }
        finally
        {
            stack.pop();
        }
    }

    /** Draws what is in focus: a cross and the frame of the picture at that distance. */
    public static void renderFocus(SceneContext context, Position pose, float aspect, float distance, int color)
    {
        MatrixStack stack = context.matrixStack();
        SceneViewCamera camera = new SceneViewCamera();

        camera.configure(pose);
        stack.push();

        try (RenderPassState state = new RenderPassState())
        {
            stack.translate(pose.point.x - SceneRenderBackend.cameraPosition(context.camera()).x,
                pose.point.y - SceneRenderBackend.cameraPosition(context.camera()).y,
                pose.point.z - SceneRenderBackend.cameraPosition(context.camera()).z);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw() - 180F));
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-camera.getPitch()));
            stack.multiply(RotationAxis.NEGATIVE_Z.rotationDegrees(pose.angle.roll));
            RenderBackend.enableDepthTest();
            RenderBackend.colorShader();

            BufferBuilder builder = RenderBackend.begin(MeshMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            float h = (float) Math.tan(Math.toRadians(pose.angle.fov) / 2D) * distance;
            float w = h * aspect;
            float cross = Math.min(h, w) * 0.15F;

            segment(builder, stack, 0F, 0F, 0F, 0F, 0F, -distance, color);
            segment(builder, stack, -cross, 0F, -distance, cross, 0F, -distance, color);
            segment(builder, stack, 0F, -cross, -distance, 0F, cross, -distance, color);
            segment(builder, stack, -w, -h, -distance, w, -h, -distance, color);
            segment(builder, stack, -w, h, -distance, w, h, -distance, color);
            segment(builder, stack, -w, -h, -distance, -w, h, -distance, color);
            segment(builder, stack, w, -h, -distance, w, h, -distance, color);
            RenderBackend.drawColorBuffer(builder, MeshMode.TRIANGLES);
        }
        finally
        {
            stack.pop();
        }
    }

    private static void segment(
        BufferBuilder builder,
        MatrixStack stack,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        int color)
    {
        Vector3f direction = new Vector3f(x2 - x1, y2 - y1, z2 - z1);
        float length = direction.length();

        if (length < 0.0001F)
        {
            return;
        }

        stack.push();
        stack.translate(x1, y1, z1);
        stack.multiply(new Quaternionf().rotationTo(new Vector3f(0F, 0F, 1F), direction.div(length)));
        Draw.fillBox(builder, stack, -0.004F, -0.004F, 0F, 0.004F, 0.004F, length,
            (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F, 1F);
        stack.pop();
    }
}
