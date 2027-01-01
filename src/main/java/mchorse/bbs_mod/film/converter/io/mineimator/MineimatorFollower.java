package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlaces;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.runtime.ModifierHostChain;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * An object that follows a path or takes something from others, which goes on doing it here with constraints: a whole actor or a body part, with
 * targets and influences that can change. What they do is
 * done at each frame, and only what is left to be where the project says is recorded: that is always right, and little when both do
 * the same.
 */
final class MineimatorFollower
{
    private static final double PLACE = 0.0025D;
    /** How far along its path it can be from where it should, in blocks: Mine-imator does not go at an even speed. */
    private static final double ALONG = 0.06D;
    /** A size of almost nothing has no way back. */
    private static final double SINGULAR = 1.0E-12D;

    private final MineimatorHost host;
    /** What it takes, in the order that a project does it. */
    private final List<MineimatorLink> links = new ArrayList<>();
    /** The way along a path, or {@code null}. */
    private MineimatorLink along;
    /** What copies a place, or {@code null}. */
    private MineimatorLink location;

    private MineimatorRecording progress;
    /** Where the actor is before it takes anything, in blocks. */
    private final MineimatorRecording[] base = new MineimatorRecording[3];
    /** The same for a body part, from what holds it. It has no track, so it is only where it starts. */
    private Vector3d stand;
    private final MineimatorPlaces left;
    private final MineimatorRehearsal rehearsal = new MineimatorRehearsal(this.links);
    /** Whether it could not be worked out at some frame. */
    private boolean broken;
    private Boolean better;

    /** @return {@code null} when the object follows nothing */
    static MineimatorFollower create(MineimatorHost host, Map<MineimatorNode, MineimatorHost> hosts)
    {
        /* What looks up in a body part is the actor, which another constraint could turn */
        if (host.curve != null || host.holder != null && host.getRoot().follower != null)
        {
            return null;
        }

        MineimatorFollower follower = new MineimatorFollower(host);

        follower.along = follower.follow(hosts, new FollowPathModifier(), MineimatorValue.PATH_OBJ, null);

        if (follower.along != null)
        {
            double longest = follower.along.getTargets().stream().mapToDouble((target) -> target.host().curve.getForm().getCurve().getLength()).max().orElse(0D);

            follower.progress = MineimatorRecording.ofNumber(host.node, ALONG / Math.max(ALONG, longest));
        }

        /* In the order that a project does them */
        follower.copy(hosts, new CopyRotationModifier(), MineimatorValue.ROT_TARGET, MineimatorValue.COPY_ROT_BLEND, MineimatorValue.COPY_ROT_X);
        follower.location = follower.copy(hosts, new CopyLocationModifier(), MineimatorValue.POS_TARGET, MineimatorValue.COPY_POS_BLEND, MineimatorValue.COPY_POS_X);
        follower.follow(hosts, new LookAtModifier(), MineimatorValue.LOOK_AT_TARGET, MineimatorValue.LOOK_AT_BLEND);
        follower.copy(hosts, new CopyScaleModifier(), MineimatorValue.SCALE_TARGET, MineimatorValue.COPY_SCALE_BLEND, MineimatorValue.COPY_SCALE_X);

        return follower.links.isEmpty() ? null : follower;
    }

    /**
     * Forgets what follows in circles through a body part: here none of them would know where the other one is. Two actors can follow each other, as in the project.
     */
    static void untangle(Collection<MineimatorHost> hosts)
    {
        for (MineimatorHost host : hosts)
        {
            if (host.holder != null && host.follower != null && needs(host, host, new HashSet<>()))
            {
                host.follower = null;
            }
        }
    }

