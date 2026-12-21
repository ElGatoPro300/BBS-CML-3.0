package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierNames;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;

/**
 * The name a modifier is shown with: the one the user gave it in the language that is on, else the name of its type.
 */
public final class ModifierLabels
{
    private static final int SHORT_ID = 8;

    private ModifierLabels()
    {
    }

    /** The language the names of the modifiers are read and written in. */
    public static String language()
    {
        String language = BBSSettings.language.get();

        return language == null || language.isEmpty() ? L10n.DEFAULT_LANGUAGE : language;
    }

    /** The name of the type of the modifier in the language that is on. */
    public static String typeName(Modifier modifier)
    {
        IModifierClientDescriptor descriptor = modifier == null ? null : ModifierClientDescriptors.INSTANCE.get(modifier.getType());

        return descriptor == null ? (modifier == null ? "" : modifier.getType().toString()) : descriptor.getDisplayName().get();
    }

    /**
     * The short id of a modifier: its first eight characters, after the prefix of the capture that made it ({@code capture-swirl:}),
     * which would otherwise be all that fits.
     */
    public static String shortId(String id)
    {
        String own = id.substring(id.lastIndexOf(':') + 1);

        return own.length() > SHORT_ID ? own.substring(0, SHORT_ID) : own;
    }

    /** @param fallback the name of the type of the modifier */
    public static IKey of(Modifier modifier, IKey fallback)
    {
        String name = ModifierNames.get(modifier, language());

        return name.isEmpty() ? fallback : IKey.constant(name);
    }
}
