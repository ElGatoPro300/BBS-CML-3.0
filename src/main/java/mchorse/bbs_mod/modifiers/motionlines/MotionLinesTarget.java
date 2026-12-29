package mchorse.bbs_mod.modifiers.motionlines;

import mchorse.bbs_mod.forms.forms.Form;

import java.util.Set;

/**
 * What a contribution of motion lines is written onto.
 *
 * @param form   the form being drawn
 * @param table  the table of that form for this frame
 * @param prefix the body-part chain from the owner of the stack to the form ({@code ""} when the stack is the form's own)
 * @param before the modifiers that come before in the stack, by instance id
 */
public record MotionLinesTarget(Form form, MotionLinesTable table, String prefix, Set<String> before)
{}
