package mchorse.bbs_mod.modifiers.glint;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerRole;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.List;

/**
 * Type of {@link GlintModifier}: category Appearance, scopes Form and Limb (no Replay: there is nothing to bind). The
 * image is keyed like the numbers but it is not a variable, since a rule has no way to write a link.
 */
public class GlintModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("enchant_glint");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.APPEARANCE;
    }

    @Override
    public RenderLayerRole getRenderLayerRole()
    {
        return RenderLayerRole.EFFECT;
    }

    @Override
    public Modifier create()
    {
        return new GlintModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        List<String> ids = new ArrayList<>();

        for (ExposedVariable variable : GlintVariables.ALL)
        {
            ids.add(variable.id());
        }

        /* The envelope is the last row of every type */
        ids.add(ids.indexOf("envelope"), GlintModifier.TEXTURE);

        return ids;
    }

    @Override
    public List<String> getDopeTrackParams()
    {
        List<String> ids = this.getAnimatableParams();

        /* "enabled" is the package row; listing it as a child too would show and sync the same channel twice */
        ids.remove("enabled");

        return ids;
    }

    @Override
    public List<ExposedVariable> getExposedVariables()
    {
        return GlintVariables.ALL;
    }

    /** The scope is animatable, like the Shake's: the form and the limbs each get a keyed weight. */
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
    public boolean supportsEnvelope()
    {
        return true;
    }

    /** The Form scope can also reach the body parts of the form (the option Include body parts). */
    @Override
    public boolean supportsIncludeBodyParts()
    {
        return true;
    }
}
