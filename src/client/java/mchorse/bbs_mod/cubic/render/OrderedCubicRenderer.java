package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

/** Evaluates the rig in tree order and draws its geometry in material layer order. */
final class OrderedCubicRenderer
{
    private static final float MIN_VISIBLE_ALPHA = 0.001F;
    private static final float DEPTH_MASK_MAX_ALPHA = 0.05F;

    private final Matrix4f[] positions;
    private final Matrix3f[] normals;

    private OrderedCubicRenderer(int size)
    {
        this.positions = new Matrix4f[size];
        this.normals = new Matrix3f[size];
    }

    static boolean render(ICubicRenderer processor, BufferBuilder builder, MatrixStack stack, Model model, ModelRenderOrder order)
    {
        OrderedCubicRenderer frames = new OrderedCubicRenderer(model.getOrderedGroups().size());
        boolean picking = processor instanceof CubicCubeRenderer cubeRenderer && cubeRenderer.stencilMap != null;

        for (ModelGroup group : model.topGroups)
        {
            frames.capture(processor, stack, group);
        }

        stack.push();

        try
        {
            for (ModelGroup group : order.getRenderOrder())
            {
                if (!group.visible)
                {
                    continue;
                }

                if (!picking && group.color.a <= MIN_VISIBLE_ALPHA)
                {
                    continue;
                }

                stack.peek().getPositionMatrix().set(frames.positions[group.index]);
                stack.peek().getNormalMatrix().set(frames.normals[group.index]);

                /* Mine-imator depth-mask cutout bones (e.g. color_alpha = 0.01 at depth < 0) punch eye/mouth sockets
                 * into the depth buffer without tinting color; boost alpha under colorMask(false) so vanilla/Iris
                 * alpha-test shaders (>= 0.1) do not discard the depth mask. */
                if (!picking && builder == null && group.color.a <= DEPTH_MASK_MAX_ALPHA)
                {
                    float savedAlpha = group.color.a;

                    RenderSystem.colorMask(false, false, false, false);
                    group.color.a = 1F;

                    try
                    {
                        if (processor.renderGroup(null, stack, group, model))
                        {
                            return true;
                        }
                    }
                    finally
                    {
                        group.color.a = savedAlpha;
                        RenderSystem.colorMask(true, true, true, true);
                    }

                    continue;
                }

                if (processor.renderGroup(builder, stack, group, model))
                {
                    return true;
                }
            }

            return false;
        }
        finally
        {
            stack.pop();
        }
    }

    private void capture(ICubicRenderer processor, MatrixStack stack, ModelGroup group)
    {
        stack.push();

        try
        {
            processor.applyParentBend(stack, group);
            processor.applyGroupTransformations(stack, group);

            if (group.visible)
            {
                this.positions[group.index] = new Matrix4f(stack.peek().getPositionMatrix());
                this.normals[group.index] = new Matrix3f(stack.peek().getNormalMatrix());

                if (group.shape != null && processor.takesShape())
                {
                    this.positions[group.index].mul(group.shape.position());
                    this.normals[group.index].mul(group.shape.normal());
                }
            }

            for (ModelGroup child : group.children)
            {
                this.capture(processor, stack, child);
            }
        }
        finally
        {
            stack.pop();
        }
    }
}
