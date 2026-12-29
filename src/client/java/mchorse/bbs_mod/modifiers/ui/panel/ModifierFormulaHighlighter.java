package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;
import mchorse.bbs_mod.ui.framework.elements.input.text.highlighting.BaseSyntaxHighlighter;

import java.util.HashSet;
import java.util.Set;

/**
 * Colours of the formulas of the modifiers (keyed expressions, Math and Replace), the way the particle editor colours
 * MoLang. The names come from {@link ModifierMathBuilder} itself, so a function added there is coloured without an edit
 * here: the functions it knows, the first part of its variable names ({@code var}, {@code bbs}) and its constants.
 * Names the builder only creates on demand (instance and timeline variables) read as identifiers.
 */
public class ModifierFormulaHighlighter extends BaseSyntaxHighlighter
{
    public ModifierFormulaHighlighter()
    {
        super();

        ModifierMathBuilder builder = new ModifierMathBuilder();
        Set<String> namespaces = new HashSet<>();
        Set<String> constants = new HashSet<>();

        for (String name : builder.variables.keySet())
        {
            int dot = name.indexOf('.');

            if (dot > 0)
            {
                namespaces.add(name.substring(0, dot));
            }
            else
            {
                constants.add(name);
            }
        }

        /* The timeline variables (bbs.local.<id>, bbs.global.<id>) are only registered when a formula names them */
        namespaces.add("bbs");
        /* And the loudness of the film (sound, sound.low) */
        namespaces.add(SoundBand.ALL.variable);

        this.secondaryKeywords = namespaces;
        this.identifierKeywords = new HashSet<>(builder.functions.keySet());
        this.typeKeyswords = constants;
        this.identifyFunctions = false;
    }
}
