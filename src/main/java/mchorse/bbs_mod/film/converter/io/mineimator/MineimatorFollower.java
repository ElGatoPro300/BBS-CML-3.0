package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlacement;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorPlaces;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.values.ValueActorLink;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * An object that follows a path or takes something from another one, which goes on doing it here. What this mod does with that is
 * done at each frame, and only what is left to be where the project says is recorded: that is always right, and little when both do
 * the same.
 */
final class MineimatorFollower
{
    private static final double PLACE = 0.0025D;
    /** How far along its path it can be from where it should, in blocks: Mine-imator does not go at an even speed. */
    private static final double ALONG = 0.06D;

    private final MineimatorHost host;
    /** The objects it follows. What it follows them with calls them by their place here. */
    private final List<MineimatorHost> targets = new ArrayList<>();
    /** The path it is anchored to, or {@code null}. */
    private MineimatorCurve curve;
    private ActorLinks links = new ActorLinks(new ActorLink(), new ActorLink(), new ActorLink(), new ActorLink());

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
            follower.targets.add(path);
            follower.curve = path.curve;
            follower.progress = MineimatorRecording.ofNumber(host.node, ALONG / Math.max(ALONG, path.curve.getForm().getCurve().getLength()));

            return follower;
        }

        follower.link(hosts, ActorLinks.Kind.TURN, MineimatorValue.ROT_TARGET, MineimatorValue.COPY_ROT_BLEND, MineimatorValue.COPY_ROT_X);
        follower.link(hosts, ActorLinks.Kind.PLACE, MineimatorValue.POS_TARGET, MineimatorValue.COPY_POS_BLEND, MineimatorValue.COPY_POS_X);
        follower.link(hosts, ActorLinks.Kind.LOOK, MineimatorValue.LOOK_AT_TARGET, MineimatorValue.LOOK_AT_BLEND, null);
        follower.link(hosts, ActorLinks.Kind.SIZE, MineimatorValue.SCALE_TARGET, MineimatorValue.COPY_SCALE_BLEND, MineimatorValue.COPY_SCALE_X);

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

    /** @param axes the first of the three values that say in which axes, or {@code null} for all of them */
    private void link(Map<MineimatorNode, MineimatorHost> hosts, ActorLinks.Kind kind, MineimatorValue target, MineimatorValue amount, MineimatorValue axes)
    {
        MineimatorHost other = hosts.get(this.host.node.getConstantTarget(target));
        Vector3d picked = axes == null ? new Vector3d(1D) : this.host.node.getConstantVector(axes);

        if (other == null || getRoot(other) == this.host || picked == null || !(this.host.node.getConstant(amount) instanceof Number number))
        {
            return;
        }

        ActorLink link = new ActorLink();

        link.actor = this.targets.size();
        link.amount = number.floatValue();
        /* The height is Y here */
        link.x = picked.x != 0D;
        link.y = picked.z != 0D;
        link.z = picked.y != 0D;

        if (kind == ActorLinks.Kind.PLACE)
        {
            link.offset.set(this.getOffset());
        }

        this.targets.add(other);
        this.links = this.links.with(kind, link);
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
        ActorLink link = this.links.place();

        if (link.actor == ActorLink.NO_ACTOR)
        {
            return;
        }

        MineimatorHost other = this.targets.get(link.actor);
        Vector3d object = MineimatorPlacement.toBlocks(MineimatorPlacement.toFile(other.node.getMatrix())).getTranslation(new Vector3d());

        link.offset.add(object.sub(other.getWorld().getTranslation(new Vector3d())).get(new Vector3f()));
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
        if (this.links.place().actor == ActorLink.NO_ACTOR)
        {
            return place.getTranslation(new Vector3d());
        }

        Vector3d own = this.host.node.getOwnPlace().div(MineimatorPlacement.BLOCK);

        return own.set(own.x, own.z, own.y);
    }

    /** Where what it follows puts it. */
    private Matrix4f resolve(Matrix4f start, float progress)
    {
        Anchor anchor = this.curve == null ? new Anchor() : new Anchor(0, "", false, true);

        if (this.curve != null)
        {
            this.curve.update();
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
                return MineimatorFollower.this.curve.getForm();
            }
        }, new ActorHold(anchor, progress, this.links), start).matrix();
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

    /** How far along its path it is, or {@code null} when it follows none. */
    MineimatorRecording getProgress()
    {
        return this.progress;
    }

    /**
     * Makes the actor follow the others, once they all have one.
     *
     * @param origin where the center of the project is in the world, in blocks
     */
    void write(Film film, MineimatorProject project, Map<MineimatorHost, Replay> replays, Vector3d origin)
    {
        Replay replay = replays.get(this.host);
        Form form = this.host.getOuterForm();

        if (this.curve != null)
        {
            MineimatorHost path = this.targets.get(0);

            form.anchor.set(new Anchor(getActor(film, replays, path), FormUtils.getPath(path.form), false, true));

            return;
        }

        List<KeyframeChannel<Double>> channels = List.of(replay.keyframes.x, replay.keyframes.y, replay.keyframes.z);

        for (int i = 0; i < 3; i++)
        {
            double from = origin.get(i);

            channels.get(i).removeAll();
            MineimatorTracks.write(channels.get(i), project, this.base[i].getKeys(), (value) -> from + value[0]);
        }

        for (ActorLinks.Kind kind : ActorLinks.Kind.values())
        {
            ActorLink link = this.links.get(kind).copy();

            if (link.actor != ActorLink.NO_ACTOR)
            {
                MineimatorHost target = this.targets.get(link.actor);

                link.actor = getActor(film, replays, target);
                link.attachment = FormUtils.getPath(target.form);
                ((ValueActorLink) form.get(kind.track)).set(link);
            }
        }
    }

    private static int getActor(Film film, Map<MineimatorHost, Replay> replays, MineimatorHost host)
    {
        return film.replays.getList().indexOf(replays.get(getRoot(host)));
    }
}
