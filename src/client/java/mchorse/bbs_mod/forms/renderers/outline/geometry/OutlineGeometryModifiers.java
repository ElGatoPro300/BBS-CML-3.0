package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.modifiers.runtime.OutlineGeometryPlayback;

/** Reads the Outline (Geometry) modifiers of a form for the frame that is being drawn, as the Visual outline does. */
public final class OutlineGeometryModifiers
{
    private OutlineGeometryModifiers()
    {}

    /**
     * @return the table the Outline (Geometry) modifiers that reach {@code form} make for this frame (the armed playback frame,
     *         or the form defaults when nothing was armed), or {@code null} when none outlines anything
     */
    public static OutlineGeometryTable tableOf(Form form)
    {
        if (!ModifiersFeatures.isEnabled())
        {
            return null;
        }

        ModifierPlaybackFrame frame = form.modifierPlayback;

        if (!frame.shouldApply(form))
        {
            return null;
        }

        if (frame.isExplicit())
        {
            return OutlineGeometryPlayback.collect(form, frame.getContext(), frame.getMaps(), frame.getTick(), frame.getContextModifiers());
        }

        return OutlineGeometryPlayback.collect(form, ModifierKeyframeContext.FORM_DEFAULTS, null, LiveModifierClock.now(), null);
    }
}
