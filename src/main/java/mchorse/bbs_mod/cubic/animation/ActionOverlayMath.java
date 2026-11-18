package mchorse.bbs_mod.cubic.animation;

import java.util.List;
import java.util.Map;

/**
 * The merge of the layers of the actions of a form: the config below (the model defaults and the actions track of the form)
 * and the Action Overlays above it, in stack order. Pure maths, no engine types.
 *
 * <p>An overlay never replaces a whole slot: it replaces the fields it marks. A slot that no overlay marks stays exactly as the
 * layer below has it (the same object is not shared: the result is a new config).</p>
 */
public final class ActionOverlayMath
{
    private ActionOverlayMath()
    {
    }

    /** The config below with one overlay on top. */
    public static ActionsConfig merge(ActionsConfig base, ActionsOverlay overlay)
    {
        ActionsConfig result = new ActionsConfig();

        result.copy(base);
        mergeInto(result, overlay);

        return result;
    }

    /** The config below with several overlays on top, the first one nearest to it (stack order: the last one wins). */
    public static ActionsConfig merge(ActionsConfig base, List<ActionsOverlay> overlays)
    {
        ActionsConfig result = new ActionsConfig();

        result.copy(base);

        for (ActionsOverlay overlay : overlays)
        {
            mergeInto(result, overlay);
        }

        return result;
    }

    private static void mergeInto(ActionsConfig result, ActionsOverlay overlay)
    {
        if (overlay == null)
        {
            return;
        }

        for (Map.Entry<String, ActionConfigPatch> entry : overlay.slots.entrySet())
        {
            ActionConfigPatch patch = entry.getValue();

            if (patch.isEmpty())
            {
                continue;
            }

            /* A slot the layer below does not list is the default one of its role (the animation of the same name) */
            ActionConfig config = result.getConfig(entry.getKey()).copy();

            patch.applyTo(config);
            result.actions.put(entry.getKey(), config);
        }
    }
}
