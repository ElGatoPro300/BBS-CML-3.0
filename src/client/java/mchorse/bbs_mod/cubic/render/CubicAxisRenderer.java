package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.platform.Vertices;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;

public class CubicAxisRenderer implements ICubicRenderer
{
    private Vector4f vector = new Vector4f();

    @Override
    public boolean renderGroup(BufferBuilder builder, PoseStack stack, ModelGroup group, Model model)
    {
        stack.pushPose();
        stack.translate(group.initial.translate.x / 16, group.initial.translate.y / 16, group.initial.translate.z / 16);

        Matrix4f matrix = stack.last().pose();
        float f = 0.1F;

        matrix.transform(this.vector.set(0, 0, 0, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 1, 0, 0, 1);

        matrix.transform(this.vector.set(f, 0, 0, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 1, 0, 0, 1);

        matrix.transform(this.vector.set(0, 0, 0, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 0, 1, 0, 1);

        matrix.transform(this.vector.set(0, f, 0, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 0, 1, 0, 1);

        matrix.transform(this.vector.set(0, 0, 0, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 0, 0, 1, 1);

        matrix.transform(this.vector.set(0, 0, f, 1));
        Vertices.positionColor(builder, matrix, this.vector.x, this.vector.y, this.vector.z, 0, 0, 1, 1);

        stack.popPose();

        return false;
    }
}
