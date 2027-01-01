package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlaces;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.modifiers.constraint.ConstraintModifier;
import mchorse.bbs_mod.modifiers.constraint.ConstraintRequest;
import mchorse.bbs_mod.modifiers.constraint.CopyLocationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyRotationModifier;
import mchorse.bbs_mod.modifiers.constraint.CopyScaleModifier;
import mchorse.bbs_mod.modifiers.constraint.FollowPathModifier;
import mchorse.bbs_mod.modifiers.constraint.LookAtModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * An object that follows a path or takes something from another one, which goes on doing it here with constraints. What they do is
 * done at each frame, and only what is left to be where the project says is recorded: that is always right, and little when both do
 * the same.
 */
final class MineimatorFollower
{
    private static final double PLACE = 0.0025D;
    /** How far along its path it can be from where it should, in blocks: Mine-imator does not go at an even speed. */
    private static final double ALONG = 0.06D;

    private static final ModifierEnv NOW = new ModifierEnv(0F, ModifierKeyframeContext.FORM_DEFAULTS, null, InstanceContext.ROOT);

    private final MineimatorHost host;
    /** The objects it follows, one for each constraint. Until they have replays, the constraints call them by their place here. */
    private final List<MineimatorHost> targets = new ArrayList<>();
    private final List<ConstraintModifier> constraints = new ArrayList<>();
    /** The path it follows, or {@code null}. */
    private MineimatorCurve curve;
    private FollowPathModifier along;
    /** What copies a place, or {@code null}. */
    private CopyLocationModifier location;

    private MineimatorRecording progress;
    /** Where the actor is before it takes anything, in blocks. */
    private final MineimatorRecording[] base = new MineimatorRecording[3];
    private final MineimatorPlaces left;
    private Boolean better;

