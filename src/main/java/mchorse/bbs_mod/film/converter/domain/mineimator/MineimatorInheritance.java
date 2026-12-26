package mchorse.bbs_mod.film.converter.domain.mineimator;

/** The values an object takes from its parents: colors, opacity and bend. */
final class MineimatorInheritance
{
    private MineimatorInheritance()
    {}

    static void apply(MineimatorNode node)
    {
        node.alpha = node.get(MineimatorValue.ALPHA);
        node.visible = node.is(MineimatorValue.VISIBLE) && !node.timeline.hidden();
        node.multiply = node.color(MineimatorValue.RGB_MUL);
        node.add = node.color(MineimatorValue.RGB_ADD);
        node.subtract = node.color(MineimatorValue.RGB_SUB);
        node.mix = node.color(MineimatorValue.MIX_COLOR);
        node.mixAmount = node.get(MineimatorValue.MIX_PERCENT);
        node.glow = node.color(MineimatorValue.GLOW_COLOR);
        node.emissive = node.get(MineimatorValue.EMISSIVE);
        node.bend.set(node.vector(MineimatorValue.BEND_ANGLE_X));

        boolean alpha = true;
        boolean color = true;
        boolean glow = true;
        boolean visible = true;
        boolean bend = true;

        for (MineimatorNode at = node; at.parent != null; at = at.parent)
        {
            MineimatorTimeline timeline = at.timeline;
            MineimatorNode parent = at.parent;

            alpha &= timeline.inherits("alpha");
            color &= timeline.inherits("color");
            glow &= timeline.inherits("glow_color");
            visible &= timeline.inherits("visibility");
            bend &= timeline.inherits("bend");

            if (alpha)
            {
                node.alpha *= parent.get(MineimatorValue.ALPHA);
            }

            if (color)
            {
                node.multiply = MineimatorMath.multiply(node.multiply, parent.color(MineimatorValue.RGB_MUL));
                node.add = MineimatorMath.add(node.add, parent.color(MineimatorValue.RGB_ADD));
                node.subtract = MineimatorMath.add(node.subtract, parent.color(MineimatorValue.RGB_SUB));
                node.mix = MineimatorMath.add(node.mix, parent.color(MineimatorValue.MIX_COLOR));
                node.mixAmount = Math.max(0D, Math.min(1D, node.mixAmount + parent.get(MineimatorValue.MIX_PERCENT)));
            }

            if (glow)
            {
                node.glow = MineimatorMath.multiply(node.glow, parent.color(MineimatorValue.GLOW_COLOR));
            }

            if (visible)
            {
                node.visible &= parent.is(MineimatorValue.VISIBLE);
            }

            if (bend)
            {
                node.bend.add(parent.vector(MineimatorValue.BEND_ANGLE_X));
            }
        }
    }
}
