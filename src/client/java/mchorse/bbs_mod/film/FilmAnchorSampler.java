package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.world.World;

import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/** Samples a chosen film frame on private forms, without seeking the live film or executing world actions. */
public final class FilmAnchorSampler implements AnchorResolver.Source
{
    private record Sample(AnchorResolver.Node node, StubEntity entity, float transition) {}

    private final Film film;
    private final float tick;
    private final World world;
    private final Map<Integer, Sample> samples = new HashMap<>();
    private final Map<Integer, MatrixCache> attachments = new HashMap<>();

    public FilmAnchorSampler(Film film, float tick, World world)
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
    public static MatrixCache posedMatrices(Replay replay, float tick, World world)
    {
        FilmAnchorSampler sampler = new FilmAnchorSampler(null, tick, world);
        Sample sample = sampler.create(replay);
        Form form = sample.entity().getForm();
        float local = sampler.localTick(replay);

        FilmModifierPlayback.apply(form, replay, local);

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
    public AnchorResolver.Node node(int replay)
    {
        Sample sample = this.sample(replay);
        return sample == null ? null : sample.node();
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
        if (sample == null)
        {
            return null;
        }
        return this.attachments.computeIfAbsent(replay, index -> FormUtilsClient.collectMatrices(sample.entity().getForm(), sample.entity(), sample.transition())).get(path).attachment();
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
        replay.keyframes.apply(replay.getTick(whole + (fraction > 0F ? 1 : 0)), entity);
        float local = this.localTick(replay);
        replay.properties.applyProperties(form, local);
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
        Matrix4f matrix = new Matrix4f().translation(replay.keyframes.x.interpolate(local).floatValue(),
            replay.keyframes.y.interpolate(local).floatValue(), replay.keyframes.z.interpolate(local).floatValue())
            .rotateY(MathUtils.toRad(-replay.keyframes.bodyYaw.interpolate(local).floatValue()));
        return new Sample(new AnchorResolver.Node(matrix, form.anchor.get()), entity, fraction);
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