    /** Whether where a host is depends on another one that follows something. */
    private static boolean needs(MineimatorHost host, MineimatorHost other, Set<MineimatorHost> seen)
    {
        for (MineimatorLink link : host.follower == null ? List.<MineimatorLink>of() : host.follower.links)
        {
            for (MineimatorTarget target : link.getTargets())
            {
                for (MineimatorHost at = target.host(); at != null; at = at.holder)
                {
                    if (at == other || seen.add(at) && needs(at, other, seen))
                    {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private MineimatorFollower(MineimatorHost host)
    {
        this.host = host;
        this.left = MineimatorPlaces.ofFollowed(host.node);

        for (int i = 0; i < 3; i++)
        {
            this.base[i] = MineimatorRecording.ofNumber(host.node, PLACE);
        }
    }

    /** @return {@code null} when there is nothing to follow */
    private MineimatorLink follow(Map<MineimatorNode, MineimatorHost> hosts, ConstraintModifier constraint, MineimatorValue value, MineimatorValue amount)
    {
        List<MineimatorTarget> targets = new ArrayList<>();

        for (MineimatorNode node : this.host.node.getTargets(value))
        {
            MineimatorTarget target = MineimatorTarget.find(hosts, node);

            if (target != null && !target.host().isHeldBy(this.host) && !this.isOwnActor(target) && (value != MineimatorValue.PATH_OBJ || target.host().curve != null))
            {
                targets.add(target);
            }
        }

        if (targets.isEmpty())
        {
            return null;
        }

        MineimatorLink link = new MineimatorLink(constraint, this.host.node, value, amount, targets);

        this.links.add(link);

        return link;
    }

    /** A body part has the whole actor it is in for a target only through one of its bones or parts. */
    private boolean isOwnActor(MineimatorTarget target)
    {
        return target.bone() == null && target.host() == this.host.getRoot();
    }

    /** @param axes the first of the three values that say in which axes */
    private MineimatorLink copy(Map<MineimatorNode, MineimatorHost> hosts, CopyModifier constraint, MineimatorValue target, MineimatorValue amount, MineimatorValue axes)
    {
        Vector3d picked = this.host.node.getConstantVector(axes);

        if (picked == null)
        {
            return null;
        }

        /* The height is Y here */
        constraint.x.set(picked.x != 0D);
        constraint.y.set(picked.z != 0D);
        constraint.z.set(picked.y != 0D);

        return this.follow(hosts, constraint, target, amount);
    }

    private void moveLocation(Vector3f offset)
    {
        CopyLocationModifier copied = (CopyLocationModifier) this.location.constraint;

        copied.offsetX.set(copied.offsetX.get() + offset.x);
        copied.offsetY.set(copied.offsetY.get() + offset.y);
        copied.offsetZ.set(copied.offsetZ.get() + offset.z);
    }

    /** How far from the place it copies it stays, in the axes of the world. */
    private Vector3f getOffset()
    {
        Vector3d place = this.host.node.getConstantVector(MineimatorValue.POS_X);
        Vector3d offset = this.host.node.getConstantVector(MineimatorValue.COPY_POS_OFFSET_X);

        /* In the axes of what it copies, there is nothing like it */
        if (place == null || offset == null || !Double.valueOf(0D).equals(this.host.node.getConstant(MineimatorValue.COPY_POS_CHILD)))
        {
            return new Vector3f();
        }

        place.add(offset).div(MineimatorPlacement.BLOCK);

        return new Vector3f((float) place.x, (float) place.z, (float) place.y);
    }

    /** A project copies the place of the object, and here the one of its form, which may not start there. */
    private void start()
    {
        if (this.location == null)
        {
            return;
        }

        MineimatorTarget target = this.location.getTarget();

        this.moveLocation(this.getOffset());

        if (target != null)
        {
            this.moveLocation(target.getPlace().sub(target.getWorld().getTranslation(new Vector3d())).get(new Vector3f()));
        }
    }

    void record()
    {
        this.links.forEach(MineimatorLink::record);

        if (this.left.isEmpty())
        {
            this.start();
        }

        Matrix4d place = this.host.getWorld();
        Matrix4d followed = this.rehearsal.add(this.getBase(place), this.getCurve(), this.recordProgress(), new Matrix4d(place));

        this.broken |= !followed.isFinite() || Math.abs(followed.determinant()) < SINGULAR;
        this.left.add(this.broken ? place : followed.invert().mul(place));
    }

    private float recordProgress()
    {
        if (this.along == null)
        {
            return 0F;
        }

        /* Out of the path it stays as it was, for nothing to move in the track */
        double progress = this.along.getTarget() == null ? this.progress.getLast() == null ? 0D : this.progress.getLast()[0] : this.host.node.getPathProgress();

        this.progress.add(progress);

        return (float) progress;
    }

    /** Where it is before it takes anything. */
    private Matrix4f getBase(Matrix4d place)
    {
        /* On a path it is nowhere else */
        boolean kept = this.along != null && this.along.getTarget() != null && this.base[0].getLast() != null;
        Vector3d start = kept ? new Vector3d(this.base[0].getLast()[0], this.base[1].getLast()[0], this.base[2].getLast()[0]) : this.getStart(place);

        for (int i = 0; i < 3; i++)
        {
            this.base[i].add(start.get(i));
        }

        if (this.host.holder == null)
        {
            return new Matrix4f().translation(start.get(new Vector3f()));
        }

        Matrix4d hold = this.host.getHold();

        if (this.stand == null)
        {
            this.stand = hold.invert(new Matrix4d()).transformPosition(start);
        }

        return new Matrix4f(hold.translate(this.stand.get(new Vector3f())));
    }

    private Vector3d getStart(Matrix4d place)
    {
        if (this.location == null || this.location.getTarget() == null)
        {
            return place.getTranslation(new Vector3d());
        }

        Vector3d own = this.host.node.getOwnPlace().div(MineimatorPlacement.BLOCK);

        return own.set(own.x, own.z, own.y);
    }

    private MineimatorCurve getCurve()
    {
        return this.along == null || this.along.getTarget() == null ? null : this.along.getTarget().host().curve;
    }

    /** Whether to follow takes no more keyframes than to say where it is. */
    boolean isBetter()
    {
        if (this.better == null)
        {
            int count = Math.max(this.left.getCount(), this.progress == null ? 1 : this.progress.getKeys().size());

            for (MineimatorLink link : this.links)
            {
                count = Math.max(count, link.getCount());
            }

            for (int i = 0; this.movesActor() && i < 3; i++)
            {
                count = Math.max(count, this.base[i].getKeys().size());
            }

            this.better = !this.broken && count <= this.host.place.getCount() && this.isRight();
        }

        return this.better;
    }

    private boolean isRight()
    {
        List<List<MineimatorRecording.Key>> base = Stream.of(this.base).map(MineimatorRecording::getKeys).toList();
        List<MineimatorRecording.Key> progress = this.progress == null ? List.of() : this.progress.getKeys();

        return this.rehearsal.isRight(
            this.movesActor() ? (frame) -> new Vector3d(this.base[0].at(base.get(0), frame)[0], this.base[1].at(base.get(1), frame)[0], this.base[2].at(base.get(2), frame)[0]) : null,
            (frame) -> progress.isEmpty() ? 0F : (float) this.progress.at(progress, frame)[0], this.left.play()
        );
    }

    /** Whether the actor has to be somewhere by itself. */
    private boolean movesActor()
    {
        return this.host.holder == null && (this.along == null || !this.along.isAlways());
    }

    /** Where the form is from the actor. */
    MineimatorPlaces getPlace()
    {
        return this.left;
    }

    /**
     * Makes the actor follow the others, once they all have one.
     *
     * @param origin where the center of the project is in the world, in blocks
     */
    void write(MineimatorProject project, Map<MineimatorHost, Replay> replays, Vector3d origin)
    {
        Replay replay = replays.get(this.host.getRoot());

        if (this.movesActor())
        {
            List<KeyframeChannel<Double>> channels = List.of(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z);

            for (int i = 0; i < 3; i++)
            {
                double from = origin.get(i);

                channels.get(i).removeAll();
                MineimatorTracks.write(channels.get(i), project, this.base[i].getKeys(), (value) -> from + value[0]);
            }
        }

        if (this.along != null)
        {
            FollowPathModifier path = (FollowPathModifier) this.along.constraint;

            MineimatorLink.write(project, replay, path, path.progress, KeyframeFactories.FLOAT, this.progress, (value) -> (float) value[0], path.progress::set);
        }

        for (MineimatorLink link : this.links)
        {
            if (this.host.getOuterForm().getParent() instanceof BodyPart part)
            {
                part.transform.get().translate.set(this.stand.get(new Vector3f()));
                link.constraint.targetFilter.scope.set(ModifierScope.LIMB.id);
                link.constraint.targetFilter.targets.set(Set.of(ModifierHostChain.of(this.host.getOuterForm()).prefixFrom(0) + LimbTarget.SELF_SEGMENT));
            }

            link.write(project, replays, replay);
        }
    }
}
