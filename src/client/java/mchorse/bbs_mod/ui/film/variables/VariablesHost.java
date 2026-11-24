package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.film.variables.VariableScope;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What the Variables panel needs from the place it is mounted in: the film dock (local variables of the selected replay and global
 * variables of the film) or the animation state editor (the local variables of the state). The panel itself only knows tracks.
 */
public interface VariablesHost
{
    /** The scopes the panel offers as tabs, in order. */
    List<VariableScope> getScopes();

    VariableScope getDefaultScope();

    /** The tracks of a scope, or {@code null} when there are none to edit (a local scope with no replay selected). */
    VariableTracks getStore(VariableScope scope);

    /** The keyframe view of the host (the film view with its cursor, the state view with its time). */
    UIKeyframes createView(Consumer<Keyframe> picked);

    int getDuration();

    void renderBackground(UIContext context, UIKeyframes view);

    String getUndoId();

    /** The texts of every formula of the host, to count the places that still use a name (rename and remove warnings). */
    List<String> getReferenceTexts();

    /**
     * What the formulas of the host could not read since the last {@link #clearIssues()}: invalid expressions and timeline
     * variables that do not exist (or that the host cannot see). The panel lists them.
     */
    default Set<String> collectIssues()
    {
        return Set.of();
    }

    default void clearIssues()
    {
    }

    /** Where the picked key is edited; {@code null} gives the panel an inspector of its own. */
    default UIElement getEditTarget()
    {
        return null;
    }

    /** Top offset in pixels of the inspector inside the edit target (the film keeps room for its drag icon). */
    default int getEditTopOffset()
    {
        return 0;
    }

    /** Called when a key is picked and its inspector mounted. */
    default void onKeyPicked()
    {
    }
}
