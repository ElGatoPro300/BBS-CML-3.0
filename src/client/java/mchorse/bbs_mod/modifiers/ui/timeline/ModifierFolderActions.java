package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout.Row;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.input.color.UIMouseColorPicker;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.context.UISubmenuAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * What the modifiers timeline does with folders from its context menu: add, rename, colour, lock and remove a folder, and put a
 * modifier in a folder or out of it. Every write runs inside the host's {@code editForm} (one undo step) and ends by rebuilding the
 * timeline. Like the variables timeline, a name is asked with a prompt and a colour with the usual picker.
 */
public final class ModifierFolderActions
{
    private final Supplier<UIContext> context;
    private final Consumer<Runnable> guard;
    private final Runnable changed;
    private final Consumer<Modifier> remover;

    /**
     * @param guard   runs a write as one undo step ({@code host.editForm})
     * @param changed rebuilds the timeline after a write
     * @param remover removes one modifier the way the timeline does (its keys, its ownership)
     */
    public ModifierFolderActions(Supplier<UIContext> context, Consumer<Runnable> guard, Runnable changed, Consumer<Modifier> remover)
    {
        this.context = context;
        this.guard = guard;
        this.changed = changed;
        this.remover = remover;
    }

    /** The entry that makes an empty folder. */
    public ContextAction fillAdd(ContextMenuManager menu, ModifierFolderEditor editor)
    {
        return menu.action(Icons.FOLDER, UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_ADD, () -> this.askNewFolder(editor));
    }

    public void askNewFolder(ModifierFolderEditor editor)
    {
        this.askName(UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_ADD, "", (name) -> editor.createFolder(name));
    }

    /** The entries of a modifier row: into a folder, into a new one, out of its folder. */
    public void fillModifier(ContextMenuManager menu, ModifierFolderEditor editor, Modifier modifier)
    {
        String current = modifier.group.get();

        List<String> targets = new ArrayList<>();

        for (String name : this.names(editor))
        {
            if (!name.equals(current))
            {
                targets.add(name);
            }
        }

        /* One entry that opens the list of folders, so many folders do not fill the menu */
        if (!targets.isEmpty())
        {
            UIDropdown.UIDropdownList root = this.cascadeRoot(menu);

            menu.action(new UISubmenuAction(root, Icons.FOLDER, UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_MOVE_TO, (sub) ->
            {
                for (String name : targets)
                {
                    ModifierFolders.Folder folder = editor.folder(name);

                    /* Each folder is listed with its name, its colour bar and its gradient */
                    sub.action(Icons.NONE, IKey.constant(name), ModifierFolderHeader.colorOf(name, folder == null ? -1 : folder.color()), () ->
                        this.write(() -> editor.moveModifier(modifier, name, Integer.MAX_VALUE))
                    ).withoutIcon();
                }
            }));
        }

        menu.action(Icons.FOLDER, UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_ADD_WITH, () ->
            this.askName(UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_ADD_WITH, "", (name) -> editor.createFolderWith(name, modifier))
        );

        if (!current.isEmpty())
        {
            menu.action(Icons.FOLDER, UIKeys.FILM_VARIABLES_UNGROUP, () -> this.write(() -> editor.removeFromFolder(modifier)));
        }
    }

    /** The menu a submenu hangs off: the one the manager has when it is already a list that can cascade, else a new one at the mouse. */
    private UIDropdown.UIDropdownList cascadeRoot(ContextMenuManager menu)
    {
        if (menu.menu instanceof UIDropdown.UIDropdownList list)
        {
            return list;
        }

        UIContext context = this.context.get();
        UIDropdown.UIDropdownList root = new UIDropdown.UIDropdownList(new Area(context.mouseX, context.mouseY, 0, 0), true);

        menu.custom(root);

        return root;
    }

