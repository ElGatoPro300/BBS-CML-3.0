package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.effects.IChannelModifier;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.keyframes.texture.TextureLayer;

import java.util.List;

/**
 * A layer on the textures of a form and of its body parts, as keyed tracks: one per texture a form uses (see
 * {@link OverlayTextureTracks}). The images are keys in the keyframe maps of the host.
 */
public class OverlayTextureModifier extends Modifier implements IChannelModifier
{
    /** Whether the images take the place of what is below, transparency included, instead of showing it through them. */
    public final ValueBoolean hideBelow = new ValueBoolean("hide_below", false);

    /** What the tracks lay at the tick of one pass. */
    public interface TrackReader
    {
        /** @return the layer of the track at {@code path}, of the form {@code node}, or {@code null} to let what is below through */
        TextureLayer read(String path, Form node, int opacity, boolean useBelow);
    }

    public OverlayTextureModifier()
    {
        this.add(this.hideBelow);
    }

    /**
     * Reads the parameters of a pass once and gives what each track lays: here, the image of the track.
     *
     * @param root  the owner of the stack the modifier is in
     * @param paths the paths of the texture tracks of the modifier
     */
    public TrackReader reader(ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick, Form root, List<String> paths)
    {
        return (path, node, opacity, useBelow) ->
        {
            Link image = OverlayTextureTracks.sample(context, maps, path, tick);

            return image == null ? null : new TextureLayer(image, opacity, useBelow);
        };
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
