package mchorse.bbs_mod.modifiers.folders;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether the folder a modifier is in has its eye off ({@link ModifierFolders.Folder#muted}), found from the modifier itself: its stack
 * and the owner of the stack (a form, a replay, an animation state) hold the folders, so playback needs nothing else. A replay keeps
 * its film folders and, next to them, the folders of its form copy: a modifier of the context stack can be in a folder only the form
 * side defines, and the film side wins where both define it. Zero-UI.
 */
public final class ModifierFolderMute
{
    private ModifierFolderMute()
    {
    }

    /** Whether the modifier is in a folder whose eye is off (its own eye is not looked at). */
    public static boolean inMutedFolder(Modifier modifier)
    {
        String group = modifier.group.get();

        if (group.isEmpty() || !(modifier.getParent() instanceof ModifierStack stack))
        {
            return false;
        }

        for (ModifierFolders folders : storesOf(stack.getParent()))
        {
            ModifierFolders.Folder folder = folders.find(group);

            if (folder != null)
            {
                return folder.muted();
            }
        }

        return false;
    }

    /** The folders next to a stack, the side that wins first. */
    private static List<ModifierFolders> storesOf(BaseValue owner)
    {
        List<ModifierFolders> stores = new ArrayList<>();

        if (owner instanceof Form form)
        {
            stores.add(form.modifierFolders);
        }
        else if (owner instanceof Replay replay)
        {
            stores.add(replay.contextFolders);

            if (replay.form.get() != null)
            {
                stores.add(replay.form.get().modifierFolders);
            }
        }
        else if (owner instanceof AnimationState state)
        {
            stores.add(state.contextFolders);
        }

        return stores;
    }
}
