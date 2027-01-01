package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.PoseStack;

/** What is asked to the stacks of matrices. */
public final class PoseStacks
{
    private PoseStacks()
    {}

    /** Whether nothing is pushed over the first matrix. */
    public static boolean isBase(PoseStack stack)
    {
        return stack.isEmpty();
    }
}
