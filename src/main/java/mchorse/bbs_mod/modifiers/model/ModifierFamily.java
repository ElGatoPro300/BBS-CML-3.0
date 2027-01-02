package mchorse.bbs_mod.modifiers.model;

import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The two families that share a stack: the modifiers, which change a form, and the constraints, which tie it to something else. They are
 * saved together and seen apart (a tab and a category of the timeline each), so whatever shows, moves or runs one of them asks here which
 * ones are its own. A type that is not registered counts as a modifier, and a modifier of a type that is of use to both says its own.
 */
public enum ModifierFamily
{
    MODIFIER,
    CONSTRAINT;

    public final String id = this.name().toLowerCase(Locale.ROOT);

    /** The family with an id, or the modifiers. */
    public static ModifierFamily byId(String id)
    {
        return CONSTRAINT.id.equals(id) ? CONSTRAINT : MODIFIER;
    }

    public static ModifierFamily of(ModifierUiCategory category)
    {
        return category == null ? MODIFIER : category.family;
    }

    public static ModifierFamily of(IModifierType type)
    {
        return type == null ? MODIFIER : of(type.getUiCategory());
    }

    public static ModifierFamily of(Modifier modifier)
    {
        ModifierFamily chosen = modifier == null ? null : modifier.getChosenFamily();

        return chosen == null ? of(ModifierRegistry.INSTANCE.getData(modifier)) : chosen;
    }

    /** Whether a stack of this kind can have it: a clip is not in the scene, so it has no constraints. */
    public boolean availableIn(ModifierStackKind kind)
    {
        return this == MODIFIER || kind != ModifierStackKind.CLIP;
    }

    public boolean has(Modifier modifier)
    {
        return of(modifier) == this;
    }

    /** The modifiers of a list that are of the family, in the same order; all of them when there is no family. */
    public static List<Modifier> filter(List<Modifier> modifiers, ModifierFamily family)
    {
        if (family == null)
        {
            return new ArrayList<>(modifiers);
        }

        List<Modifier> own = new ArrayList<>();

        for (Modifier modifier : modifiers)
        {
            if (family.has(modifier))
            {
                own.add(modifier);
            }
        }

        return own;
    }
}
