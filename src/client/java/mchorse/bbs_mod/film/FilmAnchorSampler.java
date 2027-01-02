package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayKeyframes;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.constraint.ConstraintReadings;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;
import mchorse.bbs_mod.modifiers.constraint.LimbConstraints;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.world.level.Level;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Samples a chosen film frame on private forms, without seeking the live film or executing world actions. */
public final class FilmAnchorSampler implements AnchorResolver.Source
{
    private record Sample(AnchorResolver.Node node, StubEntity entity, float transition) {}

    private final Film film;
    private final float tick;
    private final Level world;
    private final Vector3d origin = new Vector3d();
    private final Map<Integer, Sample> samples = new HashMap<>();
    private final Map<Integer, MatrixCache> attachments = new HashMap<>();
    /** The ones whose constraints were worked out, or are being. */
    private final Set<Integer> constrained = new HashSet<>();

    /** Its matrices are relative to where the owner stands, so they stay exact far from the origin of the world. */
    public FilmAnchorSampler(Film film, float tick, Level world, int owner)
    {
        this(film, tick, world);

        if (owner >= 0 && owner < film.replays.getList().size())
        {
            Replay replay = film.replays.getList().get(owner);
            float local = this.localTick(replay);

            this.origin.set(replay.keyframes.x.interpolate(local), replay.keyframes.y.interpolate(local), replay.keyframes.z.interpolate(local));
        }
    }

    private FilmAnchorSampler(Film film, float tick, Level world)
    {
        this.film = film;
        this.tick = Math.max(0F, tick);
        this.world = world;
    }

    /**
     * The matrices of the forms of a replay as they are posed at a tick, its modifiers included, on private copies of the forms.
     * It leaves the pose of the shared models as that tick has it, so it is not to be asked for in the middle of a draw. What is inside
     * a framebuffer form is given in the space of the buffer, so the forms there keep their layout among themselves.
     */
    public static MatrixCache posedMatrices(Replay replay, float tick, Level world)
    {
        FilmAnchorSampler sampler = new FilmAnchorSampler(null, tick, world);
        Sample sample = sampler.create(replay);
        Form form = sample.entity().getForm();

        try
        {
            return FormUtilsClient.collectMatrices(form, sample.entity(), sample.transition(), true);
        }
        finally
        {
            FilmModifierPlayback.clearTree(form);
        }
    }

    @Override
    public Vector3d origin()
    {
        return new Vector3d(this.origin);
    }

    @Override
    public AnchorResolver.Node node(int replay)
    {
        Sample sample = this.sample(replay);
        return sample == null ? null : sample.node();
    }

    @Override
    public PathForm path(int replay, String attachment)
    {
        Sample sample = this.sample(replay);

        return sample == null ? null : PathForm.find(sample.entity().getForm(), attachment);
    }

    @Override
    public Matrix4f groupTransform(int replay)
    {
        Replay member = this.film.replays.getList().get(replay);
        return GroupApplication.transform(member, this.localTick(member));
    }

    @Override
    public Matrix4f attachment(int replay, String path)
    {
        Sample sample = this.sample(replay);

        return sample == null ? null : this.getMatrices(replay, sample).get(path).attachment();
    }

    @Override
    public Vector3f tail(int replay, String path)
    {
        Sample sample = this.sample(replay);

        return sample == null ? null : ConstraintReadings.getTail(sample.entity().getForm(), path);
    }

    @Override
    public ConstraintReading reading(int replay, String path)
    {
        Sample sample = this.sample(replay);

        return sample == null ? ConstraintReading.plain() : ConstraintReadings.read(sample.entity().getForm(), this.getMatrices(replay, sample), path);
    }

    private MatrixCache getMatrices(int replay, Sample sample)
    {
        MatrixCache known = this.attachments.get(replay);

        if (known != null)
        {
            return known;
        }

        /* What its constraints look at can look at it: they see it without them, and that is not kept */
        boolean first = this.constrained.add(replay);

        if (first)
        {
            this.constrain(replay, sample);
        }

        MatrixCache matrices = FormUtilsClient.collectMatrices(sample.entity().getForm(), sample.entity(), sample.transition());

        if (first)
        {
            this.attachments.put(replay, matrices);
        }

        return matrices;
    }

