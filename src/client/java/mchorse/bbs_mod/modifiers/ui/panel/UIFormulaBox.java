package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The text field of a formula of a Math or Replace modifier. It turns red while the text does not parse (or names a variable of the
 * timeline that the host cannot read) and says why in its tooltip; the text is committed when the field loses focus, so a key or a
 * stored value is written once and not once per letter, and the mark follows every letter.
 */
public class UIFormulaBox extends UITextbox
{
    private final IKey tip;
    private final ModifierFormulaHighlighter highlighter = new ModifierFormulaHighlighter();

    private Function<String, ModifierFormula.Error> validator = (text) -> null;
    private Function<String, List<String>> unknown = (text) -> List.of();

    public UIFormulaBox(IKey tip, Consumer<String> commit)
    {
        super(1000, commit);

        this.tip = tip;
        this.delayedInput();
        this.tooltip(tip);
    }

    /** Tells the field how to judge a text: the first error of the formula (or {@code null}) and the timeline variables it cannot read. */
    public UIFormulaBox judge(Function<String, ModifierFormula.Error> validator, Function<String, List<String>> unknown)
    {
        this.validator = validator == null ? (text) -> null : validator;
        this.unknown = unknown == null ? (text) -> List.of() : unknown;

        return this;
    }

    /** Shows a text (without committing it) and marks it. */
    public void showFormula(String text)
    {
        this.setText(text);
        this.mark(text);
    }

    @Override
    protected void userInput(String string)
    {
        super.userInput(string);
        this.mark(string);
    }

    private void mark(String text)
    {
        List<String> missing = this.unknown.apply(text);

        boolean invalid = this.validator.apply(text) != null;
        boolean valid = !invalid && missing.isEmpty();

        /* A valid formula is coloured like the particle MoLang while it is not being typed in; an invalid one stays red */
        this.textbox.setHighlighter(valid ? this.highlighter : null);

        if (invalid)
        {
            this.setColor(Colors.RED, true);
            this.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_RULES_INVALID_EXPRESSION);
        }
        else if (!missing.isEmpty())
        {
            this.setColor(Colors.RED, true);
            this.tooltip(UIKeys.FILM_VARIABLES_UNKNOWN.format(String.join(", ", missing)));
        }
        else
        {
            this.setColor(Colors.WHITE, true);
            this.tooltip(this.tip);
        }
    }
}
