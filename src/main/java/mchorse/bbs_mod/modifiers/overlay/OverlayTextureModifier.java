package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/**
 * A layer on the textures of a form and of its body parts, as keyed tracks: one per texture a form uses (see
 * {@link OverlayTextureTracks}). It holds no value of its own; the keys live in the keyframe maps of the host.
 */
public class OverlayTextureModifier extends Modifier implements IChannelModifier
{
    @Override
    public void overlayFormProperties(Form form, ModifierEnv env)
    {
        OverlayTextureApplier.apply(this, form, env);
    }

    @Override
    public Link getType()
    {
        return OverlayTextureModifierType.ID;
    }
}
