package mchorse.bbs_mod.film;

import mchorse.bbs_mod.effects.color.render.ColorReplayView;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Matrix4d;

import io.netty.util.collection.IntObjectMap;

import java.util.List;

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

    @Override
    public Matrix4d replayToWorld(String uid, boolean rotation)
    {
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

            Matrix4d matrix = new Matrix4d().translation(
                Lerps.lerp(entity.getPrevX(), entity.getX(), this.transition),
                Lerps.lerp(entity.getPrevY(), entity.getY(), this.transition),
                Lerps.lerp(entity.getPrevZ(), entity.getZ(), this.transition)
            );

            if (rotation)
            {
                matrix.rotateY(MathUtils.toRad(-Lerps.lerp(entity.getPrevBodyYaw(), entity.getBodyYaw(), this.transition)));
            }

            return matrix;
        }

        return null;
    }
}
