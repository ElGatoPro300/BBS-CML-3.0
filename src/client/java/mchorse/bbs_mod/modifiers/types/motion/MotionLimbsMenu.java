package mchorse.bbs_mod.modifiers.types.motion;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.motion.MotionModifier;
import mchorse.bbs_mod.modifiers.types.variables.LimbRulesEdit;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.ui.panel.ModifierStackEditor;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierCompanionFoldPolicy;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import java.util.List;

/**
 * The guided menu of the values by limb: the author marks bones and values of a modifier that follows the motion, and it makes the Variables modifier that gives each bone its own.
 * Both are ordinary modifiers. Opened on one that has it, it changes it.
 */
final class MotionLimbsMenu
{
    private static final int WIDTH = 380;
    private static final float HEIGHT = 0.85F;

    private MotionLimbsMenu()
    {}

    /**
     * @param values what the type of the modifier offers
     * @param form the form the modifier is of, whose bones are listed
     * @param host every modifier that runs with it
     * @param maps the keys of the host, or {@code null} without them
     */
    static void open(UIContext context, MotionLimbValues values, Form form, MotionModifier motion, List<Modifier> host, ModifierKeyframeMaps maps, ModifierStackEditor editor)
    {
        if (context == null || form == null)
        {
            return;
        }

        LimbRulesEdit edit = new LimbRulesEdit(motion, List.copyOf(host), maps);

        UIOverlay.addOverlay(context, new UIMotionLimbsOverlayPanel(values, form, motion, edit, (choice) ->
        {
            List<String> losses = edit.losses(choice.limbs(), choice.params());

            if (losses.isEmpty())
            {
                apply(context, motion, edit, choice, editor);

                return;
            }

            UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(values.label(), MotionLabels.own("by_limb_lose").format(String.join(", ", losses)), (confirmed) ->
            {
                if (confirmed)
                {
                    apply(context, motion, edit, choice, editor);
                }
            }));
        }), WIDTH, HEIGHT);
    }

    private static void apply(UIContext context, MotionModifier motion, LimbRulesEdit edit, UIMotionLimbsOverlayPanel.Choice choice, ModifierStackEditor editor)
    {
        VariablesModifier[] variables = {null};

        editor.write(() ->
        {
            /* An undo while the menu was open can have taken the modifier away */
            if (motion.getParent() instanceof ModifierStack parent && parent.findByInstanceId(motion.instanceId.get()) == motion)
            {
                if (motion.targetFilter.getScope() != ModifierScope.LIMB)
                {
                    ModifierCompanionFoldPolicy.applyForScope(motion.instanceId.get(), ModifierScope.LIMB);
                }

                motion.separateBones.set(choice.separate());
                variables[0] = edit.apply(choice.limbs(), choice.params(), choice.together());
            }
        });

        editor.show(variables[0] == null ? motion : variables[0]);

        if (variables[0] != null)
        {
            context.notifyInfo(MotionLabels.own("by_limb_done").format(variables[0].name.get()));
        }
    }
}
