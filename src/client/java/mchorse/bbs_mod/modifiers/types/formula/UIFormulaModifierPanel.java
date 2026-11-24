package mchorse.bbs_mod.modifiers.types.formula;

import mchorse.bbs_mod.modifiers.formula.FormulaModifier;
import mchorse.bbs_mod.modifiers.math.ModifierFormula;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.ui.panel.UIFormulaBox;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierPanel;
import mchorse.bbs_mod.modifiers.ui.panel.UIModifierSections;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.List;

/**
 * Inspector for {@link FormulaModifier} (Math and Replace): the formula. On a film it keys the text at the playhead (the track under
 * the modifier in the timeline, which holds the keys the formula changes at); in the form editor it stores it. The scopes, the mask,
 * the targets and the bindings are the common chrome of the Shake.
 */
public class UIFormulaModifierPanel extends UIModifierPanel
{
    public final UIFormulaBox formula;

    private FormulaModifier current;

    public UIFormulaModifierPanel()
    {
        this.formula = new UIFormulaBox(UIKeys.FORMS_EDITORS_MODIFIERS_TIP.get("formula"), this::write)
            .judge(this::validate, this::unknownVariables);

        this.mountLayout();
    }

    @Override
    protected void addTypeControls()
    {
        this.addTypeControl(UIModifierSections.section(
            "formula.value", UIKeys.FORMS_EDITORS_MODIFIERS_FORMULA, true,
            UI.labelRow(UIKeys.FORMS_EDITORS_MODIFIERS_FORMULA, this.formula)
        ));
    }

    @Override
    public void fill(Modifier modifier)
    {
        this.current = modifier instanceof FormulaModifier formula ? formula : null;
        super.fill(modifier);
    }

    @Override
    protected void fillTypeFields()
    {
        if (this.current != null)
        {
            this.formula.showFormula(this.read());
        }
    }

    private String read()
    {
        String stored = this.current.formula.get();

        return this.animatableSink != null ? this.animatableSink.readString(FormulaModifier.FORMULA, stored) : stored;
    }

    private void write(String text)
    {
        if (this.current == null)
        {
            return;
        }

        if (this.animatableSink != null)
        {
            this.animatableSink.writeString(FormulaModifier.FORMULA, text);
        }
        else
        {
            this.current.formula.set(text);
        }
    }

    private ModifierFormula.Error validate(String text)
    {
        return this.current == null ? null : this.current.validate(text, this.hostModifiers());
    }

    /** The variables of the timeline the text names that the host cannot read (they read 0). */
    private List<String> unknownVariables(String text)
    {
        return this.animatableSink == null ? List.of() : this.animatableSink.unknownVariables(text);
    }
}
