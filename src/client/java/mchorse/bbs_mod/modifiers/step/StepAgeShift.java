package mchorse.bbs_mod.modifiers.step;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * How far behind the real clock the age of an entity has been put by the Procedural group of a Step while it is drawn. The age and
 * the partial tick are what the animators and the physics read, so a part that has its own chip (the physics) asks for the real
 * clock here and applies its own group. Set at the start of a draw and cleared at its end, on the render thread only.
 */
public final class StepAgeShift
{
    private static final Map<Object, Float> SHIFTS = new IdentityHashMap<>();

    private StepAgeShift()
    {}

    /** @param shift ticks the held clock is behind the real one */
    public static void set(Object entity, float shift)
    {
        if (entity != null)
        {
            SHIFTS.put(entity, shift);
        }
    }

    public static void clear(Object entity)
    {
        if (entity != null)
        {
            SHIFTS.remove(entity);
        }
    }

    /** @return the ticks to add to the clock the entity shows to get the real one (zero when nothing is held) */
    public static float of(IEntity entity)
    {
        if (entity == null || SHIFTS.isEmpty())
        {
            return 0F;
        }

        Float shift = SHIFTS.get(entity);

        if (shift == null && entity instanceof MCEntity wrapper)
        {
            shift = SHIFTS.get(wrapper.getMcEntity());
        }

        return shift == null ? 0F : shift;
    }
}
