package mchorse.bbs_mod.modifiers.types.motion;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable;

import java.util.List;

/**
 * What the window of the values by limb ({@link MotionLimbsMenu}) says and offers for a type.
 *
 * @param title  the title of the window
 * @param label  the name of what opens it
 * @param values what a limb can have of its own; the first one is marked when no limb has any
 */
public record MotionLimbValues(IKey title, IKey label, List<Value> values)
{
    /**
     * Something that is marked as one thing.
     *
     * @param params what it is made of: one parameter, or the channels of a color
     */
    public record Value(IKey name, IKey tip, List<String> params)
    {
        public static Value of(ExposedVariable variable)
        {
            return new Value(L10n.lang(variable.nameKey()), L10n.lang(variable.descriptionKey()), List.of(variable.id()));
        }
    }
}
