package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierPipelineCategory;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

public class ShakeModifierType implements IModifierType
{
    public static final Link ID = Link.bbs("shake");

    private static final List<String> ANIMATABLE = List.of("amount", "speed");

    @Override
    public Link getId()
    {
        return ID;
    }

    @Override
    public ModifierPipelineCategory getPipelineCategory()
    {
        return ModifierPipelineCategory.DATA;
    }

    @Override
    public ModifierUiCategory getUiCategory()
    {
        return ModifierUiCategory.TRANSFORM;
    }

    @Override
    public Modifier create()
    {
        return new ShakeModifier();
    }

    @Override
    public List<String> getAnimatableParams()
    {
        return ANIMATABLE;
    }
}
