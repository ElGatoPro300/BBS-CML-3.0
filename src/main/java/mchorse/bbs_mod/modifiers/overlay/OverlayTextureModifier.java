package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

/**
 * A layer on the textures of a form and of its body parts, as keyed tracks: one per texture a form uses (see
 * {@link OverlayTextureTracks}). The images are keys in the keyframe maps of the host.
 */
public class OverlayTextureModifier extends Modifier implements IChannelModifier
{
    /** Whether the transparent parts of the images show what is below, or the images take its place. */
    public final ValueBoolean useBelow = new ValueBoolean("use_below", true);

    public OverlayTextureModifier()
    {
        this.add(this.useBelow);
    }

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
