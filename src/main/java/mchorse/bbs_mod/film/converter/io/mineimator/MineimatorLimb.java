package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorWind;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.modifiers.constraint.ConstraintAxis;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintPose;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierHostChain;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A part of a model that takes something from others, as the constraints of a bone. Nothing goes after them, so there is no place for what is left: what
 * never changes of it goes to their settings, and the pose before them is the one that makes them end where the project says.
 */
final class MineimatorLimb
{
    /** How far the bone can end, in blocks and in parts of its axes: everything that hangs from it goes with it. */
    private static final double AWAY = 0.1D;
    private static final int TRIES = 40;
    /** When a try is close enough, in blocks and in radians. */
    private static final float CLOSE = 0.002F;
    /** Less than this is nothing, in blocks and in times. */
    private static final float LEAST = 0.0005F;
    private static final float DEGREES = (float) (180D / Math.PI);

    private final MineimatorHost host;
    private final MineimatorSkeleton.Bone bone;
    private final List<MineimatorLink> links = new ArrayList<>();
    private final List<MineimatorValue> values = new ArrayList<>();
    /** The ones whose settings are known. */
    private final boolean[] ready = new boolean[4];
    private final MineimatorRehearsal rehearsal = new MineimatorRehearsal(this.links);

    /** The pose of the project without what it takes. */
    private final MineimatorRecording plain;
    /** The one that ends right where the amounts are not whole: here they turn by the shortest way, and there each angle goes by itself. */
    private final MineimatorRecording solved;
    private final List<Matrix4d> spaces = new ArrayList<>();
    private MineimatorRecording chosen;

    /** The ones of the parts of a model. */
    static List<MineimatorLimb> create(MineimatorHost host, Map<MineimatorNode, MineimatorHost> hosts)
    {
        List<MineimatorLimb> limbs = new ArrayList<>();

        if (host.skeleton == null || MineimatorWind.moves(host.node))
        {
            return limbs;
        }

        for (MineimatorSkeleton.Bone bone : host.skeleton.getBones())
        {
            /* A part that is an object of its own follows as an object */
            if (bone.node != null && bone.node != host.node)
            {
                MineimatorLimb limb = new MineimatorLimb(host, bone);

                limb.copy(hosts, new CopyRotationModifier(), MineimatorValue.ROT_TARGET, MineimatorValue.COPY_ROT_BLEND, MineimatorValue.COPY_ROT_X);
                limb.copy(hosts, new CopyLocationModifier(), MineimatorValue.POS_TARGET, MineimatorValue.COPY_POS_BLEND, MineimatorValue.COPY_POS_X);
                limb.follow(hosts, new LookAtModifier(), MineimatorValue.LOOK_AT_TARGET, MineimatorValue.LOOK_AT_BLEND);
                limb.copy(hosts, new CopyScaleModifier(), MineimatorValue.SCALE_TARGET, MineimatorValue.COPY_SCALE_BLEND, MineimatorValue.COPY_SCALE_X);

                if (!limb.links.isEmpty())
                {
                    limbs.add(limb);
                }
            }
        }

        return limbs;
    }

    private MineimatorLimb(MineimatorHost host, MineimatorSkeleton.Bone bone)
    {
        this.host = host;
        this.bone = bone;
        this.plain = bone.createRecording();
        this.solved = bone.createRecording();
    }

    private void copy(Map<MineimatorNode, MineimatorHost> hosts, CopyModifier constraint, MineimatorValue target, MineimatorValue amount, MineimatorValue axes)
    {
        Vector3d picked = this.bone.node.getConstantVector(axes);

        if (picked != null)
        {
            MineimatorFollower.setAxes(constraint, picked);
            this.follow(hosts, constraint, target, amount);
        }
    }

