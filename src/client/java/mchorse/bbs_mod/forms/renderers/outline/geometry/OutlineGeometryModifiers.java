package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.LiveModifierClock;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryTable;
import mchorse.bbs_mod.modifiers.renderlayers.RenderLayerSet;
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
        OutlineGeometryTable table = wholeTableOf(form);

        return table == null || only == null ? table : table.onlyMembership(only);
    }

    /** The render layers whose shells {@link #tableOf} gives while a draw of one group of shells runs, or {@code null} for all. */
    private static RenderLayerSet only;

    /**
     * Runs a draw of the shells of one group (the shells that belong to exactly these render layers): while it runs {@link #tableOf} gives only
     * those shells, at the distance they have in the whole table. The families of shells (flat, recorded hulls, the cuboids of a mob, the
     * text) read the table through it, so each needs nothing more to draw one group.
     */
    public static void onlyMembership(RenderLayerSet membership, Runnable draw)
    {
        RenderLayerSet previous = only;

        only = membership;

        try
        {
            draw.run();
        }
        finally
        {
            only = previous;
        }
    }

    /** @return the table of every shell of the form this frame, whatever render layers it belongs to, or {@code null} when none draws anything */
    public static OutlineGeometryTable wholeTableOf(Form form)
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
