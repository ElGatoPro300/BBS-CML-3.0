package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.smear.SmearModifier;
import mchorse.bbs_mod.modifiers.types.variables.LimbRulesEdit;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierCompanionFoldPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.List;

/**
 * The guided menu <em>Smear by limb</em>: the author marks bones and values of a Smear Frames, and it makes the Variables modifier that gives each bone its own.
 * Both are ordinary modifiers. Opened on one that has it, it changes it.
 */
public final class SmearLimbsMenu
{
    private static final int WIDTH = 380;
    private static final float HEIGHT = 0.85F;

    private SmearLimbsMenu()
    {}

    /** The name of what opens it. */
    static IKey label()
    {
        return SmearLabels.own("by_limb_change");
    }

    /**
     * @param form the form the smear is of, whose bones are listed
     * @param host every modifier that runs with it
     * @param maps the keys of the host, or {@code null} without them
     */
    static void open(UIContext context, Form form, SmearModifier smear, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
    {
        if (context == null || form == null)
        {
            return;
        }

        LimbRulesEdit edit = new LimbRulesEdit(smear, List.copyOf(host), maps);

        UIOverlay.addOverlay(context, new UISmearLimbsOverlayPanel(form, smear, edit, (choice) ->
        {
            List<String> losses = edit.losses(choice.limbs(), choice.params());

            if (losses.isEmpty())
            {
                apply(context, smear, edit, choice, editor);

                return;
            }

            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(label(), SmearLabels.own("by_limb_lose").format(String.join(", ", losses)), (confirmed) ->
            {
                if (confirmed)
                {
                    apply(context, smear, edit, choice, editor);
                }
            }));
        }), WIDTH, HEIGHT);
    }

    private static void apply(UIContext context, SmearModifier smear, LimbRulesEdit edit, UISmearLimbsOverlayPanel.Choice choice, ModifierStackEditor editor)
    {
        VariablesModifier[] variables = {null};

        editor.write(() ->
        {
            /* An undo while the menu was open can have taken the modifier away */
            if (smear.getParent() instanceof ModifierStack parent && parent.findByInstanceId(smear.instanceId.get()) == smear)
            {
                if (smear.targetFilter.getScope() != ModifierScope.LIMB)
                {
                    ModifierCompanionFoldPolicy.applyForScope(smear.instanceId.get(), ModifierScope.LIMB);
                }

                smear.separateBones.set(choice.separate());
                variables[0] = edit.apply(choice.limbs(), choice.params(), choice.together());
            }
        });

        editor.show(variables[0] == null ? smear : variables[0]);

        if (variables[0] != null)
        {
            context.notifyInfo(SmearLabels.own("by_limb_done").format(variables[0].name.get()));
        }
    }
}
