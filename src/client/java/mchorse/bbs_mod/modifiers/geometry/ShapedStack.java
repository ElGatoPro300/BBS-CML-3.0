package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

/**
 * The stack of a form that a geometry modifier changes as one thing, which knows what part of it is the modifier: a shell around the form has to be as thick as
 * without it. The copies that wait in a queue know it too.
 */
public final class ShapedStack extends MatrixStack
{
    private final Matrix4f stretch;

    /** @return a stack at the place of another one, which also knows what a geometry modifier did if the other one does */
    public static MatrixStack copyOf(MatrixStack stack)
    {
        return of(stack, stretchOf(stack));
    }

    /**
     * @param stretch what a geometry modifier did, which the stack has already, in the space it started in; {@code null} for nothing
     * @return a stack at the place of another one
     */
    public static MatrixStack of(MatrixStack stack, Matrix4f stretch)
    {
        MatrixStack copy = stretch == null ? new MatrixStack() : new ShapedStack(stretch);

        copy.peek().getPositionMatrix().set(stack.peek().getPositionMatrix());
        copy.peek().getNormalMatrix().set(stack.peek().getNormalMatrix());

        return copy;
    }

    /** @return what a geometry modifier did to a stack, or {@code null} */
    public static Matrix4f stretchOf(MatrixStack stack)
    {
        return stack instanceof ShapedStack shaped ? shaped.stretch : null;
    }

    /**
     * @param box      what the shell goes around, in the space of the stack
     * @param distance how far from it the shell is, in blocks
     * @return the stack to draw the shell with: the same one when no geometry modifier did anything
     */
    public static MatrixStack around(MatrixStack stack, AABB box, float distance)
    {
        Matrix4f stretch = stretchOf(stack);

        if (stretch == null || box == null)
        {
            return stack;
        }

        Matrix4f drawn = stack.peek().getPositionMatrix();
        Matrix4f posed = new Matrix4f(stretch).invert().mul(drawn);
        Matrix4f shell = new Matrix4f(posed).mul(new GroupShape(new Matrix4f(posed).invert().mul(drawn), null).around(box, distance).position());
        MatrixStack around = copyOf(stack);

        if (shell.isFinite())
        {
            around.peek().getPositionMatrix().set(shell);
        }

        return around;
    }

    private ShapedStack(Matrix4f stretch)
    {
        this.stretch = stretch;
        /* So it knows that its normals do not keep their length; the matrices themselves are set after */
        this.multiplyPositionMatrix(stretch);
    }
}
