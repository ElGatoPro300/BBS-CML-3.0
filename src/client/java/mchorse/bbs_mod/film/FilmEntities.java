package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;

import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.Map;

/** The entities of a film by the index of their replay, with what the anchors need to know about them in the current frame. */
public final class FilmEntities extends IntObjectHashMap<IEntity>
{
    private record Posed(int replay, float transition) {}

    private final Map<Integer, Matrix4f> groups = new HashMap<>();
    /** The matrices of the anchor targets of the pass that is being drawn; {@code null} out of one, when the poses can change. */
    private Map<Posed, MatrixCache> matrices;

    /** The transform the groups of a replay put on it this frame, or {@code null} when there is none. */
    public static Matrix4f groupTransform(IntObjectMap<IEntity> entities, int replay)
    {
        return entities instanceof FilmEntities film ? film.groups.get(replay) : null;
    }

    /** The matrices of the form of a replay, collected once for all the forms anchored to it in a pass. */
    public static MatrixCache matrices(IntObjectMap<IEntity> entities, int replay, float transition)
    {
        IEntity entity = entities.get(replay);

        if (!(entities instanceof FilmEntities film) || film.matrices == null)
        {
            return FormUtilsClient.collectMatrices(entity.getForm(), entity, transition);
        }

        Posed key = new Posed(replay, transition);
        MatrixCache cache = film.matrices.get(key);

        if (cache == null)
        {
            cache = FormUtilsClient.collectMatrices(entity.getForm(), entity, transition);
            film.matrices.put(key, cache);
        }

        return cache;
    }

    /** Draws the film: its poses do not change until this ends. */
    public void drawPass(Runnable draw)
    {
        Map<Posed, MatrixCache> previous = this.matrices;

        this.matrices = new HashMap<>();

        try
        {
            draw.run();
        }
        finally
        {
            this.matrices = previous;
        }
    }

    /** Forgets the transforms of the last frame. */
    public void startFrame()
    {
        this.groups.clear();
    }

    public void setGroupTransform(int replay, Matrix4f transform)
    {
        if (transform != null)
        {
            this.groups.put(replay, transform);
        }
    }
}
