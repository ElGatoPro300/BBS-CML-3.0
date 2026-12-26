package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.List;

/**
 * The menu that changes the copies of a smear that are of a Trail, with the Variables that move both ({@link SmearCopies}): the ones made before a Smear Frames could leave its own. All
 * of them are ordinary modifiers.
 */
public final class SmearCopiesMenu
{
    private static final int WIDTH = 380;
    private static final float HEIGHT = 0.85F;

    private SmearCopiesMenu()
    {}

    public static IKey label()
    {
        return SmearLabels.own("copies_change");
    }

    /**
     * @param form  the form the smear is of, whose bones are listed
     * @param smear one whose copies are of a Trail
     * @param host every modifier that runs with it
     * @param maps the keys of the host, or {@code null} without them
     */
    public static void change(UIContext context, Form form, SmearModifier smear, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
    {
        if (context == null || form == null)
        {
            return;
        }

        List<Modifier> all = List.copyOf(host);
        SmearCopies copies = new SmearCopies(smear, all, maps);

        UIOverlay.addOverlay(context, new UISmearCopiesOverlayPanel(form, copies, (choice) ->
        {
            List<String> losses = copies.losses(choice.values());

            if (losses.isEmpty())
            {
                apply(context, smear, all, copies, choice, editor);

                return;
            }

            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(label(), MotionLabels.own("by_limb_lose").format(String.join(", ", losses)), (confirmed) ->
            {
                if (confirmed)
                {
                    apply(context, smear, all, copies, choice, editor);
                }
            }));
        }), WIDTH, HEIGHT);
    }

    private static void apply(UIContext context, SmearModifier smear, List<Modifier> host, SmearCopies copies, SmearCopies.Choice choice, ModifierStackEditor editor)
    {
        VariablesModifier[] variables = {null};
        TrailModifier trail = SmearCopies.trailOf(smear, host);

        editor.write(() ->
        {
            /* An undo while the menu was open can have taken the modifiers away */
            if (isIn(smear) && trail != null && isIn(trail))
            {
                variables[0] = copies.apply(choice);
            }
        });

        editor.show(variables[0] != null ? variables[0] : trail == null ? smear : trail);

        if (variables[0] != null)
        {
            context.notifyInfo(SmearLabels.own("copies_done").format(variables[0].name.get()));
        }
    }

    private static boolean isIn(Modifier modifier)
    {
        return modifier.getParent() instanceof ModifierStack stack && stack.findByInstanceId(modifier.instanceId.get()) == modifier;
    }
}