    /** @return {@code null} when the object follows nothing, or not all the time the same way */
    static MineimatorFollower create(MineimatorHost host, Map<MineimatorNode, MineimatorHost> hosts)
    {
        if (host.holder != null || host.curve != null)
        {
            return null;
        }

        MineimatorFollower follower = new MineimatorFollower(host);
        MineimatorHost path = hosts.get(host.node.getConstantTarget(MineimatorValue.PATH_OBJ));

        if (path != null && path.curve != null)
        {
            follower.along = new FollowPathModifier();
            follower.curve = path.curve;
            follower.add(path, follower.along);
            follower.progress = MineimatorRecording.ofNumber(host.node, ALONG / Math.max(ALONG, path.curve.getForm().getCurve().getLength()));

            return follower;
        }

        /* In the order that a project does them */
        follower.copy(hosts, new CopyRotationModifier(), MineimatorValue.ROT_TARGET, MineimatorValue.COPY_ROT_BLEND, MineimatorValue.COPY_ROT_X);
        follower.copy(hosts, new CopyLocationModifier(), MineimatorValue.POS_TARGET, MineimatorValue.COPY_POS_BLEND, MineimatorValue.COPY_POS_X);
        follower.follow(hosts, new LookAtModifier(), MineimatorValue.LOOK_AT_TARGET, MineimatorValue.LOOK_AT_BLEND);
        follower.copy(hosts, new CopyScaleModifier(), MineimatorValue.SCALE_TARGET, MineimatorValue.COPY_SCALE_BLEND, MineimatorValue.COPY_SCALE_X);

        return follower.targets.isEmpty() ? null : follower;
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

    private void add(MineimatorHost target, ConstraintModifier constraint)
    {
        constraint.targetReplay.set(String.valueOf(this.targets.size()));
        this.targets.add(target);
        this.constraints.add(constraint);
    }

    /** @return whether there is something to follow */
    private boolean follow(Map<MineimatorNode, MineimatorHost> hosts, ConstraintModifier constraint, MineimatorValue target, MineimatorValue amount)
    {
        MineimatorHost other = hosts.get(this.host.node.getConstantTarget(target));

        if (other == null || getRoot(other) == this.host || !(this.host.node.getConstant(amount) instanceof Number number))
        {
            return false;
        }

        constraint.envelope.set(number.floatValue());
        this.add(other, constraint);

        return true;
    }

    /** @param axes the first of the three values that say in which axes */
    private void copy(Map<MineimatorNode, MineimatorHost> hosts, CopyModifier constraint, MineimatorValue target, MineimatorValue amount, MineimatorValue axes)
    {
        Vector3d picked = this.host.node.getConstantVector(axes);

        if (picked == null || !this.follow(hosts, constraint, target, amount))
        {
            return;
        }

        /* The height is Y here */
        constraint.x.set(picked.x != 0D);
        constraint.y.set(picked.z != 0D);
        constraint.z.set(picked.y != 0D);

        if (constraint instanceof CopyLocationModifier copied)
        {
            this.location = copied;
            this.moveLocation(this.getOffset());
        }
    }

    private void moveLocation(Vector3f offset)
    {
        this.location.offsetX.set(this.location.offsetX.get() + offset.x);
        this.location.offsetY.set(this.location.offsetY.get() + offset.y);
        this.location.offsetZ.set(this.location.offsetZ.get() + offset.z);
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

        MineimatorHost other = this.targets.get(this.constraints.indexOf(this.location));
        Vector3d object = MineimatorPlacement.toBlocks(MineimatorPlacement.toFile(other.node.getMatrix())).getTranslation(new Vector3d());

        this.moveLocation(object.sub(other.getWorld().getTranslation(new Vector3d())).get(new Vector3f()));
    }

    static MineimatorHost getRoot(MineimatorHost host)
    {
        while (host.holder != null)
        {
            host = host.holder;
        }

        return host;
    }

    void record()
    {
        if (this.left.isEmpty())
        {
            this.start();
        }

        Matrix4d place = this.host.getWorld();
        Vector3d start = this.getStart(place);
        double progress = this.host.node.getPathProgress();
        Matrix4d followed = new Matrix4d(this.resolve(new Matrix4f().translation(start.get(new Vector3f())), (float) progress));

        for (int i = 0; i < 3; i++)
        {
            this.base[i].add(start.get(i));
        }

        if (this.progress != null)
        {
            this.progress.add(progress);
        }

        this.left.add(followed.invert().mul(place));
    }

    private Vector3d getStart(Matrix4d place)
    {
        if (this.location == null)
        {
            return place.getTranslation(new Vector3d());
        }

        Vector3d own = this.host.node.getOwnPlace().div(MineimatorPlacement.BLOCK);

        return own.set(own.x, own.z, own.y);
    }

    /** Where what it follows puts it. */
    private Matrix4f resolve(Matrix4f start, float progress)
    {
        List<ConstraintRequest> requests = new ArrayList<>();

        if (this.curve != null)
        {
            this.curve.update();
            this.along.progress.set(progress);
        }

        for (ConstraintModifier constraint : this.constraints)
        {
            constraint.contributeConstraint(
                (source, uid, member, influence, places, goal) -> requests.add(new ConstraintRequest(source, Integer.parseInt(uid), member, influence, places, goal)), NOW
            );
        }

        return AnchorResolver.resolve(new AnchorResolver.Source()
        {
            @Override
            public AnchorResolver.Node node(int replay)
            {
                return new AnchorResolver.Node(new Matrix4f(MineimatorFollower.this.targets.get(replay).getWorld()), new ActorHold(new Anchor()));
            }

            @Override
            public Matrix4f attachment(int replay, String path)
            {
                return null;
            }

            @Override
            public PathForm path(int replay, String attachment)
            {
                return MineimatorFollower.this.curve == null ? null : MineimatorFollower.this.curve.getForm();
            }
        }, new ActorHold(new Anchor(), requests), start).matrix();
    }

    /** Whether to follow takes no more keyframes than to say where it is. */
    boolean isBetter()
    {
        if (this.better == null)
        {
            int count = Math.max(this.left.getCount(), this.progress == null ? 1 : this.progress.getKeys().size());

            for (int i = 0; this.curve == null && i < 3; i++)
            {
                int moves = this.base[i].getKeys().size();

                count = Math.max(count, moves);
            }

            this.better = count <= this.host.place.getCount();
        }

        return this.better;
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
        Replay replay = replays.get(this.host);

        if (this.curve != null)
        {
            this.writeProgress(project, replay);
        }
        else
        {
            List<KeyframeChannel<Double>> channels = List.of(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z);

            for (int i = 0; i < 3; i++)
            {
                double from = origin.get(i);

                channels.get(i).removeAll();
                MineimatorTracks.write(channels.get(i), project, this.base[i].getKeys(), (value) -> from + value[0]);
            }
        }

        for (int i = 0; i < this.constraints.size(); i++)
        {
            ConstraintModifier constraint = this.constraints.get(i);
            MineimatorHost target = this.targets.get(i);

            constraint.targetReplay.set(replays.get(getRoot(target)).ensureUid());
            constraint.targetMember.set(FormUtils.getPath(target.form));
            replay.contextModifiers.addModifier(constraint);
        }
    }

    @SuppressWarnings("unchecked")
    private void writeProgress(MineimatorProject project, Replay replay)
    {
        List<MineimatorRecording.Key> keys = this.progress.getKeys();

        this.along.progress.set((float) keys.get(0).value()[0]);

        if (keys.size() > 1)
        {
            String path = ModifierKeyframePaths.path(this.along.instanceId.get(), this.along.progress.getId());

            MineimatorTracks.write((KeyframeChannel<Float>) replay.modifierKeyframes.getOrCreate(path, KeyframeFactories.FLOAT), project, keys, (value) -> (float) value[0]);
        }
    }
}
