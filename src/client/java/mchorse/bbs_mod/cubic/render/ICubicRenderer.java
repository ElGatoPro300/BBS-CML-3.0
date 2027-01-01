package mchorse.bbs_mod.cubic.render;

import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;

public interface ICubicRenderer
{
    public static void offsetGroup(PoseStack stack, ModelGroup group)
    {
        if (group.offset != null)
        {
            stack.translate(group.offset.x, group.offset.y, group.offset.z);
        }
    }

    public static void translateGroup(PoseStack stack, ModelGroup group)
    {
        Vector3f translate = group.current.translate;
        Vector3f pivot = group.current.pivot;

        stack.translate(-(translate.x - pivot.x) / 16F, (translate.y - pivot.y) / 16F, (translate.z - pivot.z) / 16F);
    }

    public static void moveToGroupPivot(PoseStack stack, ModelGroup group)
    {
        Vector3f pivot = group.current.pivot;

        stack.translate(pivot.x / 16F, pivot.y / 16F, pivot.z / 16F);

        Matrix4f unscale = group.createUnscaleMatrix();

        if (unscale != null)
        {
            stack.last().pose().mul(unscale);
        }
    }

    public static void rotateGroup(PoseStack stack, ModelGroup group)
    {
        if (group.orient != null)
        {
            stack.mulPose(group.orient);
            return;
        }

        stack.mulPose(group.current.createRotationDegrees());
    }

    public static void scaleGroup(PoseStack stack, ModelGroup group)
    {
        Vector3f scale = group.current.scale;

        if (group.scaleAxes == null || scale.x == 1F && scale.y == 1F && scale.z == 1F)
        {
            MatrixStackUtils.scaleStack(stack, scale.x, scale.y, scale.z);

            return;
        }

        stack.mulPose(group.scaleAxes);
        MatrixStackUtils.scaleStack(stack, scale.x, scale.y, scale.z);
        stack.mulPose(new Quaternionf(group.scaleAxes).conjugate());
    }

    public static void moveBackFromGroupPivot(PoseStack stack, ModelGroup group)
    {
        Vector3f pivot = group.current.pivot;

        stack.translate(-pivot.x / 16F, -pivot.y / 16F, -pivot.z / 16F);
    }

    public static void bendWithParent(PoseStack stack, ModelGroup group)
    {
        Matrix4f bend = group.createParentBendMatrix();

        if (bend != null)
        {
            MatrixStackUtils.multiply(stack, bend);
        }
    }

    public static void applyShape(PoseStack stack, GroupShape shape)
    {
        if (shape != null)
        {
            stack.last().pose().mul(shape.position());
            stack.last().normal().mul(shape.normal());
        }
    }

    /** Whether it goes through the groups that are not shown too, as something that measures the whole model does. */
    public default boolean takesHidden()
    {
        return false;
    }

    /** Whether it shows the faces of a group, so they are given as the geometry modifiers leave them ({@link ModelGroup#shape}). */
    public default boolean takesShape()
    {
        return false;
    }

    /** Moves a bone with the bent half of its parent. The walkers call it before the transformations of the bone. */
    public default void applyParentBend(PoseStack stack, ModelGroup group)
    {
        bendWithParent(stack, group);
    }

    public default void applyGroupTransformations(PoseStack stack, ModelGroup group)
    {
        offsetGroup(stack, group);
        translateGroup(stack, group);
        moveToGroupPivot(stack, group);
        rotateGroup(stack, group);
        scaleGroup(stack, group);
        moveBackFromGroupPivot(stack, group);
    }

    public boolean renderGroup(BufferBuilder builder, PoseStack stack, ModelGroup group, Model model);
}
