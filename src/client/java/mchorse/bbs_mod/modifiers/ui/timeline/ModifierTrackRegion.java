package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.model.ModifierStack;

/**
 * Timeline region for the modifiers stored in a nested body-part form.
 *
 * @param owner  nested form that owns {@code stack}
 * @param prefix body-part chain from the replay root form ({@code bp/<id>/…/})
 * @param label  form name shown on the group header
 * @param depth  nesting level below the root form (first level is 1)
 */
public record ModifierTrackRegion(Form owner, String prefix, ModifierStack stack, String label, int depth)
{
}
