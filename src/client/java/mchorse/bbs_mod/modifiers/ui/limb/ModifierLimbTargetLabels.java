package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;

import java.util.ArrayList;
import java.util.List;

/**
 * Readable text for a {@link LimbTarget} id, e.g. {@code Sword › head} instead of
 * {@code bp/3/limb/head}. Form names come from the owner tree; anything that no
 * longer resolves falls back to the raw id.
 */
public final class ModifierLimbTargetLabels
{
    private static final String SEPARATOR = " › ";

    private ModifierLimbTargetLabels()
    {
    }

    /**
     * @param owner form that owns the modifier (root of the chain), may be {@code null}
     */
    public static String label(Form owner, String targetId)
    {
        LimbTarget target = LimbTarget.parse(targetId);

        if (target == null)
        {
            return targetId;
        }

        List<String> parts = new ArrayList<>();
        Form current = owner;

        for (String partId : target.getChain())
        {
            Form next = current == null ? null : childForm(current, partId);

            if (next == null)
            {
                return targetId;
            }

            parts.add(next.getDisplayName());
            current = next;
        }

        parts.add(target.isSelf() ? UIKeys.FORMS_EDITORS_MODIFIERS_LIMB_SELF.get() : target.getBone());

        return String.join(SEPARATOR, parts);
    }

    private static Form childForm(Form parent, String partId)
    {
        BaseValue value = parent.parts.get(partId);

        return value instanceof BodyPart part ? part.getForm() : null;
    }
}