    private void follow(Map<MineimatorNode, MineimatorHost> hosts, ConstraintModifier constraint, MineimatorValue value, MineimatorValue amount)
    {
        List<MineimatorTarget> targets = new ArrayList<>();

        for (MineimatorNode node : this.bone.node.getTargets(value))
        {
            MineimatorTarget target = MineimatorTarget.find(hosts, node);

            if (target != null && !this.carries(target.host(), target.bone()) && (target.bone() != null || target.host() != this.host.getRoot()))
            {
                targets.add(target);
            }
        }

        if (!targets.isEmpty())
        {
            this.links.add(new MineimatorLink(constraint, this.bone.node, value, amount, targets));
            this.values.add(value);
        }
    }

    MineimatorHost getHost()
    {
        return this.host;
    }

    MineimatorSkeleton.Bone getBone()
    {
        return this.bone;
    }

    List<MineimatorLink> getLinks()
    {
        return this.links;
    }

    /** Whether something goes with the bone. */
    boolean carries(MineimatorHost host, MineimatorSkeleton.Bone bone)
    {
        MineimatorSkeleton.Bone at = bone;

        for (MineimatorHost form = host; form != null; form = form.holder)
        {
            if (form == this.host)
            {
                return at != null && at.isHeldBy(this.bone);
            }

            at = form.bone;
        }

        return false;
    }

    /** After the bones of the model at the frame. */
    void record()
    {
        Matrix4d place = this.bone.getWorld(this.bone.node.getDrawnFileMatrix());
        Matrix4f free = new Matrix4f(this.bone.getWorld(this.bone.node.getFreeFileMatrix()));

        this.links.forEach(MineimatorLink::record);
        this.rehearsal.add(free, null, 0F, place);

        for (int i = 0; i < this.links.size(); i++)
        {
            if (!this.ready[i] && this.links.get(i).getTarget() != null)
            {
                this.ready[i] = true;
                this.set(i, free);
            }
        }

        this.spaces.add(this.bone.getSpace());
        this.add(this.plain, new Matrix4d(free));
        this.add(this.solved, new Matrix4d(this.solve(free, new Matrix4f(place))));
    }

    private void add(MineimatorRecording recording, Matrix4d world)
    {
        recording.add(this.bone.createPose(world, this.bone.getRecording().getLast(), recording.getLast()));
    }

    /** Gives a constraint the settings that make all of it end where all of the one of the project does, at the frame. */
    private void set(int index, Matrix4f free)
    {
        ConstraintModifier constraint = this.links.get(index).constraint;
        ConstraintPose target = ConstraintPose.of(this.rehearsal.getTarget(index));
        ConstraintPose goal = ConstraintPose.of(new Matrix4f(this.bone.getWorld(this.bone.node.getCopiedFileMatrix(this.values.get(index)))));

        if (constraint instanceof LookAtModifier look)
        {
            /* A project looks at the place of the object, and the one of its form may not be there */
            Vector3f offset = this.links.get(index).getTarget().getPlace().get(new Vector3f()).sub(target.place());

            new Quaternionf(target.turn()).conjugate().transform(offset);
            look.offsetX.set(round(offset.x, LEAST));
            look.offsetY.set(round(offset.y, LEAST));
            look.offsetZ.set(round(offset.z, LEAST));
            setSides(look, ConstraintPose.of(free), this.rehearsal.getTarget(index), goal);
        }
        else if (constraint instanceof CopyRotationModifier copy)
        {
            Vector3f angles = new Quaternionf(target.turn()).conjugate().mul(goal.turn()).getEulerAnglesYXZ(new Vector3f()).mul(DEGREES);

            /* Less than what the keyframes round is nothing */
            setOffset(copy, angles, 0.05F);
        }
        else if (constraint instanceof CopyModifier copy)
        {
            setOffset(copy, copy instanceof CopyLocationModifier ? goal.place().sub(target.place(), new Vector3f()) : goal.size().sub(target.size(), new Vector3f()), LEAST);
        }
    }

    private static void setOffset(CopyModifier copy, Vector3f offset, float least)
    {
        copy.offsetX.set(round(offset.x, least));
        copy.offsetY.set(round(offset.y, least));
        copy.offsetZ.set(round(offset.z, least));
    }

    private static float round(float value, float least)
    {
        return Math.abs(value) < least ? 0F : value;
    }

