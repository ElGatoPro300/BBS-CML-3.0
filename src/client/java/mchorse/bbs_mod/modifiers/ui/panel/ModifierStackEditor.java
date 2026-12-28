package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.modifiers.model.Modifier;

/** Lets something inside of an editor of modifiers (an inspector, a menu) change more than one modifier at once. */
public interface ModifierStackEditor
{
    /** Runs a change of the stacks of the editor as one step of its history. */
    void write(Runnable change);

    /** The change is done: the editor shows it, with a modifier picked or at hand. */
    void show(Modifier modifier);
}
