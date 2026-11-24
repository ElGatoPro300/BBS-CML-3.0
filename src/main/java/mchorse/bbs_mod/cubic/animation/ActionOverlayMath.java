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

    /** Writes the marked fields of one overlay over {@code result}, in place (the config below is the caller's own copy). */
    public static void mergeInto(ActionsConfig result, ActionsOverlay overlay)
    {
        if (overlay == null)
        {
            return;
        }

        for (Map.Entry<String, ActionConfigPatch> entry : overlay.slots.entrySet())
        {
            ActionConfigPatch patch = entry.getValue();

            if (patch.isEmpty() || !patch.active)
            {
                continue;
            }

            /* A slot the layer below does not list is the default one of its role (the animation of the same name) */
            ActionConfig config = result.getConfig(entry.getKey()).copy();

            patch.applyTo(config);
            result.actions.put(entry.getKey(), config);
        }
    }

    /**
     * The value of a field of an action as a rule reads and writes it (see {@code OverlayActionsVariables}): numbers as they are,
     * switches as 0 or 1, and the animation as its index in {@code animations} (sorted by name) plus one, 0 meaning no animation.
     *
     * @return {@code NaN} for a field that has no variable
     */
    public static double read(ActionConfig config, String field, List<String> animations)
    {
        switch (field)
        {
            case "animation":
                int index = animations.indexOf(config.name);

                return index < 0 ? 0D : index + 1D;
            case "speed":
                return config.speed;
            case "fade":
                return config.fade;
            case "fade_out":
                return config.fadeOut;
            case "tick":
                return config.tick;
            case "loop":
                return config.loop ? 1D : 0D;
            case "smooth":
                return config.smooth ? 1D : 0D;
            case "interruptible":
                return config.interruptible ? 1D : 0D;
            case "priority":
                return config.priority;
            default:
                return Double.NaN;
        }
    }

    /**
     * Writes the value of a rule into a field (the inverse of {@link #read}). The fade keeps its floor of 0, a switch is on from
     * 0.5, and an animation index that is not in the list is ignored (0 is no animation).
     */
    public static void write(ActionConfig config, String field, double value, List<String> animations)
    {
        switch (field)
        {
            case "animation":
                int index = (int) Math.round(value);

                if (index == 0)
                {
                    config.name = "";
                }
                else if (index > 0 && index <= animations.size())
                {
                    config.name = animations.get(index - 1);
                }

                break;
            case "speed":
                config.speed = (float) value;

                break;
            case "fade":
                config.fade = Math.max(0F, (float) value);

                break;
            case "fade_out":
                config.fadeOut = (float) value;

                break;
            case "tick":
                config.tick = (int) Math.round(value);

                break;
            case "loop":
                config.loop = value >= 0.5D;

                break;
            case "smooth":
                config.smooth = value >= 0.5D;

                break;
            case "interruptible":
                config.interruptible = value >= 0.5D;

                break;
            case "priority":
                config.priority = (int) Math.round(value);

                break;
            default:
                break;
        }
    }
}
