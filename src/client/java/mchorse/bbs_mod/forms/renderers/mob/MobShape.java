package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the geometry modifiers do to a mob in one draw. When it is the same for all of the mob it is already in the stack it is drawn with, so everything
 * its renderer draws takes it; if not, each cube takes the one of its bone ({@code ModelPartMixin}). It goes with the draws that wait in a queue.
 *
 * @param whole the matrix that is in the stack, or {@code null}
 * @param bones the matrix of each bone, in the space of the root of the form; only when there is no whole one
 */
public record MobShape(Matrix4f whole, Map<String, Matrix4f> bones)
{
    /** The draw in course: its shape, and the way to the root of the form and back. */
    private record Scope(MobShape shape, Matrix4f root, Matrix4f back)
    {}

    private static Scope current;

    /** @return what is done to a mob, or {@code null} for nothing */
    public static MobShape of(FormGeometry geometry, Collection<String> bones)
    {
        Matrix4f whole = geometry.whole();
        Map<String, Matrix4f> each = new HashMap<>();

        for (String bone : whole == null ? bones : List.<String>of())
        {
            Matrix4f matrix = geometry.bone(bone);

            if (matrix != null)
            {
                each.put(bone, matrix);
            }
        }

        return whole == null && each.isEmpty() ? null : new MobShape(whole, each);
    }

    /**
     * Runs a draw of the mob with a shape; the one before is put back after.
     *
     * @param shape {@code null} for none
     * @param root  the stack of the form, before anything of the mob
     */
    public static void during(MobShape shape, Matrix4f root, Runnable draw)
    {
        Scope previous = current;

        current = shape == null ? null : new Scope(shape, new Matrix4f(root), new Matrix4f(root).invert());

        try
        {
            draw.run();
        }
        finally
        {
            current = previous;
        }
    }

    /**
     * @param part a part of the mob, or {@code null} for an item it holds
     * @return what is done to it, in the space the stack started in, or {@code null}
     */
    public static Matrix4f stretch(ModelPart part)
    {
        String bone = current == null ? null : MobPoseRenderContext.limbOf(part);
        Matrix4f matrix = current == null ? null : current.shape.whole != null ? current.shape.whole : current.shape.bones.get(bone);

        return matrix == null ? null : new Matrix4f(current.root).mul(matrix).mul(current.back);
    }

    /** @return the place a part is drawn at, as the shape leaves it */
    public static MatrixStack.Entry place(ModelPart part, MatrixStack.Entry entry)
    {
        Matrix4f stretch = isInStack() ? null : stretch(part);

        if (stretch == null)
        {
            return entry;
        }

        MatrixStack stack = new MatrixStack();

        stack.peek().getPositionMatrix().set(entry.getPositionMatrix());
        stack.peek().getNormalMatrix().set(entry.getNormalMatrix());
        MatrixStackUtils.stretch(stack, stretch);

        return stack.peek();
    }

    /** Draws an item the mob holds with the shape of the bone that holds it. */
    public static void item(MatrixStack stack, Runnable draw)
    {
        Matrix4f stretch = isInStack() ? null : stretch(null);

        if (stretch == null)
        {
            draw.run();

            return;
        }

        stack.push();
        MatrixStackUtils.stretch(stack, stretch);

        try
        {
            /* The parts of a shield or a trident go with the item */
            during(null, stack.peek().getPositionMatrix(), draw);
        }
        finally
        {
            stack.pop();
        }
    }

    private static boolean isInStack()
    {
        return current == null || current.shape.whole != null;
    }
}
