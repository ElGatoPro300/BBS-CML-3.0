package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/** Where the interface is drawn. */
public final class GuiMatrices
{
    private GuiMatrices()
    {}

    public static void push(GuiGraphicsExtractor context)
    {
        context.pose().pushPose();
    }

    public static void pop(GuiGraphicsExtractor context)
    {
        context.pose().popPose();
    }

    public static void reset(GuiGraphicsExtractor context)
    {
        context.pose().setIdentity();
    }

    public static void translate(GuiGraphicsExtractor context, float x, float y)
    {
        context.pose().translate(x, y, 0F);
    }

    public static void scale(GuiGraphicsExtractor context, float x, float y)
    {
        context.pose().scale(x, y, 1F);
    }

    /** @param angle in radians */
    public static void rotate(GuiGraphicsExtractor context, float angle)
    {
        context.pose().mulPose(Axis.ZP.rotation(angle));
    }

    public static void transform(GuiGraphicsExtractor context, Transform transform)
    {
        MatrixStackUtils.applyTransform(context.pose(), transform);
    }

    /** @return where it is drawn now, to read it only */
    public static Matrix4f matrix(GuiGraphicsExtractor context)
    {
        return context.pose().last().pose();
    }

    /** @return the matrices for something with depth, like a model */
    public static PoseStack space(GuiGraphicsExtractor context)
    {
        return context.pose();
    }
}
