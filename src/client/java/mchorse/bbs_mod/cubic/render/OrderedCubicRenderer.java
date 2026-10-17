package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelRenderOrder;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Evaluates the rig in tree order and draws its geometry in material layer order. */
final class OrderedCubicRenderer
{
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
        for (ModelGroup group : model.topGroups) frames.capture(processor,stack,group);
        stack.push();

        try
        {
            for (ModelGroup group : order.getRenderOrder())
            {
                if (!group.visible) continue;
                stack.peek().getPositionMatrix().set(frames.positions[group.index]);
                stack.peek().getNormalMatrix().set(frames.normals[group.index]);
                if (processor.renderGroup(builder,stack,group,model)) return true;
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
            processor.applyGroupTransformations(stack,group);
            if (group.visible)
            {
                this.positions[group.index] = new Matrix4f(stack.peek().getPositionMatrix());
                this.normals[group.index] = new Matrix3f(stack.peek().getNormalMatrix());
            }
            for (ModelGroup child : group.children) this.capture(processor,stack,child);
        }
        finally
        {
            stack.pop();
        }
    }
}
