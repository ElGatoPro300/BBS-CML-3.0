package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.film.replays.runtime.PathFollowers;
import mchorse.bbs_mod.forms.forms.PathForm;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.path.ReplayPathActions;
import mchorse.bbs_mod.ui.framework.elements.overlay.UINumberOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import org.joml.Vector3d;

import java.util.List;

/**
 * Context menu builder and keybind registration for {@link UIReplayList}.
 */
final class ReplayListContextAndKeys
{
    /* The values of the replay context options setting */
    private static final int OPTIONS_SEPARATED = 1;
    private static final int OPTIONS_COMPACTED = 2;

    private final UIReplayList list;
    private final ReplayListActions actions;

    ReplayListContextAndKeys(UIReplayList list, ReplayListActions actions)
    {
        this.list = list;
        this.actions = actions;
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
        int mode = BBSSettings.replayContextOptions.get();
        boolean separated = mode == OPTIONS_SEPARATED;
        boolean compacted = mode == OPTIONS_COMPACTED;
        /* The next entry opens a group, so in the separated mode it gets a line over it */
        boolean[] divide = {false};

        menu.action(Icons.ADD, UIKeys.SCENE_REPLAYS_CONTEXT_ADD, this.list::addReplay);

        if (film != null)
        {
            menu.action(Icons.FOLDER, UIKeys.SCENE_REPLAYS_CONTEXT_ADD_GROUP, this.list::addGroup);
        }

        if (film != null && this.list.contextGroup != null)
        {
            Replay group = this.list.contextGroup;

            menu.action(Icons.EDIT, UIKeys.SCENE_REPLAYS_CONTEXT_RENAME_GROUP, () -> this.list.renameGroup(group));
            menu.action(Icons.COLOR, UIKeys.SCENE_REPLAYS_CONTEXT_GROUP_COLOR, () -> this.list.openGroupColor(group));

            if (ReplayGroupController.hasCustomColor(group))
            {
                menu.action(Icons.REFRESH, UIKeys.SCENE_REPLAYS_CONTEXT_RESET_GROUP_COLOR, () -> this.list.resetGroupColor(group));
            }

            menu.action(Icons.LIST, UIKeys.SCENE_REPLAYS_CONTEXT_SELECT_GROUP_MEMBERS, () -> this.list.selectGroupMembers(group));
            menu.action(Icons.COPY, UIKeys.SCENE_REPLAYS_CONTEXT_COPY_GROUP, () -> this.list.copyGroup(group));
            menu.action(Icons.DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE_GROUP, () -> this.list.duplicateGroup(group));
            menu.action(Icons.CLOSE, UIKeys.SCENE_REPLAYS_CONTEXT_UNGROUP, () -> this.list.ungroup(group));
            menu.action(Icons.TRASH, UIKeys.SCENE_REPLAYS_CONTEXT_DELETE_GROUP, () -> this.list.deleteGroup(group));
        }

        MapType copiedGroup = Window.getClipboardMap(ReplayGroupController.CLIPBOARD_KEY);

        if (film != null && copiedGroup != null)
        {
            menu.action(Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE_GROUP, () -> this.list.pasteGroup(copiedGroup));
        }

        if (film != null && this.list.selectionInGroup())
        {
            menu.action(Icons.SHIFT_TO, UIKeys.SCENE_REPLAYS_CONTEXT_LEAVE_GROUP, this.list::leaveGroup);
        }

        divide[0] = separated;

        if (this.list.hasReplaySelection())
        {
            this.entry(menu, divide, Icons.COPY, UIKeys.SCENE_REPLAYS_CONTEXT_COPY, this.list::copyReplay);
        }

        MapType copyReplay = Window.getClipboardMap("_CopyReplay");

        if (copyReplay != null)
        {
            this.entry(menu, divide, Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE, () -> this.list.pasteReplay(copyReplay));
        }

        if (film != null)
        {
            int duration = film.camera.calculateDuration();

            if (duration > 0)
            {
                this.entry(menu, divide, Icons.PLAY, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_CAMERA, () -> this.actions.fromCamera(duration));
            }
        }

        this.entry(menu, divide, Icons.BLOCK, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_MODEL_BLOCK, this.actions::fromModelBlock);

        if (this.list.hasReplaySelection())
        {
            boolean shift = Window.isShiftPressed();
            MapType data = Window.getClipboardMap("_CopyKeyframes");

            divide[0] = separated;

            if (film != null)
            {
                this.addPathOptions(menu, divide, film);
                this.entry(menu, divide, Icons.LINK, UIKeys.FILM_REPLAY_LINK_ADD, this::openLinkOptions);
            }

            if (film != null && this.list.hasGroups())
            {
                this.entry(menu, divide, Icons.SHIFT_TO, UIKeys.SCENE_REPLAYS_CONTEXT_MOVE_TO_GROUP, this.list::openMoveToGroupContextMenu);
            }

            if (compacted)
            {
                this.entry(menu, divide, Icons.MORE, UIKeys.SCENE_REPLAYS_CONTEXT_MORE_OPTIONS, () -> this.openMoreOptions(data));
            }
            else
            {
                this.addBatchOptions(menu, divide, data);
            }

            divide[0] = separated;

            this.entry(menu, divide, Icons.DUPE, UIKeys.SCENE_REPLAYS_CONTEXT_DUPE, () ->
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

    private void addPathOptions(ContextMenuManager menu, boolean[] divide, Film film)
    {
        List<Replay> followers = this.list.getSelectedReplays().stream().filter(PathFollowers::isFollower).toList();
        Replay first = this.list.getSelectedReplays().get(0);

        if (!followers.isEmpty())
        {
            this.entry(menu, divide, Icons.CURVES, UIKeys.SCENE_REPLAYS_CONTEXT_FROM_PATH, () ->
            {
                followers.forEach((replay) -> ReplayPathActions.bake(film, replay));
                this.list.updateFilmEditor();
            });
        }
        else if (ReplayPathActions.canMakePath(first))
        {
            this.entry(menu, divide, Icons.CURVES, UIKeys.SCENE_REPLAYS_CONTEXT_TO_PATH, () ->
            {
                PathForm path = ReplayPathActions.createPath(first);

                if (path != null)
                {
                    float tick = Math.min(first.keyframes.x.isEmpty() ? 0F : first.keyframes.x.get(0).getTick(), first.keyframes.z.isEmpty() ? 0F : first.keyframes.z.get(0).getTick());

                    Replay made = this.actions.importForm(path, new Vector3d(first.keyframes.x.interpolate(tick), first.keyframes.y.interpolate(tick), first.keyframes.z.interpolate(tick)));

                    if (made != null)
                    {
                        made.shadow.set(false);
                    }
                }
            });
        }
    }

    private void openLinkOptions()
    {
        List<Replay> replays = this.list.getSelectedReplays();

        this.list.getContext().replaceContextMenu((sub) ->
        {
            sub.autoKeys();

            for (ActorLinks.Kind kind : new ActorLinks.Kind[] {ActorLinks.Kind.LOOK, ActorLinks.Kind.PLACE, ActorLinks.Kind.TURN, ActorLinks.Kind.SIZE})
            {
                sub.action(ReplayLinkActions.getIcon(kind), ReplayLinkActions.getName(kind), () ->
                {
                    replays.forEach((replay) -> ReplayLinkActions.add(replay, kind, this.list.panel.getCursor()));
                    this.list.updateFilmEditor();
                });
            }
        });
    }

    /** Process, offset the time, random textures and paste keyframes: the entries the compacted mode folds into one. */
    private void addBatchOptions(ContextMenuManager menu, boolean[] divide, MapType keyframes)
    {
        this.entry(menu, divide, Icons.ALL_DIRECTIONS, UIKeys.SCENE_REPLAYS_CONTEXT_PROCESS, this.list::processReplays);
        this.entry(menu, divide, Icons.TIME, UIKeys.SCENE_REPLAYS_CONTEXT_OFFSET_TIME, this.actions::offsetTimeReplays);

        if (this.list.getSelectedReplays().size() > 1)
        {
            this.entry(menu, divide, Icons.MATERIAL, UIKeys.SCENE_REPLAYS_CONTEXT_RANDOM_TEXTURES, this.actions::openRandomTexturesOverlay);
        }

        if (keyframes != null)
        {
            this.entry(menu, divide, Icons.PASTE, UIKeys.SCENE_REPLAYS_CONTEXT_PASTE_KEYFRAMES, () -> this.actions.pasteToReplays(keyframes));
        }
    }

    private void openMoreOptions(MapType keyframes)
    {
        this.list.getContext().replaceContextMenu((sub) ->
        {
            sub.autoKeys();
            this.addBatchOptions(sub, new boolean[] {false}, keyframes);
        });
    }

    private void entry(ContextMenuManager menu, boolean[] divide, Icon icon, IKey label, Runnable action)
    {
        ContextAction added = menu.action(icon, label, action);

        if (divide[0])
        {
            added.separatorBefore();
            divide[0] = false;
        }
    }
}
