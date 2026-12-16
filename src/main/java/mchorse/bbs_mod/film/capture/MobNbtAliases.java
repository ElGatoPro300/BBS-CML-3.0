package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.NumericType;
import mchorse.bbs_mod.utils.MathUtils;

/**
 * The value that a {@code mob_*} property of the mob form takes for the NBT key that it covers, and the value the property
 * has when nothing said it: used by the capture and by the keys typed or pasted by hand.
 */
public final class MobNbtAliases
{
    private MobNbtAliases()
    {}

    /**
     * @param freezeTicks the ticks of freezing that make a mob fully frozen
     * @return the value of the property for the NBT value, or {@code null} when it cannot be one
     */
    public static Object value(String property, BaseType value, int freezeTicks)
    {
        if (!(value instanceof NumericType number))
        {
            return null;
        }

        switch (property)
        {
            case "mob_charged":
                return number.boolValue();
            case "mob_hurt":
                return number.intValue() > 0;
            case "mob_frozen":
                return MathUtils.clamp(number.floatValue() / Math.max(1, freezeTicks), 0F, 1F);
            case "mob_dye_color":
                return number.intValue() >= 0 && number.intValue() <= 15 ? number.intValue() : -1;
            default:
                return null;
        }
    }

    public static Object defaultValue(String property)
    {
        switch (property)
        {
            case "mob_frozen":
                return 0F;
            case "mob_dye_color":
                return -1;
            default:
                return Boolean.FALSE;
        }
    }
}
