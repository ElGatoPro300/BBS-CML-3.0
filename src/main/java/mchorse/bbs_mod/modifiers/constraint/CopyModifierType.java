package mchorse.bbs_mod.modifiers.constraint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.DopeParamGroup;
import mchorse.bbs_mod.resources.Link;

import java.util.List;
import java.util.function.Supplier;

/** Type of each {@link CopyModifier}. */
public class CopyModifierType extends ConstraintModifierType
{
    private static final List<String> OFFSET = List.of("offset_x", "offset_y", "offset_z");
    private static final List<String> TARGET = List.of(ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER);
    private static final List<String> DOPE_PARAMS = List.of(ConstraintModifier.TARGET_REPLAY, ConstraintModifier.TARGET_MEMBER, "offset_x", "offset_y", "offset_z", "envelope");
    private static final List<DopeParamGroup> GROUPS = List.of(new DopeParamGroup("target", TARGET), new DopeParamGroup("offset", OFFSET));

    private final Link id;
    private final Supplier<CopyModifier> factory;
    private final List<ExposedVariable> variables;

    public CopyModifierType(Link id, CopyKind kind, Supplier<CopyModifier> factory)
    {
        this.id = id;
        this.factory = factory;
        this.variables = List.of(
            offset("offset_x", kind),
            offset("offset_y", kind),
            offset("offset_z", kind),
            ExposedVariable.instance("enabled", ValueType.BOOL, 1D, "bbs.ui.forms.editors.modifiers.var.outline.enabled", "bbs.ui.forms.editors.constraints.tip.enabled"),
            ExposedVariable.instance("envelope", ValueType.FLOAT, 1D, "bbs.ui.forms.editors.constraints.influence", "bbs.ui.forms.editors.constraints.tip.influence")
        );
    }

    private static ExposedVariable offset(String id, CopyKind kind)
    {
        return ExposedVariable.instance(id, ValueType.FLOAT, 0D, "bbs.ui.forms.editors.constraints.copy." + id, "bbs.ui.forms.editors.constraints.copy.tip.offset." + kind.id);
    }

    @Override
    public Link getId()
    {
        return this.id;
    }

    @Override
    public Modifier create()
    {
        return this.factory.get();
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        return DOPE_PARAMS;
    }

    @Override
    public List<DopeParamGroup> getDopeParamGroups()
    {
        return GROUPS;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return this.variables;
    }
}
