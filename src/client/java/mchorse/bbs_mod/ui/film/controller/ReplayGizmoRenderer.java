package mchorse.bbs_mod.ui.film.controller;

import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.Axis;
import mchorse.bbs_mod.utils.joml.Matrices;

import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.EnumSet;

/** Places replay handles at the entity origin, independent of model bones and pose offsets. */
public final class ReplayGizmoRenderer
{
    private static final Gizmo.HandleMask MASK = Gizmo.HandleMask.of(
        EnumSet.of(Gizmo.Op.MOVE, Gizmo.Op.SCREEN, Gizmo.Op.ROTATE, Gizmo.Op.TRACKBALL), EnumSet.of(Axis.X, Axis.Y));

    private ReplayGizmoRenderer()
    {}

    public static void render(MatrixStack stack, StencilMap stencil, Matrix4f view)
    {
        stack.push();

        if (stencil == null)
        {
            Matrix4f placement = stack.peek().getPositionMatrix();

            RenderSystem.getModelViewMatrix().mul(placement, placement);
        }

        Gizmo.INSTANCE.reorientForSpace(stack, TransformSpace.GLOBAL, view, Matrices.EMPTY_3F);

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