    private void constrain(int replay, Sample sample)
    {
        Form form = sample.entity().getForm();

        if (LimbConstraints.hasAny(form))
        {
            Matrix4f actor = new Matrix4f(AnchorResolver.resolve(this, sample.node().hold(), sample.node().matrix(), replay).matrix());
            Matrix4f group = this.groupTransform(replay);

            FilmConstraintTargets.set(form, this, group == null ? actor : actor.mul(group));
        }
    }

    private float localTick(Replay replay)
    {
        return replay.looping.get() > 0 ? this.tick % replay.looping.get() : this.tick;
    }

    private Sample sample(int index)
    {
        if (index < 0 || index >= this.film.replays.getList().size())
        {
            return null;
        }
        Replay replay = this.film.replays.getList().get(index);
        if (!replay.enabled.get() || replay.form.getOriginalValue() == null)
        {
            return null;
        }
        return this.samples.computeIfAbsent(index, key -> this.create(replay));
    }

    private Sample create(Replay replay)
    {
        Form form = FormUtils.copy(replay.form.getOriginalValue());
        StubEntity entity = new StubEntity(this.world);
        entity.setForm(form);
        int whole = (int) Math.floor(this.tick);
        float fraction = this.tick - whole;
        boolean animated = this.prepare(form);
        if (animated)
        {
            replay.keyframes.apply(replay.getTick(0), entity);
            replay.properties.applyProperties(form, replay.getTick(0));
            this.prepare(form);
            for (int tick = 1; tick <= whole; tick++)
            {
                entity.update();
                int local = replay.getTick(tick);
                replay.keyframes.apply(local, entity);
                replay.properties.applyProperties(form, local);
                this.tickModels(form, entity);
            }
        }
        ReplayKeyframes.ChannelTime time = FilmModifierPlayback.movementTime(replay, form);
        float local = this.localTick(replay);
        replay.keyframes.apply(replay.getTick(whole + (fraction > 0F ? 1 : 0)), entity, null, time);
        if (fraction == 0F)
        {
            entity.setPrevX(entity.getX());
            entity.setPrevY(entity.getY());
            entity.setPrevZ(entity.getZ());
            entity.setPrevYaw(entity.getYaw());
            entity.setPrevHeadYaw(entity.getHeadYaw());
            entity.setPrevBodyYaw(entity.getBodyYaw());
            entity.setPrevPitch(entity.getPitch());
        }
        /* The same passes, in the same order, as a frame of the film (see BaseFilmController) */
        FilmModifierPlayback.applyProperties(replay, form, local);
        FilmModifierPlayback.apply(form, replay, local);
        Set<String> tracks = FilmModifierPlayback.entityTransformTracks(replay);
        FilmModifierPlayback.applyEntityTransformOverlays(entity, replay, local, tracks);
        Matrix4f matrix = new Matrix4f().translation((float) (this.channel(replay, "x", replay.keyframes.x, time, tracks, local) - this.origin.x),
            (float) (this.channel(replay, "y", replay.keyframes.y, time, tracks, local) - this.origin.y),
            (float) (this.channel(replay, "z", replay.keyframes.z, time, tracks, local) - this.origin.z))
            .rotateY(MathUtils.toRad((float) -this.channel(replay, "bodyYaw", replay.keyframes.bodyYaw, time, tracks, local)));
        return new Sample(new AnchorResolver.Node(matrix, form.getHold()), entity, fraction);
    }

    /** A channel of the movement as the film shows it: at the time a Step reads it, or with the modifiers bound to it. */
    private double channel(Replay replay, String id, KeyframeChannel<Double> channel, ReplayKeyframes.ChannelTime time, Set<String> tracks, float tick)
    {
        return tracks.contains(id)
            ? FilmModifierPlayback.overlayEntityChannel(id, channel.interpolate(tick).floatValue(), replay, tick)
            : channel.interpolate(time.of(id, tick));
    }

    private boolean prepare(Form form)
    {
        boolean animated = false;
        if (form instanceof ModelForm && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            renderer.ensureAnimator(0F);
            animated = true;
        }
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                animated |= this.prepare(part.getForm());
            }
        }
        return animated;
    }

    private void tickModels(Form form, IEntity entity)
    {
        for (BodyPart part : form.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                this.tickModels(part.getForm(), part.useTarget.get() ? entity : part.getEntity());
                part.getEntity().update();
            }
        }
        if (form instanceof ModelForm && FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
        {
            renderer.tick(entity);
        }
    }
}
