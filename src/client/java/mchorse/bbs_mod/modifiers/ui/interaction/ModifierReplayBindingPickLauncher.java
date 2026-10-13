package mchorse.bbs_mod.modifiers.ui.interaction;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;

import java.util.function.Consumer;

/**
 * Film entry for Add binding… — opens the family/category wizard then track pick.
 */
@FunctionalInterface
public interface ModifierReplayBindingPickLauncher
{
    void launch(
        Modifier modifier,
        Consumer<ModifierReplayBinding> afterBound,
        Runnable beforeBind
    );
}
