package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsTable;

/**
 * What a particle contribution is written onto.
 *
 * @param form   the form being drawn
 * @param table  the table of that form for this frame
 * @param prefix the body-part chain from the owner of the stack to the form ({@code ""} when the stack is the form's own)
 */
public record ParticleEffectsTarget(Form form, ParticleEffectsTable table, String prefix)
{}
