package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.material.MaterialTable;

/**
 * Target passed to {@link IMaterialModifier#contributeMaterial}: the form being drawn, the table of
 * accumulated entries of the Material modifiers, and the body-part prefix when walking from an ancestor.
 */
public record MaterialTarget(Form form, MaterialTable table, String prefix)
{}
