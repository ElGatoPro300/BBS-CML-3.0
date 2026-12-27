package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.curves.TransformChannelSampler;
import mchorse.bbs_mod.utils.keyframes.curves.TransformCurveComponent;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/** Picks what the graph of a track of transforms or poses shows: one of its numbers, or the progress of all of them. */
public final class TransformGraphChannels
{
    private static final int[] AXIS_COLORS = {Colors.RED, Colors.GREEN, Colors.BLUE};
    private static final IKey[] AXIS_NAMES = {UIKeys.GENERAL_X, UIKeys.GENERAL_Y, UIKeys.GENERAL_Z};

    private final UIKeyframes keyframes;

    /** The number that is shown, or {@code null} for the progress. */
    private TransformCurveComponent component = TransformCurveComponent.TRANSLATE_X;
    private String bone = TransformChannelSampler.NO_BONE;

    public static int color(TransformCurveComponent component)
    {
        return component.isNumber() ? AXIS_COLORS[component.getAxis()] : Colors.WHITE;
    }

    /** The axis, or the usual letter of a quaternion. */
    public static String letter(TransformCurveComponent component)
    {
        return component.isNumber() ? AXIS_NAMES[component.getAxis()].get() : "Q";
    }

    public static IKey title(TransformCurveComponent component)
    {
        return component.isNumber()
            ? IKey.constant("%s (%s)").format(groupOf(component).title, AXIS_NAMES[component.getAxis()])
            : UIKeys.TRANSFORMS_ROTATION_QUATERNION;
    }

    /** The other axes of the vector the component is of. */
    public static List<TransformCurveComponent> siblings(TransformCurveComponent component)
    {
        List<TransformCurveComponent> siblings = new ArrayList<>(List.of(groupOf(component).components));

        siblings.removeIf((other) -> other == component || !other.isNumber());

        return siblings;
    }

    private static Group groupOf(TransformCurveComponent component)
    {
        for (Group group : Group.values())
        {
            if (List.of(group.components).contains(component))
            {
                return group;
            }
        }

        throw new IllegalArgumentException(component.name());
    }

    public TransformGraphChannels(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
    }

    public IUIKeyframeGraph createGraph(UIKeyframeSheet sheet)
    {
        this.normalize(sheet);

        return this.component == null || this.component == TransformCurveComponent.ROTATION
            ? new UITransformKeyframeGraph(this.keyframes, sheet, this.bone, this.component)
            : new UITransformValueGraph(this.keyframes, sheet, this.bone, this.component);
    }

    public void save(MapType extra)
    {
        extra.putString("transform_component", this.component == null ? "" : this.component.name());
        extra.putString("transform_bone", this.bone);
    }

    public void restore(MapType extra)
    {
        if (!extra.has("transform_component"))
        {
            return;
        }

        String name = extra.getString("transform_component");

        this.component = null;
        this.bone = extra.getString("transform_bone");

        for (TransformCurveComponent other : TransformCurveComponent.ALL)
        {
            if (other != TransformCurveComponent.STYLE && other.name().equals(name)) this.component = other;
        }
    }

    /** Picks the bone for the next graph of the track, when the track has it. */
    public void preferBone(UIKeyframeSheet sheet, String bone)
    {
        if (this.getBones(sheet).contains(bone))
        {
            this.bone = bone;
        }
    }

    /** What was picked on another track can be something this one does not have. */
    private void normalize(UIKeyframeSheet sheet)
    {
        List<String> bones = this.getBones(sheet);

        if (sheet.channel.getFactory() != KeyframeFactories.POSE)
        {
            this.bone = TransformChannelSampler.NO_BONE;
        }
        else if (!bones.contains(this.bone))
        {
            this.bone = bones.isEmpty() ? TransformChannelSampler.NO_BONE : bones.get(0);
        }

        if (this.component != null && !this.canShow(sheet, this.component))
        {
            this.component = switch (this.component)
            {
                case ROTATE_X, ROTATE_Y, ROTATE_Z -> TransformCurveComponent.ROTATION;
                case ROTATION -> TransformCurveComponent.ROTATE_X;
                default -> TransformCurveComponent.TRANSLATE_X;
            };
        }
    }

