package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The bone categories of a pose group, under the search of the bones of the pose editor. Picking a category selects its bones in the
 * list, so everything the editor does to a selection of bones (fix, color, transform) applies to the whole category.
 */
public class UIPoseBoneCategories extends UIElement
{
    private static final int ROWS = 5;

    private final BoneCategoriesManager manager = new BoneCategoriesManager();
    private final UIStringList list;
    private final Supplier<String> group;
    private final Supplier<List<String>> selectedBones;
    private final Consumer<List<String>> select;
    private final Consumer<String> focusBone;

    public UIPoseBoneCategories(Supplier<String> group, Supplier<List<String>> selectedBones, Consumer<List<String>> select, Consumer<String> focusBone)
    {
        this.group = group;
        this.selectedBones = selectedBones;
        this.select = select;
        this.focusBone = focusBone;

        this.list = new UIStringList((categories) ->
        {
            String category = CollectionUtils.getSafe(categories, 0);

            if (category != null)
            {
                this.select.accept(this.manager.getBones(this.group.get(), category));
            }
        });
        this.list.background().h(UIStringList.DEFAULT_HEIGHT * ROWS);
        this.list.scroll.cancelScrolling();
        this.list.context(this::fillContext);

        this.column().vertical().stretch();
        this.add(UI.label(UIKeys.POSE_CATEGORIES_MANAGE_TITLE).marginTop(2), this.list);
    }

    /** Lists the categories of the group the editor shows now. */
    public void refresh()
    {
        String group = this.group.get();

        this.list.clear();

        if (group != null && !group.isEmpty())
        {
            this.list.add(this.manager.getCategories(group));
            this.list.sort();
        }
    }

    private void fillContext(ContextMenuManager menu)
    {
        String group = this.group.get();
        String category = this.list.getCurrentFirst();

        menu.action(Icons.ADD, UIKeys.FORMS_CATEGORIES_CONTEXT_ADD_CATEGORY, () -> this.prompt(UIKeys.POSE_CATEGORIES_MANAGE_CATEGORY_NAME, (name) ->
        {
            this.manager.addCategory(group, name);
            this.refresh();
        }));

        if (category == null || category.isEmpty())
        {
            return;
        }

        menu.action(Icons.EDIT, UIKeys.FORMS_CATEGORIES_CONTEXT_RENAME_CATEGORY, () -> this.prompt(UIKeys.POSE_CATEGORIES_MANAGE_NEW_NAME, (name) ->
        {
            this.manager.renameCategory(group, category, name);
            this.refresh();
        }));
        menu.action(Icons.TRASH, UIKeys.FORMS_CATEGORIES_CONTEXT_REMOVE_CATEGORY, Colors.RED, () ->
        {
            this.manager.removeCategory(group, category);
            this.refresh();
        });
        menu.action(Icons.LIST, UIKeys.POSE_CATEGORIES_CONTEXT_VIEW_BONES, () -> this.viewBones(group, category));

        if (!this.selectedBones.get().isEmpty())
        {
            menu.action(Icons.ADD, UIKeys.POSE_CATEGORIES_CONTEXT_ADD_SELECTED_BONE, () ->
            {
                for (String bone : this.selectedBones.get())
                {
                    this.manager.addBone(group, category, bone);
                }
            });
            menu.action(Icons.REMOVE, UIKeys.POSE_CATEGORIES_CONTEXT_REMOVE_SELECTED_BONE, () ->
            {
                for (String bone : this.selectedBones.get())
                {
                    this.manager.removeBone(group, category, bone);
                }
            });
        }

        menu.autoKeys();
    }

    private void prompt(IKey description, Consumer<String> callback)
    {
        UIPromptOverlayPanel panel = new UIPromptOverlayPanel(UIKeys.POSE_CATEGORIES_MANAGE_TITLE, description, (name) ->
        {
            if (name != null && !name.isEmpty())
            {
                callback.accept(name);
            }
        });

        UIOverlay.addOverlay(this.getContext(), panel);
    }

    /** The bones of a category: confirming focuses the one picked, and right click takes it out of the category. */
    private void viewBones(String group, String category)
    {
        List<String> bones = this.manager.getBones(group, category);
        UISearchList<String> search = new UISearchList<>(new UIStringList(null));
        UIList<String> bonesList = search.list;

        bonesList.add(bones);
        bonesList.background();
        bonesList.context((menu) ->
        {
            menu.action(Icons.TRASH, UIKeys.POSE_CATEGORIES_CONTEXT_REMOVE_BONE, Colors.RED, () ->
            {
                String bone = bonesList.getCurrentFirst();

                if (bone != null)
                {
                    this.manager.removeBone(group, category, bone);
                    bonesList.remove(bone);
                }
            });
            menu.autoKeys();
        });

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(UIKeys.POSE_CATEGORIES_VIEW_BONES_TITLE, UIKeys.POSE_CATEGORIES_VIEW_BONES_DESCRIPTION, (confirm) ->
        {
            String bone = confirm ? bonesList.getCurrentFirst() : null;

            if (bone != null)
            {
                this.focusBone.accept(bone);
            }
        });

        search.relative(panel.confirm).y(-5).w(1F).h(UIStringList.DEFAULT_HEIGHT * 12 + 20).anchor(0F, 1F);
        panel.content.add(search);
        UIOverlay.addOverlay(this.getContext(), panel, 340, 360);
    }
}
