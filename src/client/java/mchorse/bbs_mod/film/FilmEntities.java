package mchorse.bbs_mod.film;

import mchorse.bbs_mod.forms.entities.IEntity;

import org.joml.Matrix4f;

import io.netty.util.collection.IntObjectHashMap;
import io.netty.util.collection.IntObjectMap;

import java.util.HashMap;
import java.util.Map;

/** The entities of a film by the index of their replay, with what the anchors need to know about them in the current frame. */
public final class FilmEntities extends IntObjectHashMap<IEntity>
{
    private final Map<Integer, Matrix4f> groups = new HashMap<>();

    /** The transform the groups of a replay put on it this frame, or {@code null} when there is none. */
    public static Matrix4f groupTransform(IntObjectMap<IEntity> entities, int replay)
    {
        return entities instanceof FilmEntities film ? film.groups.get(replay) : null;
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
