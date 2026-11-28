package mchorse.bbs_mod.modifiers.effects;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.pbr.PbrTable;

/**
 * Target passed to {@link IPbrModifier#contributePbr}: the form being drawn, the table of
 * accumulated synthetic PBR entries, and the body-part prefix when walking from an ancestor.
 */
public record PbrTarget(Form form, PbrTable table, String prefix)
{}