    /** Finds the side that looks and the one that stays up. */
    private static void setSides(LookAtModifier look, ConstraintPose own, Matrix4f target, ConstraintPose goal)
    {
        ConstraintPose from = new ConstraintPose(goal.place(), own.turn(), own.size());
        ConstraintAxis[] best = null;
        float most = -1F;

        for (ConstraintAxis forward : ConstraintAxis.values())
        {
            for (ConstraintAxis up : ConstraintAxis.values())
            {
                if (forward.isAlong(up))
                {
                    continue;
                }

                look.forward.set((float) forward.ordinal());
                look.up.set((float) up.ordinal());

                ConstraintPose turned = MineimatorRehearsal.getGoal(look).solve(from, target, null);
                float like = turned == null ? -1F : Math.abs(turned.turn().dot(goal.turn()));

                if (like > most)
                {
                    most = like;
                    best = new ConstraintAxis[] {forward, up};
                }
            }
        }

        look.forward.set((float) (best == null ? ConstraintAxis.Z : best[0]).ordinal());
        look.up.set((float) (best == null ? ConstraintAxis.Y : best[1]).ordinal());
    }

    /** From where the constraints take it to its place at the frame, or the one it starts from when nothing does. */
    private Matrix4f solve(Matrix4f free, Matrix4f place)
    {
        ConstraintPose goal = ConstraintPose.of(place);
        Matrix4f base = free;
        ConstraintPose reached = ConstraintPose.of(this.rehearsal.retry(base));
        float first = getError(reached, goal);
        float error = first;
        float last = Float.MAX_VALUE;

        /* All of a constraint is the same wherever it starts from, so no try gets any closer */
        for (int i = 0; i < TRIES && error > CLOSE && error < last * 0.999F; i++)
        {
            ConstraintPose own = ConstraintPose.of(base);
            ConstraintPose next = new ConstraintPose(
                own.place().add(goal.place(), new Vector3f()).sub(reached.place()),
                new Quaternionf(goal.turn()).mul(new Quaternionf(reached.turn()).conjugate()).mul(own.turn()).normalize(),
                own.size()
            );

            base = own.move(base, next, 1F);
            reached = ConstraintPose.of(this.rehearsal.retry(base));
            last = error;
            error = getError(reached, goal);
        }

        return error < first * 0.5F && base.isFinite() ? base : free;
    }

    private static float getError(ConstraintPose pose, ConstraintPose goal)
    {
        return Math.max(pose.place().distance(goal.place()), 2F * (float) Math.acos(Math.min(1F, Math.abs(pose.turn().dot(goal.turn())))));
    }

    /** Whether the constraints do it with no more keyframes than the pose alone. */
    boolean choose()
    {
        int most = this.bone.getRecording().getKeys().size();

        /* What is up for a bone is the top of its actor, which another constraint could turn */
        if (this.host.getRoot().follower != null && this.links.stream().anyMatch((link) -> link.constraint instanceof LookAtModifier))
        {
            return false;
        }

        if (this.links.stream().anyMatch((link) -> link.getCount() > most))
        {
            return false;
        }

        for (MineimatorRecording recording : List.of(this.plain, this.solved))
        {
            List<MineimatorRecording.Key> keys = recording.getKeys();

            if (keys.size() <= most && this.rehearsal.isRight(
                (frame) -> new Matrix4f(this.bone.getWorld(recording.at(keys, frame), this.spaces.get(frame))), (frame) -> 0F, (frame) -> new Matrix4d(), AWAY
            ))
            {
                this.chosen = recording;

                return true;
            }
        }

        return false;
    }

    /** The pose before the constraints. */
    MineimatorRecording getRecording()
    {
        return this.chosen;
    }

    void write(MineimatorProject project, Map<MineimatorHost, Replay> replays)
    {
        for (MineimatorLink link : this.links)
        {
            link.constraint.targetFilter.scope.set(ModifierScope.LIMB.id);
            link.constraint.targetFilter.targets.set(Set.of(ModifierHostChain.of(this.host.form).prefixFrom(0) + LimbTarget.boneId(this.bone.name)));
            link.write(project, replays, replays.get(this.host.getRoot()));
        }
    }
}
