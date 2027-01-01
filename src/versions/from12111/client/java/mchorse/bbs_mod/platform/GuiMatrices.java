package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The matrices of the interface, which is flat: what moves it goes through here and never asks for its depth. Since 1.21.6 they are of two
 * dimensions, and what is drawn in the interface with depth has a stack of its own ({@link #space}).
 */
public final class GuiMatrices
{
    private static final Map<GuiGraphicsExtractor, PoseStack> SPACES = new WeakHashMap<>();

    private GuiMatrices()
    {}

    public static void push(GuiGraphicsExtractor context)
    {
        context.pose().pushMatrix();
    }

    public static void pop(GuiGraphicsExtractor context)
    {
        context.pose().popMatrix();
    }

    public static void reset(GuiGraphicsExtractor context)
    {
        context.pose().identity();
    }

    public static void translate(GuiGraphicsExtractor context, float x, float y)
    {
        context.pose().translate(x, y);
    }

    public static void scale(GuiGraphicsExtractor context, float x, float y)
    {
        context.pose().scale(x, y);
    }

    /** @param angle in radians */
    public static void rotate(GuiGraphicsExtractor context, float angle)
    {
        context.pose().rotate(angle);
    }

    /** Applies a transform of the film, of which the interface has no depth: only its turn around the screen is seen. */
    public static void transform(GuiGraphicsExtractor context, Transform transform)
    {
        context.pose().translate(transform.translate.x, transform.translate.y);
        context.pose().rotate(transform.rotate.z);
        context.pose().scale(transform.scale.x, transform.scale.y);
    }

    public static Matrix4f matrix(GuiGraphicsExtractor context)
    {
        return MatrixStackUtils.guiDrawMatrix(context.pose());
    }

    /**
     * The stack of what has depth (the forms and the models of the previews). It does not carry the place of the interface: the one who draws
     * them puts it in the view.
     */
    public static PoseStack space(GuiGraphicsExtractor context)
    {
        return SPACES.computeIfAbsent(context, (key) -> new PoseStack());
    }
}
