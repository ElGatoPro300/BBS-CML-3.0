package mchorse.bbs_mod.modifiers.pbr;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibilityReason;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * Type of {@link PbrModifier}: category Shaders, scopes Form and Limb (with Include body parts),
 * and envelope scaling. Currently active on {@code bbs:model} forms (advisory on others so
 * parent forms can still target model body parts).
 */
public class PbrModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("pbr");
    public static final String MODEL_FORM_TYPE_ID = "bbs:model";

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.SHADERS;
    }

    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.NONE;
    }

    @Override
    public Modifier create()
    {
        return new PbrModifier();
    }

    @Override
    public boolean supportsEnvelope()
    {
        return true;
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = new ArrayList<>();

        for (ExposedVariable variable : PbrVariables.ALL)
        {
            ids.add(variable.id());
        }

        return ids;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        List<String> ids = this.getAnimatableParams();

        /* "enabled" is the package row; envelope stays last as a child track */
        ids.remove("enabled");

        return ids;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return PbrVariables.ALL;
    }

    @Override
    public boolean supportsKeyedScopeWeights()
    {
        return true;
    }

    @Override
    public List<ModifierScope> getSupportedScopes()
    {
        return List.of(ModifierScope.FORM, ModifierScope.LIMB);
    }

    @Override
    public boolean supportsIncludeBodyParts()
    {
        return true;
    }

    @Override
    public boolean reachesBodyPartsInFormScope(Modifier modifier)
    {
        return modifier != null && modifier.targetFilter.includeBodyParts.get();
    }

    @Override
    public ModifierCompatibility evaluateFormSupport(FormCapabilities form)
    {
        if (form != null && MODEL_FORM_TYPE_ID.equals(form.formTypeId))
        {
            return ModifierCompatibility.OK;
        }

        return new ModifierCompatibility(ModifierCompatibilityReason.TYPE_SPECIFIC, null);
    }
}