    private boolean canShow(UIKeyframeSheet sheet, TransformCurveComponent component)
    {
        if (sheet.channel.isEmpty())
        {
            return component != TransformCurveComponent.ROTATION;
        }

        for (Object frame : sheet.channel.getKeyframes())
        {
            if (component.supports(TransformChannelSampler.transformOf((Keyframe<?>) frame, this.bone)))
            {
                return true;
            }
        }

        return false;
    }

    @SuppressWarnings("unchecked")
    public List<String> getBones(UIKeyframeSheet sheet)
    {
        List<String> bones = new ArrayList<>(TransformChannelSampler.bones(sheet.channel));

        bones.sort(null);

        return bones;
    }

    public String getBone()
    {
        return this.bone;
    }

    /** The number that is shown, or {@code null} for the progress. */
    public TransformCurveComponent getComponent()
    {
        return this.component;
    }

    /** What the shown number is of, or {@code null} for the progress. */
    public Group getGroup()
    {
        return this.component == null ? null : groupOf(this.component);
    }

    /** Whether there is a transform to show the numbers of: a pose without bones has none. */
    public boolean hasTransform(UIKeyframeSheet sheet)
    {
        return sheet.channel.getFactory() != KeyframeFactories.POSE || !this.bone.isEmpty();
    }

    public List<Group> getGroups(UIKeyframeSheet sheet)
    {
        List<Group> groups = new ArrayList<>(List.of(Group.values()));

        groups.removeIf((group) -> this.getComponents(sheet, group).isEmpty());

        return groups;
    }

    public List<TransformCurveComponent> getComponents(UIKeyframeSheet sheet, Group group)
    {
        List<TransformCurveComponent> components = new ArrayList<>(List.of(group.components));

        components.removeIf((component) -> !this.canShow(sheet, component));

        return components;
    }

    public void showBone(UIKeyframeSheet sheet, String bone)
    {
        this.bone = bone;
        this.keyframes.showGraph(this.createGraph(sheet));
    }

    public void showProgress(UIKeyframeSheet sheet)
    {
        this.component = null;
        this.keyframes.showGraph(this.createGraph(sheet));
    }

    /** Shows the group on the axis that is already shown. */
    public void show(UIKeyframeSheet sheet, Group group)
    {
        List<TransformCurveComponent> components = this.getComponents(sheet, group);
        int axis = this.component == null ? 0 : this.component.getAxis();

        this.show(sheet, components.get(Math.min(axis, components.size() - 1)));
    }

    public void show(UIKeyframeSheet sheet, TransformCurveComponent component)
    {
        this.component = component;
        this.keyframes.showGraph(this.createGraph(sheet));
    }

    public enum Group
    {
        TRANSLATE(Icons.ALL_DIRECTIONS, UIKeys.TRANSFORMS_TRANSLATE, TransformCurveComponent.TRANSLATE_X, TransformCurveComponent.TRANSLATE_Y, TransformCurveComponent.TRANSLATE_Z),
        SCALE(Icons.SCALE, UIKeys.TRANSFORMS_SCALE, TransformCurveComponent.SCALE_X, TransformCurveComponent.SCALE_Y, TransformCurveComponent.SCALE_Z),
        ROTATE(Icons.REFRESH, UIKeys.TRANSFORMS_ROTATE, TransformCurveComponent.ROTATE_X, TransformCurveComponent.ROTATE_Y, TransformCurveComponent.ROTATE_Z, TransformCurveComponent.ROTATION),
        ROTATE2(Icons.ORBIT, UIKeys.TRANSFORMS_ROTATE2, TransformCurveComponent.ROTATE2_X, TransformCurveComponent.ROTATE2_Y, TransformCurveComponent.ROTATE2_Z),
        PIVOT(Icons.SPHERE, UIKeys.TRANSFORMS_PIVOT, TransformCurveComponent.PIVOT_X, TransformCurveComponent.PIVOT_Y, TransformCurveComponent.PIVOT_Z),
        BEND(Icons.ARC, UIKeys.POSE_BEND, TransformCurveComponent.BEND_X, TransformCurveComponent.BEND_Y, TransformCurveComponent.BEND_Z);

        public final Icon icon;
        public final IKey title;
        private final TransformCurveComponent[] components;

        Group(Icon icon, IKey title, TransformCurveComponent... components)
        {
            this.icon = icon;
            this.title = title;
            this.components = components;
        }
    }
}
