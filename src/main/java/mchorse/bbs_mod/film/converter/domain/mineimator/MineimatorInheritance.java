package mchorse.bbs_mod.film.converter.domain.mineimator;

import mchorse.bbs_mod.models.mineimator.MineimatorAxes;

import org.joml.Matrix4d;
import org.joml.Vector3d;

/** The values an object takes from its parents: colors, opacity, surface and bend. */
final class MineimatorInheritance
{
    private MineimatorInheritance()
    {}

    /** @param bend what else bends it */
    static void apply(MineimatorNode node, Vector3d bend)
    {
        node.alpha = node.get(MineimatorValue.ALPHA);
        node.visible = node.is(MineimatorValue.VISIBLE) && !node.timeline.hidden();
        node.multiply = node.color(MineimatorValue.RGB_MUL);
        node.add = node.color(MineimatorValue.RGB_ADD);
        node.subtract = node.color(MineimatorValue.RGB_SUB);
        node.mix = node.color(MineimatorValue.MIX_COLOR);
        node.mixAmount = node.get(MineimatorValue.MIX_PERCENT);
        node.shiftAdd = node.color(MineimatorValue.HSB_ADD);
        node.shiftSubtract = node.color(MineimatorValue.HSB_SUB);
        node.shiftMultiply = node.color(MineimatorValue.HSB_MUL);
        node.glow = node.color(MineimatorValue.GLOW_COLOR);
        node.emissive = node.get(MineimatorValue.EMISSIVE);
        node.metallic = node.get(MineimatorValue.METALLIC);
        node.roughness = node.get(MineimatorValue.ROUGHNESS);
        node.subsurface = node.get(MineimatorValue.SUBSURFACE);
        node.material = node.text(MineimatorValue.TEXTURE_MATERIAL_OBJ);
        node.normal = node.text(MineimatorValue.TEXTURE_NORMAL_OBJ);

        boolean alpha = true;
        boolean color = true;
        boolean glow = true;
        boolean visible = true;
        boolean bends = true;
        boolean surface = true;
        boolean subsurface = true;
        double solved = getSolved(node);
        double parentSolved = node.parent == null ? 0D : getSolved(node.parent);

        /* What reaches for something bends as much as it needs instead of what its keyframes say */
        node.bend.set(node.vector(MineimatorValue.BEND_ANGLE_X)).mul(1D - solved);
        copyBend(node);
        node.bend.add(bend);

        for (MineimatorNode at = node; at.parent != null; at = at.parent)
        {
            MineimatorTimeline timeline = at.timeline;
            MineimatorNode parent = at.parent;

            alpha &= timeline.inherits("alpha");
            color &= timeline.inherits("color");
            glow &= timeline.inherits("glow_color");
            visible &= timeline.inherits("visibility");
            bends &= timeline.inherits("bend");
            /* With a picture of its own, all of its surface is its own */
            surface &= timeline.inherits("surface") && at.text(MineimatorValue.TEXTURE_MATERIAL_OBJ).isEmpty();
            subsurface &= timeline.inherits("subsurface");

            if (alpha)
            {
                node.alpha *= parent.get(MineimatorValue.ALPHA);
            }

            if (color)
            {
                node.multiply = MineimatorMath.multiply(node.multiply, parent.color(MineimatorValue.RGB_MUL));
                node.add = MineimatorMath.add(node.add, parent.color(MineimatorValue.RGB_ADD));
                node.subtract = MineimatorMath.add(node.subtract, parent.color(MineimatorValue.RGB_SUB));
                node.shiftAdd = MineimatorMath.add(node.shiftAdd, parent.color(MineimatorValue.HSB_ADD));
                node.shiftSubtract = MineimatorMath.add(node.shiftSubtract, parent.color(MineimatorValue.HSB_SUB));
                node.shiftMultiply = MineimatorMath.multiply(node.shiftMultiply, parent.color(MineimatorValue.HSB_MUL));
                node.mix = MineimatorMath.add(node.mix, parent.color(MineimatorValue.MIX_COLOR));
                node.mixAmount = clamp(node.mixAmount + parent.get(MineimatorValue.MIX_PERCENT));
            }

            if (glow)
            {
                node.glow = MineimatorMath.multiply(node.glow, parent.color(MineimatorValue.GLOW_COLOR));
            }

            if (surface)
            {
                node.material = parent.text(MineimatorValue.TEXTURE_MATERIAL_OBJ);
                node.normal = parent.text(MineimatorValue.TEXTURE_NORMAL_OBJ);
                node.metallic = clamp(node.metallic + parent.get(MineimatorValue.METALLIC));
                node.roughness = clamp(node.roughness * parent.get(MineimatorValue.ROUGHNESS));
                node.emissive += parent.get(MineimatorValue.EMISSIVE);
            }

            if (subsurface)
            {
                node.subsurface += parent.get(MineimatorValue.SUBSURFACE);
            }

            if (visible)
            {
                node.visible &= parent.is(MineimatorValue.VISIBLE);
            }

            if (bends)
            {
                inheritBend(node, parent, parentSolved);
            }
        }

        if (solved != 0D)
        {
            node.bend.x += node.jointBend * solved;
        }
    }

    private static double clamp(double value)
    {
        return Math.max(0D, Math.min(1D, value));
    }

    /** How much it bends to reach for something, or 0. */
    private static double getSolved(MineimatorNode node)
    {
        return node.isSolved() ? node.get(MineimatorValue.IK_BLEND) : 0D;
    }

    /** Bends it so its half that moves is turned like another object. */
    private static void copyBend(MineimatorNode node)
    {
        MineimatorNode target = node.getTarget(MineimatorValue.BEND_IK_TARGET);

        if (target == null || !node.bends())
        {
            return;
        }

        Matrix4d turn = node.matrix.invert(new Matrix4d()).mul(MineimatorMath.removePosition(MineimatorMath.removeScale(target.matrix)));
        Vector3d angles = MineimatorMath.getRotation(turn).mul(node.get(MineimatorValue.BEND_IK_INFLUENCE));

        for (int i = 0; i < 3; i++)
        {
            node.bend.setComponent(i, node.part.bend().isInverted(MineimatorAxes.toModel(i)) ? -angles.get(i) : angles.get(i));
        }
    }

    private static void inheritBend(MineimatorNode node, MineimatorNode parent, double solved)
    {
        if (node.parent.isSolved())
        {
            node.bend.x += parent.joint == null ? 0D : parent.jointBend * solved;
        }
        else
        {
            node.bend.add(parent.vector(MineimatorValue.BEND_ANGLE_X));
        }

        if (parent.getTarget(MineimatorValue.BEND_IK_TARGET) != null)
        {
            node.bend.add(parent.bend);
        }
    }
}
