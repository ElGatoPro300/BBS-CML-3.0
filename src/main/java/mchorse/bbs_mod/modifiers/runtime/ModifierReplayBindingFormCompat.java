package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.FormPropertyPaths;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.utils.keyframes.factories.IOverlayChannelProvider;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Whether a Replay/Properties binding can live on a form stack as Properties
 * (bake demote filter). Player channels like {@code bodyYaw} fail this check.
 */
public final class ModifierReplayBindingFormCompat
{
    private ModifierReplayBindingFormCompat()
    {
    }

    public static boolean isCompatibleWithForm(Form form, ModifierReplayBinding binding)
    {
        if (form == null || binding == null)
        {
            return false;
        }

        String path = binding.targetPath.get();

        return isOverlayableFormPath(form, path);
    }

    /**
     * Same rule as the form-editor Properties picker: visible form Value with an
     * overlay-capable keyframe factory.
     */
    public static boolean isOverlayableFormPath(Form form, String path)
    {
        if (form == null || path == null || path.isEmpty())
        {
            return false;
        }

        return isOverlayableProperty(FormPropertyPaths.getProperty(form, path));
    }

    /**
     * Visible form Value with an overlay-capable keyframe factory.
     */
    public static boolean isOverlayableProperty(BaseValueBasic property)
    {
        if (property == null || !property.isVisible())
        {
            return false;
        }

        IOverlayChannelProvider provider = KeyframeFactories.resolveOverlayProvider(property);

        return provider != null && provider.supportsKeyframeOverlay();
    }
}
