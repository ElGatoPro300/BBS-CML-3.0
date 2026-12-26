package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.smear.SmearCopies;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.trail.TrailModifier;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierCompanionFoldPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.List;

/**
 * The guided menu <em>Smear with copies</em>: a Smear Frames that also leaves some copies behind, with a Trail and the Variables that move both ({@link SmearCopies}).
 * All of them are ordinary modifiers. Opened on a smear that is there, it adds the copies to it or changes the ones it has, and leaves its scope alone.
 */
public final class SmearCopiesMenu
{
    private static final int WIDTH = 380;
    private static final float HEIGHT = 0.85F;

    private SmearCopiesMenu()
    {}

    /** @param copies whether the smear has some already */
    public static IKey label(boolean copies)
    {
        return SmearLabels.own(copies ? "copies_change" : "copies_add");
    }

    public static IKey createLabel()
    {
        return SmearLabels.own("copies_create");
    }

    /** @param stack where the new modifiers go, at its end */
    public static void create(UIContext context, Form form, ModifierStack stack, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
    {
        open(context, form, new SmearModifier(), stack, host, maps, editor);
    }

    /**
     * @param form the form the smear is of, whose bones are listed
     * @param host every modifier that runs with it
     * @param maps the keys of the host, or {@code null} without them
     */
    public static void change(UIContext context, Form form, SmearModifier smear, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
    {
        open(context, form, smear, null, host, maps, editor);
    }

    private static void open(UIContext context, Form form, SmearModifier smear, ModifierStack stack, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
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
                apply(context, smear, stack, all, copies, choice, editor);

                return;
            }

            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(label(true), MotionLabels.own("by_limb_lose").format(String.join(", ", losses)), (confirmed) ->
            {
                if (confirmed)
                {
                    apply(context, smear, stack, all, copies, choice, editor);
                }
            }));
        }), WIDTH, HEIGHT);
    }

    private static void apply(
        UIContext context, SmearModifier smear, ModifierStack stack, List<Modifier> host, SmearCopies copies, SmearCopies.Choice choice, ModifierStackEditor editor
    )
    {
        VariablesModifier[] variables = {null};
        TrailModifier before = SmearCopies.trailOf(smear, host);

        editor.write(() ->
        {
            if (stack != null)
            {
                stack.addModifier(smear);
            }

            /* An undo while the menu was open can have taken the modifiers away */
            if (isIn(smear) && (before == null || isIn(before)))
            {
                variables[0] = copies.apply(choice);
            }
        });

        TrailModifier trail = SmearCopies.trailOf(smear, host);

        if (!choice.limbs().isEmpty())
        {
            if (stack != null)
            {
                ModifierCompanionFoldPolicy.applyForScope(smear.instanceId.get(), ModifierScope.LIMB);
            }

            if (before == null && trail != null)
            {
                ModifierCompanionFoldPolicy.applyForScope(trail.instanceId.get(), ModifierScope.LIMB);
            }
        }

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
