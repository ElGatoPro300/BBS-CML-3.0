package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.settings.values.ui.ValueDebugElement;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.List;

/**
 * Flat marks and thin lines over a model, turned to the camera and as big on the screen whatever the zoom is, as the ones of
 * an editor: they never cover what they are on. Sizes are in pixels of a window {@link #WINDOW} pixels high.
 */
public final class ScreenMarks
{
    private static final float WINDOW = 540F;
    private static final float OUTLINE = 1F;
    private static final int OUTLINE_COLOR = 0x101010;
    private static final int ROUND = 20;

    private final BufferBuilder builder;
    private final Matrix4f matrix;
    private final Matrix4f view;
    private final Matrix4f projection;
    /** What moves one unit to the right and up in front of the camera, in the space of the stack. */
    private final Vector3f right;
    private final Vector3f up;
    private final float pixel;
    private final float limit;
    private final boolean outline;
    private final float alpha;

    private static int getViewportHeight()
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer viewport = stack.mallocInt(4);

            GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

            return viewport.get(3);
        }
    }

    /**
     * @param limit   the biggest radius of a mark in the space of the stack, so a small picture of the model is not covered
     * @param outline whether the marks have a dark border
     */
    public ScreenMarks(BufferBuilder builder, MatrixStack stack, float limit, float alpha, boolean outline)
    {
        this.builder = builder;
        this.matrix = stack.peek().getPositionMatrix();
        this.view = new Matrix4f(BBSRendering.getModelViewMatrix()).mul(this.matrix);
        this.projection = BBSRendering.getProjectionMatrix();

        Matrix4f back = new Matrix4f(this.view).invert();

        this.right = back.transformDirection(new Vector3f(1F, 0F, 0F));
        this.up = back.transformDirection(new Vector3f(0F, 1F, 0F));

        float window = MinecraftClient.getInstance().getWindow().getFramebufferHeight() / WINDOW;

        this.pixel = window * 2F / (Math.abs(this.projection.m11()) * Math.max(1, getViewportHeight()));
        this.limit = limit * this.view.transformDirection(new Vector3f(0F, 1F, 0F)).length();
        this.alpha = alpha;
        this.outline = outline;
    }

    private ScreenMarks(ScreenMarks marks, float alpha)
    {
        this.builder = marks.builder;
        this.matrix = marks.matrix;
        this.view = marks.view;
        this.projection = marks.projection;
        this.right = marks.right;
        this.up = marks.up;
        this.pixel = marks.pixel;
        this.limit = marks.limit;
        this.outline = marks.outline;
        this.alpha = alpha;
    }

    /** The same ones, seen less. */
    public ScreenMarks faded(float amount)
    {
        return new ScreenMarks(this, this.alpha * amount);
    }

    /** How far a point is for the perspective, or 0 when it is behind the camera. */
    private float getDepth(Vector3f place)
    {
        Vector3f seen = this.view.transformPosition(new Vector3f(place));

        return Math.max(0F, this.projection.m23() * seen.z + this.projection.m33());
    }

    private Vector3f at(Vector3f place, float x, float y)
    {
        return new Vector3f(place).fma(x, this.right).fma(y, this.up);
    }

    public void mark(ValueDebugElement element, Vector3f place)
    {
        this.mark(element.size.get(), element.shape.get(), element.color.get(), place);
    }

    public void mark(float size, int shape, int color, Vector3f place)
    {
        float depth = this.getDepth(place);
        float radius = Math.min(size * this.pixel * depth, this.limit);
        float outline = Math.min(OUTLINE * this.pixel * depth, radius * 0.4F);

        if (depth <= 0F)
        {
            return;
        }

        if (shape == ValueDebugElement.SHAPE_CROSS)
        {
            if (this.outline)
            {
                this.cross(place, radius + outline, radius * 0.3F + outline, OUTLINE_COLOR);
            }

            this.cross(place, radius, radius * 0.3F, color);
        }
        else if (shape == ValueDebugElement.SHAPE_RING)
        {
            if (this.outline)
            {
                this.polygon(place, radius + outline, radius * 0.6F - outline, ROUND, 0F, OUTLINE_COLOR);
            }

            this.polygon(place, radius, radius * 0.6F, ROUND, 0F, color);
        }
        else
        {
            int sides = shape == ValueDebugElement.SHAPE_SPHERE ? ROUND : 4;
            float turn = shape == ValueDebugElement.SHAPE_CUBE ? MathUtils.PI / 4F : 0F;

            if (this.outline)
            {
                this.polygon(place, radius + outline, 0F, sides, turn, OUTLINE_COLOR);
            }

            this.polygon(place, radius, 0F, sides, turn, color);
        }
    }

    /** A disc easy to click with the color a pick is read by. */
    public void pick(Vector3f place, float pixels, int index)
    {
        float radius = Math.min(pixels * this.pixel * this.getDepth(place), this.limit * 2F);

        this.polygon(place, radius, 0F, ROUND, 0F, (index & 0xFF) << 16 | index & 0xFF00 | index >> 16 & 0xFF);
    }

    public void lines(List<Vector3f> points, float pixels, int color)
    {
        for (int i = 0; i < points.size() - 1; i++)
        {
            this.line(points.get(i), points.get(i + 1), pixels, color);
        }
    }

    public void dashes(Vector3f from, Vector3f to, float pixels, float dash, int color)
    {
        int count = Math.max(1, Math.round(from.distance(to) / dash)) | 1;

        for (int i = 0; i < count; i += 2)
        {
            this.line(new Vector3f(from).lerp(to, i / (float) count), new Vector3f(from).lerp(to, (i + 1F) / count), pixels, color);
        }
    }

    public void line(Vector3f from, Vector3f to, float pixels, int color)
    {
        float near = this.getDepth(from);
        float far = this.getDepth(to);

        if (near <= 0F || far <= 0F)
        {
            return;
        }

        Vector2f way = this.project(to, far).sub(this.project(from, near));

        if (way.lengthSquared() < 1.0e-12F)
        {
            return;
        }

        way.normalize(pixels * this.pixel * 0.5F);

        float x = -way.y;
        float y = way.x;

        this.quad(this.at(from, x * near, y * near), this.at(from, -x * near, -y * near), this.at(to, -x * far, -y * far), this.at(to, x * far, y * far), color);
    }

    private Vector2f project(Vector3f place, float depth)
    {
        Vector3f seen = this.view.transformPosition(new Vector3f(place));

        return new Vector2f(seen.x / depth, seen.y / depth);
    }

    private void cross(Vector3f place, float length, float width, int color)
    {
        this.quad(this.at(place, -length, -width), this.at(place, length, -width), this.at(place, length, width), this.at(place, -length, width), color);
        this.quad(this.at(place, -width, -length), this.at(place, width, -length), this.at(place, width, length), this.at(place, -width, length), color);
    }

    /** @param hole the radius of what is left empty */
    private void polygon(Vector3f place, float radius, float hole, int sides, float turn, int color)
    {
        for (int i = 0; i < sides; i++)
        {
            float first = turn + MathUtils.PI * 2F * i / sides;
            float second = turn + MathUtils.PI * 2F * (i + 1) / sides;
            float x1 = (float) Math.cos(first);
            float y1 = (float) Math.sin(first);
            float x2 = (float) Math.cos(second);
            float y2 = (float) Math.sin(second);

            this.quad(this.at(place, x1 * hole, y1 * hole), this.at(place, x1 * radius, y1 * radius), this.at(place, x2 * radius, y2 * radius), this.at(place, x2 * hole, y2 * hole), color);
        }
    }

    private void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color)
    {
        this.vertex(a, color);
        this.vertex(b, color);
        this.vertex(c, color);
        this.vertex(a, color);
        this.vertex(c, color);
        this.vertex(d, color);
    }

    private void vertex(Vector3f place, int color)
    {
        this.builder.vertex(this.matrix, place.x, place.y, place.z).color(Colors.getR(color), Colors.getG(color), Colors.getB(color), this.alpha);
    }
}
