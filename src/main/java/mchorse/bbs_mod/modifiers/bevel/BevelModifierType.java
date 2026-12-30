package mchorse.bbs_mod.modifiers.bevel;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.motion.MotionModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.Objects;

/** Type of {@link BevelModifier}. */
public class BevelModifierType extends MotionModifierType
{
    private static final List<String> DOPE_PARAMS = List.of("size", "envelope");

    public BevelModifierType()
    {
        /* The table is registered when its class is first used: later than the first walk, that one would not collect it */
        Objects.requireNonNull(BevelTable.CAPABILITY);
    }

    @Override
    public Link getId()
    {
        return BevelModifier.ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.DEFORM;
    }

    @Override
    public Modifier create()
    {
        return new BevelModifier();
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public boolean showsDopeParam(Modifier modifier, String paramId)
    {
        return true;
    }

    @Override
    public String dopeLayoutKey(Modifier modifier)
    {
        return "";
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return BevelVariables.ALL;
    }

    /** Only what is made of boxes has edges to round. */
    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        return form == null || form.hasBoxes
            ? ModifierCompatibility.OK
            : new ModifierCompatibility(ModifierCompatibilityReason.INCOMPATIBLE_FORM_TYPE, form.formTypeId);
    }
}
