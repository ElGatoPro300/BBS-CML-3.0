package mchorse.bbs_mod.modifiers.material;

import java.util.List;

/**
 * Which faces a material draws (the {@code culling} option of the Material modifier is the index): the one the model says, only the front
 * faces, or both sides. Zero-UI, pure data; the indices are saved in the keys, so their order is fixed.
 */
public enum MaterialCulling
{
    /** What the model says: nothing is changed. */
    MODEL("model"),
    /** The back faces are not drawn. */
    ON("on"),
    /** Both sides are drawn. */
    OFF("off");

    public static final List<String> OPTIONS = List.of(MODEL.id, ON.id, OFF.id);

    public final String id;

    MaterialCulling(String id)
    {
        this.id = id;
    }

    public static MaterialCulling fromIndex(int index)
    {
        MaterialCulling[] all = values();

        return all[Math.max(0, Math.min(all.length - 1, index))];
    }

    /** @return whether the faces are culled, given what the draw would do without this option */
    public boolean resolve(boolean modelCulling)
    {
        return this == MODEL ? modelCulling : this == ON;
    }
}
