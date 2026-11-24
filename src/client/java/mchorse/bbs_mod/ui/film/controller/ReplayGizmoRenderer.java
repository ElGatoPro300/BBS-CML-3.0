package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.Axis;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.EnumSet;

/** Places replay handles at the entity origin, independent of model bones and pose offsets. */
public final class ReplayGizmoRenderer
{
    private static final Gizmo.HandleMask MASK = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN, Gizmo.Op.ROTATE, Gizmo.Op.TRACKBALL), EnumSet.of(Axis.Y));

    private ReplayGizmoRenderer()
    {}

    public static void render(MatrixStack stack, StencilMap stencil, Matrix4f view)
    {
        stack.push();

        if (stencil == null)
        {
            Gizmo.bakeModelViewForCapture(stack.peek().getPositionMatrix());
        }

        /* A fresh identity: a shared matrix can be written by anything that draws before the gizmo and would turn its axes */
        Gizmo.INSTANCE.reorientForSpace(stack, TransformSpace.GLOBAL, view, new Matrix3f());

        if (stencil == null)
        {
            Gizmo.INSTANCE.captureVisual(stack, MASK);
        }
        else
        {
            Gizmo.INSTANCE.renderStencil(stack, stencil, MASK);
        }

        stack.pop();
    }
}
