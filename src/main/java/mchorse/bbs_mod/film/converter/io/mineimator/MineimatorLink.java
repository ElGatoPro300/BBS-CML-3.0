package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;

/** Something that an object takes from others, as a constraint: whom it follows and how much, at each frame. */
final class MineimatorLink
{
    private static final double INFLUENCE = 0.005D;
    private static final int NOBODY = -1;

    final ConstraintModifier constraint;

    private final MineimatorNode node;
    private final MineimatorValue target;
    /** How much of it, or {@code null} for all of it. */
    private final MineimatorValue amount;
    /** All the ones it follows at some moment. Until they have replays, the constraint calls them by their place here. */
    private final List<MineimatorTarget> targets;
    private final MineimatorRecording followed;
    private final MineimatorRecording influence;

    MineimatorLink(ConstraintModifier constraint, MineimatorNode node, MineimatorValue target, MineimatorValue amount, List<MineimatorTarget> targets)
    {
        this.constraint = constraint;
        this.node = node;
        this.target = target;
        this.amount = amount;
        this.targets = targets;
        this.followed = MineimatorRecording.ofChoice(node);
        this.influence = MineimatorRecording.ofNumber(node, INFLUENCE);
    }

    List<MineimatorTarget> getTargets()
    {
        return this.targets;
    }

    /** The one it follows at the frame, or {@code null}. */
    MineimatorTarget getTarget()
    {
        int index = this.getIndex();

        return index == NOBODY ? null : this.targets.get(index);
    }

    private int getIndex()
    {
        MineimatorNode followed = this.node.getTarget(this.target);

        for (int i = 0; i < this.targets.size(); i++)
        {
            if (this.targets.get(i).node() == followed)
            {
                return i;
            }
        }

        return NOBODY;
    }

    /** Leaves the constraint as it is at the frame. */
    void record()
    {
        int index = this.getIndex();

        this.constraint.targetReplay.set(index == NOBODY ? "" : String.valueOf(index));
        this.constraint.envelope.set(this.amount == null ? 1F : (float) this.node.get(this.amount));
        this.followed.add(index);
        this.influence.add(this.constraint.envelope.get());
    }

    /** How much of it there will be at each frame with its keyframes. */
    IntFunction<Float> play()
    {
        List<MineimatorRecording.Key> keys = this.influence.getKeys();

        return (frame) -> (float) this.influence.at(keys, frame)[0];
    }

    /** Whether it follows someone in all the film. */
    boolean isAlways()
    {
        return this.followed.getKeys().stream().allMatch((key) -> key.value()[0] != NOBODY);
    }

    int getCount()
    {
        return Math.max(this.followed.getKeys().size(), this.influence.getKeys().size());
    }

    /** Adds the constraint to a replay, once everything has one. */
    void write(MineimatorProject project, Map<MineimatorHost, Replay> replays, Replay replay)
    {
        List<String> uids = new ArrayList<>();
        List<String> members = new ArrayList<>();

        for (MineimatorTarget target : this.targets)
        {
            uids.add(replays.get(target.host().getRoot()).ensureUid());
            members.add(target.getMember());
        }

        write(project, replay, this.constraint, this.constraint.targetReplay, KeyframeFactories.STRING, this.followed, (value) -> get(uids, value), this.constraint.targetReplay::set);
        write(project, replay, this.constraint, this.constraint.targetMember, KeyframeFactories.STRING, this.followed, (value) -> get(members, value), this.constraint.targetMember::set);
        write(project, replay, this.constraint, this.constraint.envelope, KeyframeFactories.FLOAT, this.influence, (value) -> (float) value[0], this.constraint.envelope::set);
        replay.contextModifiers.addModifier(this.constraint);
    }

    private static String get(List<String> texts, double[] value)
    {
        return value[0] == NOBODY ? "" : texts.get((int) value[0]);
    }

    /** Writes a parameter of a constraint: what it is at the start, and its track when it changes. */
    @SuppressWarnings("unchecked")
    static <T> void write(
        MineimatorProject project, Replay replay, ConstraintModifier constraint, BaseValue parameter, IKeyframeFactory<T> factory, MineimatorRecording recording, Function<double[], T> create,
        Consumer<T> set
    )
    {
        List<MineimatorRecording.Key> keys = recording.getKeys();

        set.accept(create.apply(keys.get(0).value()));

        if (keys.size() > 1)
        {
            MineimatorTracks.write((KeyframeChannel<T>) replay.modifierKeyframes.getOrCreate(ModifierKeyframePaths.path(constraint.instanceId.get(), parameter.getId()), factory), project, keys, create);
        }
    }
}