    /** The entries of a folder row: rename, colour, lock, remove. */
    public void fillFolder(ContextMenuManager menu, ModifierFolderEditor editor, ModifierFolderHeader header)
    {
        this.fillFolder(menu, editor, header.name, header.color, header.locked, false);
    }

    /**
     * @param color    the colour the folder is shown with, where the picker starts
     * @param withLock whether the menu has the entry that locks and unlocks the folder (a list with no padlock button)
     */
    public void fillFolder(ContextMenuManager menu, ModifierFolderEditor editor, String folder, int color, boolean locked, boolean withLock)
    {
        menu.action(Icons.EDIT, UIKeys.FILM_VARIABLES_RENAME_GROUP, () ->
            this.askName(UIKeys.FILM_VARIABLES_RENAME_GROUP, folder, (name) -> editor.renameFolder(folder, name))
        );
        menu.action(Icons.COLOR, UIKeys.FILM_VARIABLES_COLOR, () ->
            UIMouseColorPicker.open(this.context.get(), color, (rgb) ->
                this.write(() ->
                {
                    editor.setColor(folder, rgb);

                    return true;
                })
            )
        );

        if (withLock)
        {
            menu.action(
                locked ? Icons.UNLOCKED : Icons.LOCKED,
                locked ? UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_UNLOCK : UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_LOCK,
                () -> this.write(() ->
                {
                    editor.setLocked(folder, !locked);

                    return true;
                })
            );
        }

        menu.action(Icons.REMOVE, UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_REMOVE, Colors.RED, () -> this.removeFolder(editor, folder));
    }

    /** Removes a folder as the option of the modifiers says: with its modifiers (asking first when it has any) or leaving them out of any folder. */
    public void removeFolder(ModifierFolderEditor editor, String folder)
    {
        int count = 0;

        for (Row row : editor.rows())
        {
            if (!row.header() && row.folder().equals(folder))
            {
                count += 1;
            }
        }

        /* With the option off the modifiers stay where they are, outside any folder: nothing to confirm */
        if (!BBSSettings.modifiersRemoveFolderDeletesModifiers.get())
        {
            this.write(() -> editor.removeFolder(folder, false, null));

            return;
        }

        Runnable remove = () -> this.write(() -> editor.removeFolder(folder, true, this.remover));

        if (count == 0)
        {
            remove.run();

            return;
        }

        UIOverlay.addOverlay(this.context.get(), new UIConfirmOverlayPanel(
            UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_REMOVE,
            UIKeys.FORMS_EDITORS_MODIFIERS_FOLDER_REMOVE_MESSAGE.format(count),
            (ok) ->
            {
                if (ok)
                {
                    remove.run();
                }
            }
        ));
    }

    /** The names of the folders of a container, in the order they are shown. */
    private List<String> names(ModifierFolderEditor editor)
    {
        List<String> names = new ArrayList<>();

        for (Row row : editor.rows())
        {
            if (row.header())
            {
                names.add(row.folder());
            }
        }

        return names;
    }

    /** Asks for a name; the edit returns {@code false} when the name cannot be used. */
    private void askName(IKey title, String initial, Predicate<String> edit)
    {
        UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(title, UIKeys.FILM_VARIABLES_GROUP_NAME_MESSAGE, (text) ->
        {
            String name = text.trim();

            if (name.isEmpty() || name.equals(initial))
            {
                return;
            }

            boolean[] done = {false};

            this.guard.accept(() -> done[0] = edit.test(name));

            if (done[0])
            {
                this.changed.run();
            }
            else
            {
                this.context.get().notifyError(UIKeys.FILM_VARIABLES_GROUP_NAME_TAKEN);
            }
        });

        prompt.text.setText(initial);
        UIOverlay.addOverlay(this.context.get(), prompt);
    }

    private void write(BooleanSupplier edit)
    {
        boolean[] done = {false};

        this.guard.accept(() -> done[0] = edit.getAsBoolean());

        if (done[0])
        {
            this.changed.run();
        }
    }
}
