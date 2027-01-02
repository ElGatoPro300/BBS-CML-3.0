package mchorse.bbs_mod.film;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.Replays;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.AnchorResolver;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.renderers.constraint.ConstraintReadings;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.modifiers.constraint.ConstraintReading;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Supplies one evaluation's entity and bone matrices to the shared anchor resolver. */
public final class FilmAnchorResolver implements AnchorResolver.Source
{
    private final IntObjectMap<IEntity> entities;
    private final double cameraX;
    private final double cameraY;
    private final double cameraZ;
    private final float transition;
    private final Map<Integer, AnchorResolver.Node> nodes = new HashMap<>();
    private final Map<Integer, MatrixCache> attachments = new HashMap<>();
    private final Map<String, PathForm> pastPaths = new HashMap<>();
    private List<Replay> past;
    private float pastTick;

    public FilmAnchorResolver(IntObjectMap<IEntity> entities, double x, double y, double z, float transition)
    {
        this.entities = entities;
        this.cameraX = x;
        this.cameraY = y;
        this.cameraZ = z;
        this.transition = transition;
    }

    /** Reads the paths with the points they had at another moment, for what draws an actor where it was. The actors stay where they are now. */
    public FilmAnchorResolver at(Replay replay, float tick)
    {
        this.past = replay != null && replay.getParent() instanceof Replays replays ? replays.getList() : null;
        this.pastTick = tick;

        return this;
    }

    @Override
    public Vector3d origin()
    {
        return new Vector3d(this.cameraX, this.cameraY, this.cameraZ);
    }

    @Override
    public AnchorResolver.Node node(int replay)
    {
        IEntity entity = this.entities.get(replay);
        if (entity == null)
        {
            return null;
        }
        return this.nodes.computeIfAbsent(replay, key ->
        {
            Form form = entity.getForm();
            return new AnchorResolver.Node(BaseFilmController.getMatrixForRenderWithRotation(entity,
                this.cameraX, this.cameraY, this.cameraZ, this.transition), form == null ? new ActorHold(new Anchor()) : form.getHold());
        });
    }

    @Override
    public PathForm path(int replay, String attachment)
    {
        IEntity entity = this.entities.get(replay);
        PathForm path = entity == null ? null : PathForm.find(entity.getForm(), attachment);

        return path == null || this.past == null ? path : this.pastPaths.computeIfAbsent(replay + "/" + attachment, (key) -> this.getPastPath(path, replay, attachment));
    }

    /** The path with its points where they were at the moment that is worked out; the live one when nothing changes them. */
    private PathForm getPastPath(PathForm now, int index, String attachment)
    {
        Replay replay = index < this.past.size() ? this.past.get(index) : null;
        Form source = replay == null ? null : replay.form.get();

        if (source == null || replay.properties.properties.values().stream().noneMatch((channel) -> channel.getKeyframes().size() > 1))
        {
            return now;
        }

        Form form = FormUtils.copy(source);

        FilmModifierPlayback.applyProperties(replay, form, replay.looping.get() > 0 ? this.pastTick % replay.looping.get() : this.pastTick);

        PathForm path = PathForm.find(form, attachment);

        return path == null ? now : path;
    }

    @Override
    public Matrix4f groupTransform(int replay)
    {
        return FilmEntities.groupTransform(this.entities, replay);
    }

    @Override
    public Matrix4f attachment(int replay, String path)
    {
        IEntity entity = this.entities.get(replay);
        Form form = entity == null ? null : entity.getForm();
        if (form == null)
        {
            return null;
        }
        return this.getMatrices(replay).get(path).attachment();
    }

    private MatrixCache getMatrices(int replay)
    {
        return this.attachments.computeIfAbsent(replay, key -> FilmEntities.matrices(this.entities, replay, this.transition));
    }

    @Override
    public Vector3f tail(int replay, String path)
    {
        IEntity entity = this.entities.get(replay);

        return entity == null ? null : ConstraintReadings.getTail(entity.getForm(), path);
    }

    @Override
    public ConstraintReading reading(int replay, String path)
    {
        IEntity entity = this.entities.get(replay);

        return entity == null || entity.getForm() == null ? ConstraintReading.plain() : ConstraintReadings.read(entity.getForm(), this.getMatrices(replay), path);
    }
}
