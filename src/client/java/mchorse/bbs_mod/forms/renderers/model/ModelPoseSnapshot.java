package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

/**
 * The pose of a cubic model at one moment. Several forms (or several copies of
 * one form) share the same model instance and each of them resets and poses it
 * before drawing, so a draw that runs later must put its own pose back first
 * and leave the model as it found it.
 */
public final class ModelPoseSnapshot
{
    private final List<GroupState> states = new ArrayList<>();

    private ModelPoseSnapshot()
    {}

    public static ModelPoseSnapshot capture(Collection<ModelGroup> groups)
    {
        ModelPoseSnapshot snapshot = new ModelPoseSnapshot();

        for (ModelGroup group : groups)
        {
            snapshot.states.add(new GroupState(group));
        }

        return snapshot;
    }

    /** The same pose with only the groups that pass {@code visibleWhen} (and were visible) drawn. */
    public ModelPoseSnapshot restrictVisible(Predicate<ModelGroup> visibleWhen)
    {
        ModelPoseSnapshot snapshot = new ModelPoseSnapshot();

        for (GroupState state : this.states)
        {
            snapshot.states.add(new GroupState(state, state.visible && visibleWhen.test(state.group), state.piece, state.order));
        }

        return snapshot;
    }

    /** The same pose with only one piece of one limb drawn. */
    public ModelPoseSnapshot onlyPiece(ModelGroup limb, int piece)
    {
        ModelPoseSnapshot snapshot = new ModelPoseSnapshot();

        for (GroupState state : this.states)
        {
            boolean target = state.group == limb;

            snapshot.states.add(new GroupState(state, state.visible && target, target ? piece : state.piece, state.order));
        }

        return snapshot;
    }

    /** The same pose with only one limb drawn, and its pieces in some order. */
    public ModelPoseSnapshot onlyOrdered(ModelGroup limb, int[] order)
    {
        ModelPoseSnapshot snapshot = new ModelPoseSnapshot();

        for (GroupState state : this.states)
        {
            boolean target = state.group == limb;

            snapshot.states.add(new GroupState(state, state.visible && target, state.piece, target ? order : state.order));
        }

        return snapshot;
    }

    /** Puts the pose back on the groups, for who took it to do something else with the model in between. */
    public void restore()
    {
        this.apply();
    }

    /** Runs {@code draw} with this pose on the groups, then restores the pose they had before. */
    public void during(Runnable draw)
    {
        List<ModelGroup> groups = new ArrayList<>(this.states.size());

        for (GroupState state : this.states)
        {
            groups.add(state.group);
        }

        ModelPoseSnapshot previous = capture(groups);

        this.apply();

        try
        {
            draw.run();
        }
        finally
        {
            previous.apply();
        }
    }

    private void apply()
    {
        for (GroupState state : this.states)
        {
            state.apply();
        }
    }

    private static final class GroupState
    {
        private final ModelGroup group;
        private final boolean visible;
        private final int piece;
        private final int[] order;
        private final float lighting;
        private final Color color;
        private final Transform current;
        private final Quaternionf orient;
        private final Vector3f offset;
        private final Vector3f bend;
        private final boolean ownScale;
        /** Never changed, so it is shared. */
        private final GroupShape shape;

        private GroupState(ModelGroup group)
        {
            this.group = group;
            this.visible = group.visible;
            this.piece = group.piece;
            this.order = group.order;
            this.lighting = group.lighting;
            this.color = group.color.copy();
            this.current = group.current.copy();
            this.orient = group.orient == null ? null : new Quaternionf(group.orient);
            this.offset = group.offset == null ? null : new Vector3f(group.offset);
            this.bend = new Vector3f(group.bend);
            this.ownScale = group.ownScale;
            this.shape = group.shape;
        }

        private GroupState(GroupState source, boolean visible, int piece, int[] order)
        {
            this.group = source.group;
            this.visible = visible;
            this.piece = piece;
            this.order = order;
            this.lighting = source.lighting;
            this.color = source.color;
            this.current = source.current;
            this.orient = source.orient;
            this.offset = source.offset;
            this.bend = source.bend;
            this.ownScale = source.ownScale;
            this.shape = source.shape;
        }

        private void apply()
        {
            this.group.visible = this.visible;
            this.group.piece = this.piece;
            this.group.order = this.order;
            this.group.lighting = this.lighting;
            this.group.color.copy(this.color);
            this.group.current.copy(this.current);
            this.group.orient = this.orient == null ? null : new Quaternionf(this.orient);
            this.group.offset = this.offset == null ? null : new Vector3f(this.offset);
            this.group.bend.set(this.bend);
            this.group.ownScale = this.ownScale;
            this.group.shape = this.shape;
        }
    }
}
