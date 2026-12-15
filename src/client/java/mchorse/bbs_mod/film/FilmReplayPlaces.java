package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Matrix4d;

import io.netty.util.collection.IntObjectMap;

import java.util.List;
import java.util.Map;

/** Supplies the position of the replays of a film, by uid, to the masks that follow one. */
public final class FilmReplayPlaces implements ColorReplayView.Source
{
    private final List<Replay> replays;
    private final IntObjectMap<IEntity> entities;
    private final float transition;

    public FilmReplayPlaces(List<Replay> replays, IntObjectMap<IEntity> entities, float transition)
    {
        this.replays = replays;
        this.entities = entities;
        this.transition = transition;
    }

    /** The places of the film that has this actor entity, or {@code null} when it is the actor of none. */
    public static FilmReplayPlaces ofActor(int entityId, float transition)
    {
        Films films = BBSModClient.getFilms();

        for (Map.Entry<String, Map<String, Integer>> film : films.actors.entrySet())
        {
            if (!film.getValue().containsValue(entityId))
            {
                continue;
            }

            BaseFilmController controller = films.getController(film.getKey());

            if (controller == null)
            {
                BaseFilmController editor = Films.getActiveEditor();

                controller = editor != null && editor.film.getId().equals(film.getKey()) ? editor : null;
            }

            if (controller != null)
            {
                return new FilmReplayPlaces(controller.film.replays.getList(), controller.getEntities(), transition);
            }
        }

        return null;
    }

    /** The index of the replay with that uid, or -1. */
    public int indexOf(String uid)
    {
        for (int i = 0; i < this.replays.size() && !uid.isEmpty(); i++)
        {
            if (uid.equals(this.replays.get(i).uid.get()))
            {
                return i;
            }
        }

        return -1;
    }

    public Replay replay(int index)
    {
        return index >= 0 && index < this.replays.size() ? this.replays.get(index) : null;
    }

    public IEntity entity(int index)
    {
        return index < 0 ? null : this.entities.get(index);
    }

    @Override
    public Matrix4d replayToWorld(String from, String to, float mix, boolean rotation)
    {
        double[] origin = this.place(from);
        double[] target = this.place(to);

        /* A replay that is not there leaves the other one alone: the change only has meaning between two */
        if (origin == null || target == null)
        {
            double[] only = origin == null ? target : origin;

            return only == null ? null : this.matrix(only[0], only[1], only[2], only[3], rotation);
        }

        /* The body yaw takes the short way round */
        double turn = ((target[3] - origin[3]) % 360D + 540D) % 360D - 180D;

        return this.matrix(
            origin[0] + (target[0] - origin[0]) * mix,
            origin[1] + (target[1] - origin[1]) * mix,
            origin[2] + (target[2] - origin[2]) * mix,
            origin[3] + turn * mix,
            rotation
        );
    }

    private Matrix4d matrix(double x, double y, double z, double bodyYaw, boolean rotation)
    {
        Matrix4d matrix = new Matrix4d().translation(x, y, z);

        return rotation ? matrix.rotateY(MathUtils.toRad((float) -bodyYaw)) : matrix;
    }

    /** @return the position and the body yaw (degrees) of the replay with that uid, or {@code null} when there is none or it has no entity */
    private double[] place(String uid)
    {
        if (uid.isEmpty())
        {
            return null;
        }

        for (int i = 0; i < this.replays.size(); i++)
        {
            if (!uid.equals(this.replays.get(i).uid.get()))
            {
                continue;
            }

            IEntity entity = this.entities.get(i);

            if (entity == null)
            {
                return null;
            }

            return new double[] {
                Lerps.lerp(entity.getPrevX(), entity.getX(), this.transition),
                Lerps.lerp(entity.getPrevY(), entity.getY(), this.transition),
                Lerps.lerp(entity.getPrevZ(), entity.getZ(), this.transition),
                Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), this.transition)
            };
        }

        return null;
    }
}
