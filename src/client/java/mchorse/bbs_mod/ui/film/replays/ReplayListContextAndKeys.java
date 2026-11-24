package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UINumberOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Context menu builder and keybind registration for {@link UIReplayList}.
 */
final class ReplayListContextAndKeys
{
    private final UIReplayList list;
    private final ReplayListActions actions;
    private final ReplayCategoryController categories;

    ReplayListContextAndKeys(UIReplayList list, ReplayListActions actions, ReplayCategoryController categories)
    {
        this.list = list;
        this.actions = actions;
        this.categories = categories;
    }

    void register()
    {
        this.list.context(this::populateContextMenu);

        this.list.keys().register(Keys.DELETE, this.list::removeReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE)
            .active(this.list::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.COPY, this.list::copyReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_COPY)
            .active(this.list::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.CUT, this.list::cutReplay)
            .inside()
            .active(this.list::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.PASTE, () ->
        {
            MapType data = Window.getClipboardMap("_CopyReplay");

            if (data != null)
            {
                this.list.pasteReplay(data);
            }
        }).inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_PASTE)
            .active(() -> Window.getClipboardMap("_CopyReplay") != null && this.list.panel != null && this.list.panel.getData() != null)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.REPLAYS_DUPE, this.list::dupeReplay)
            .inside()
            .label(UIKeys.SCENE_REPLAYS_CONTEXT_DUPE)
            .active(this.list::hasReplaySelection)
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.REPLAYS_SELECT_ALL, this.list::selectAllReplays)
            .inside()
            .category(UIKeys.FILM_REPLAY_TITLE);
        this.list.keys().register(Keys.FORMS_EDIT, () ->
        {
            Replay r = this.list.getSelectedReplayFirst();

            if (r != null)
            {
                this.list.openFormEditor(r.form, true, null);
            }
        }).inside()
            .category(UIKeys.FILM_REPLAY_TITLE);
    }

    private void populateContextMenu(ContextMenuManager menu)
    {
        Film film = this.list.panel.getData();

        menu.action(Icons.ADD, UIKeys.SCENE_REPLAYS_CONTEXT_ADD, this.list::addReplay);

        if (film != null)
        {
            menu.action(Icons.FOLDER, UIKeys.SCENE_REPLAYS_CONTEXT_ADD_CATEGORY, this.categories::openAddCategoryOverlay);
        }

        if (film != null && this.list.contextFolderCategoryName != null)
        {
            String cat = this.list.contextFolderCategoryName;

            menu.action(Icons.COLOR, UIKeys.SCENE_REPLAYS_CONTEXT_CATEGORY_COLOR, () -> this.categories.openColorOverlay(cat));

            if (this.categories.hasCustomColor(film, cat))
            {
                menu.action(Icons.REFRESH, UIKeys.SCENE_REPLAYS_CONTEXT_RESET_CATEGORY_COLOR, () -> this.categories.resetColor(cat));
            }

            menu.action(Icons.TRASH, UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE_CATEGORY, () -> this.categories.removeCategory(cat));
        }

        if (this.list.hasReplaySelection())
        {
            menu.action(Icons.COPY, UIKeys.SCENE_REPLAYS_CONTEXT_COPY, this.list::copyReplay);
        }

        MapType copyReplay = Window.getClipboardMap("_CopyReplay");

        if (copyReplay != null)
        {
            menu.action(Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE, () -> this.list.pasteReplay(copyReplay));
        }

        if (film != null)
        {
            int duration = film.camera.calculateDuration();

            if (duration > 0)
            {
                menu.action(Icons.PLAY, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_CAMERA, () -> this.actions.fromCamera(duration));
            }
        }

        menu.action(Icons.BLOCK, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_MODEL_BLOCK, this.actions::fromModelBlock);

        if (this.list.hasReplaySelection())
        {
            boolean shift = Window.isShiftPressed();
            MapType data = Window.getClipboardMap("_CopyKeyframes");

            if (film != null && this.categories.hasCategoryNames())
            {
                menu.action(Icons.SHIFT_TO, UIKeys.SCENE_REPLAYS_CONTEXT_MOVE_TO_CATEGORY, this.categories::openMoveToCategoryContextMenu);
            }

            menu.action(Icons.ALL_DIRECTIONS, UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS, this.list::processReplays);
            menu.action(Icons.TIME, UIKeys.SCENE_REPLAYS_CONTEXT_OFFSET_TIME, this.actions::offsetTimeReplays);

            if (this.list.getSelectedReplays().size() > 1)
            {
                menu.action(Icons.MATERIAL, UIKeys.SCENE_REPLAYS_CONTEXT_RANDOM_TEXTURES, this.actions::openRandomTexturesOverlay);
            }

            if (data != null)
            {
                menu.action(Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE_KEYFRAMES, () -> this.actions.pasteToReplays(data));
            }

            menu.action(Icons.DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE, () ->
            {
                if (Window.isShiftPressed() || shift)
                {
                    this.list.dupeReplay();
                }
                else
                {
                    UINumberOverlayPanel numberPanel = new UINumberOverlayPanel(UIKeys.SCENE_REPLAYS_CONTEXT_DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE_DESCRIPTION, (n) ->
                    {
                        for (int i = 0; i < n; i++)
                        {
                            this.list.dupeReplay();
                        }
                    });

                    numberPanel.value.limit(1).integer();
                    numberPanel.value.setValue(1D);

                    UIOverlay.addOverlay(this.list.getContext(), numberPanel);
                }
            });
            menu.action(Icons.REMOVE, UIKeys.SCENE_REPLAYS_CONTEXT_REMOVE, this.list::removeReplay);
        }
    }
}
