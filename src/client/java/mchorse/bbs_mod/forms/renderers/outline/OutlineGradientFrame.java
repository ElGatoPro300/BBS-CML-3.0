package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.effects.color.render.ModelColorBounds;
import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Where the box of the model of a form is on the screen: its bottom and top center as (u, v) in 0 to 1, for a gradient of the Outline (Visual) to lie on the
 * form and not on the whole screen. The box is the one of the geometry of the model alone ({@link ModelColorBounds}), so the body parts that are
 * attached to the form do not make it taller. The matrices are the ones the mask program is given: the model view of the game times the matrix of
 * the stack, and the projection of the game.
 */
final class OutlineGradientFrame
{
    private OutlineGradientFrame()
    {}

    /**
     * @return 4 numbers (u, v of the bottom center of the box and u, v of its top center), or {@code null} when one is not in front of the camera (the
     *         gradient then takes the whole screen). The center line is used, not the corners: the corners spread with the perspective and would make
     *         the form look taller (or shifted) than it is; the gradient of Geometry runs along the height of the form, which is this line.
     */
    static float[] of(ModelInstance model, PoseStack stack)
    {
        ColorBounds box = ModelColorBounds.of(model.model);
        Matrix4f matrix = new Matrix4f(DrawLook.getProjection()).mul(RenderSystem.getModelViewMatrix()).mul(stack.last().pose());
        float[] ends = new float[4];
        Vector4f point = new Vector4f();
        float x = (float) ((box.minX() + box.maxX()) * 0.5D);
        float z = (float) ((box.minZ() + box.maxZ()) * 0.5D);

        for (int i = 0; i < 2; i++)
        {
            point.set(x, (float) (i == 0 ? box.minY() : box.maxY()), z, 1F);
            matrix.transform(point);

            if (!(point.w > 1.0E-3F))
            {
                return null;
            }

            ends[i * 2] = point.x / point.w * 0.5F + 0.5F;
            ends[i * 2 + 1] = point.y / point.w * 0.5F + 0.5F;
        }

        return ends;
    }
}
