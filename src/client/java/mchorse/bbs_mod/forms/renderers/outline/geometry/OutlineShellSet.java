package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.vao.ModelVAO;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The shells of one model, one set for each distance from the cubes that was asked for (a width, or the accumulated width of
 * a nested layer). It belongs to the model instance and is deleted with it. The distances are rounded to a sixty-fourth of a
 * model pixel, and only the last few are kept, so a width that is animated does not fill the memory of the card.
 */
public final class OutlineShellSet
{
    private static final int MAX_SETS = 6;
    private static final float STEP = 64F;

    private final LinkedHashMap<Integer, Map<ModelGroup, ModelVAO>> sets = new LinkedHashMap<>(8, 0.75F, true);

    /** @return the shell of every group at a distance in model pixels, made on the first request; render thread only */
    public Map<ModelGroup, ModelVAO> get(Model model, float inflate)
    {
        int key = Math.max(1, Math.round(inflate * STEP));
        Map<ModelGroup, ModelVAO> set = this.sets.get(key);

        if (set != null)
        {
            return set;
        }

        set = OutlineShellBuilder.build(model, key / STEP);
        this.sets.put(key, set);

        Iterator<Map<ModelGroup, ModelVAO>> iterator = this.sets.values().iterator();

        while (this.sets.size() > MAX_SETS && iterator.hasNext())
        {
            Map<ModelGroup, ModelVAO> eldest = iterator.next();

            if (eldest == set)
            {
                break;
            }

            iterator.remove();
            deleteAll(eldest);
        }

        return set;
    }

    /** Deletes every VAO; the set can be used again and builds them again. */
    public void delete()
    {
        for (Map<ModelGroup, ModelVAO> set : this.sets.values())
        {
            deleteAll(set);
        }

        this.sets.clear();
    }

    private static void deleteAll(Map<ModelGroup, ModelVAO> set)
    {
        for (ModelVAO vao : set.values())
        {
            vao.delete();
        }
    }
}
