package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.camera.clips.modifiers.MathClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.types.variables.VariableRule;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where a variable of the timeline is named. Renaming or removing a track does not rewrite the formulas that read it (D-V10), so
 * the editor tells the author how many places still use the name: the field expressions of the modifier parameters, the rules of
 * the Variables modifiers and the camera Math clips of a film. A best-effort text scan, not a parse: a name counts when it
 * appears as a whole name. Zero-UI.
 */
public final class VariableReferences
{
    private VariableReferences()
    {
    }

    /**
     * How many times a formula name ({@code bbs.global.speed}) appears as a whole name in the texts: not as the start of a longer
     * name ({@code bbs.global.speed2}).
     */
    public static int count(String formulaName, Collection<String> texts)
    {
        if (formulaName == null || formulaName.isEmpty() || texts == null)
        {
            return 0;
        }

        int count = 0;

        for (String text : texts)
        {
            int from = 0;

            while (text != null && (from = text.indexOf(formulaName, from)) >= 0)
            {
                int end = from + formulaName.length();
                boolean before = from == 0 || !isNamePart(text.charAt(from - 1)) && text.charAt(from - 1) != '.';
                boolean after = end >= text.length() || !isNamePart(text.charAt(end));

                if (before && after)
                {
                    count += 1;
                }

                from = end;
            }
        }

        return count;
    }

    private static final Pattern TIMELINE_NAME = Pattern.compile("bbs\\.(?:local|global)\\.[A-Za-z_][A-Za-z0-9_]*");

    /**
     * The variables of the timeline a text names that do not exist, each once, in the order they appear (for the red mark in the
     * formula editors).
     *
     * @param exists whether a formula name ({@code bbs.global.speed}) can be read
     */
    public static List<String> unknown(String text, Predicate<String> exists)
    {
        List<String> names = new ArrayList<>();

        if (text == null || text.isEmpty())
        {
            return names;
        }

        Matcher matcher = TIMELINE_NAME.matcher(text);

        while (matcher.find())
        {
            String name = matcher.group();
            boolean before = matcher.start() == 0 || !isNamePart(text.charAt(matcher.start() - 1)) && text.charAt(matcher.start() - 1) != '.';

            if (before && !exists.test(name) && !names.contains(name))
            {
                names.add(name);
            }
        }

        return names;
    }

    /** The formula texts of a film: every field expression, every rule of a Variables modifier and every camera Math clip. */
    public static List<String> texts(Film film)
    {
        List<String> texts = new ArrayList<>();

        if (film == null)
        {
            return texts;
        }

        collect(film.clipModifierKeyframes, texts);
        collect(film.clipModifiers, texts);

        for (Clip clip : film.camera.get())
        {
            if (clip instanceof MathClip math)
            {
                texts.add(math.expression.toString());
            }
        }

        for (Replay replay : film.replays.getAllTyped())
        {
            collect(replay.modifierKeyframes, texts);
            collect(replay.contextModifiers, texts);
            collect(replay.form.get(), texts);
        }

        return texts;
    }

    /** The formula texts of an animation state and of the form it animates (the modifiers of the state and of the form). */
    public static List<String> texts(AnimationState state, Form form)
    {
        List<String> texts = new ArrayList<>();

        if (state != null)
        {
            collect(state.modifierKeyframes, texts);
            collect(state.contextModifiers, texts);
        }

        collect(form, texts);

        return texts;
    }

    private static void collect(ModifierKeyframeMaps maps, List<String> texts)
    {
        texts.addAll(maps.expressionTexts());
    }

    private static void collect(Form form, List<String> texts)
    {
        if (form == null)
        {
            return;
        }

        collect(form.modifiers, texts);

        for (BodyPart part : form.parts.getAllTyped())
        {
            collect(part.getForm(), texts);
        }
    }

    private static void collect(ModifierStack stack, List<String> texts)
    {
        for (Modifier modifier : stack.getAllTyped())
        {
            if (modifier instanceof VariablesModifier variables)
            {
                for (VariableRule rule : variables.rules.getAllTyped())
                {
                    texts.add(rule.condition.get());
                    texts.add(rule.expression.get());
                }
            }
        }
    }

    private static boolean isNamePart(char c)
    {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
