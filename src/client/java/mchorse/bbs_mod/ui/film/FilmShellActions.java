package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.clips.modifiers.TranslateClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.coop.UICoopInvitePanel;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.overlay.UICRUDOverlayPanel;
import mchorse.bbs_mod.ui.film.utils.undo.UIUndoHistoryOverlay;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UINumberOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.KeyframeSegment;

import net.minecraft.client.MinecraftClient;

import java.util.Map;
import java.util.Set;

/**
 * Film options context menu, in-editor duplicate, and tab-sync rename/delete helpers.
 *
 * <p>The menubar mounts these actions; this type owns the menu body and film data helpers.</p>
 */
public class FilmShellActions
{
    public interface Host
    {
        UIFilmPanel panel();

        Film data();

        Film getData();

        IKey getTitle();

        UIContext uiContext();

        int getCursor();

        Camera getCamera();

        UIFilmOverlayPanel overlay();

        void setDuplicateFilmIcon(UIIcon icon);

        void pickData(String id);

        void save();

        void fill(Film data);

        void onDataRenamed(String from, String to);

        void onDataFolderRenamed(String fromPath, String name);

        void onDataRemoved(String id);

        void onDataFolderRemoved(String folder);

        void updateTabVisibility();
    }

    private final Host host;

    public FilmShellActions(Host host)
    {
        this.host = host;
    }

    public void fillHistoryToolsMenu(ContextMenuManager menu)
    {
        Film data = this.host.data();

        if (data == null)
        {
            return;
        }

        UIFilmPanel panel = this.host.panel();
        UIContext context = this.host.uiContext();

        menu.action(Icons.LIST, UIKeys.FILM_OPEN_HISTORY, () ->
        {
            UIOverlay.addOverlay(context, new UIUndoHistoryOverlay(panel), 320, 0.65F);
        });

        if (CollabFilmClientNetwork.isConnected())
        {
            menu.action(Icons.GRAPH, UIKeys.COLLAB_COMMITS_OPEN_HISTORY, () -> CommitUi.openFilm(data.getId()));
        }
    }

    public void fillCollabToolsMenu(ContextMenuManager menu)
    {
        Film data = this.host.data();

        if (data == null || !CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        UIContext context = this.host.uiContext();

        if (BbsOpClientState.canInviteCoop() && !CoopSessionClient.isInSession() && data.replays.getList().size() >= 2)
        {
            menu.action(Icons.USER, UIKeys.COLLAB_COOP_MENU_REQUEST, () ->
            {
                UIOverlay.addOverlay(context, new UICoopInvitePanel(data.getId()), 360, 320);
            });
        }

        CoopSessionClient.Room room = CoopSessionClient.room;

        if (room != null && room.isRecording())
        {
            MinecraftClient mc = MinecraftClient.getInstance();

            if (mc.player != null && room.host.equals(mc.player.getUuid()))
            {
                menu.action(Icons.CLOSE, UIKeys.COLLAB_COOP_MENU_DISBAND, () -> CollabCoopClientNetwork.sendCancel(room.id));
            }
        }
    }

    public void fillEditorToolsMenu(ContextMenuManager menu)
    {
        Film data = this.host.data();

        if (data == null)
        {
            return;
        }

        UIContext context = this.host.uiContext();

        menu.action(Icons.ARROW_RIGHT, UIKeys.FILM_MOVE_TITLE, () ->
        {
            UIFilmMoveOverlayPanel movePanel = new UIFilmMoveOverlayPanel((vector) ->
            {
                Film film = this.host.data();

                if (film == null)
                {
                    return;
                }

                int topLayer = film.camera.getTopLayer() + 1;
                int duration = film.camera.calculateDuration();
                double dx = vector.x;
                double dy = vector.y;
                double dz = vector.z;

                BaseValue.edit(film, (__) ->
                {
                    TranslateClip clip = new TranslateClip();

                    clip.layer.set(topLayer);
                    clip.duration.set(duration);
                    clip.translate.get().set(dx, dy, dz);
                    __.camera.addClip(clip);

                    for (Replay replay : __.replays.getList())
                    {
                        for (Keyframe<Double> keyframe : replay.keyframes.x.getKeyframes()) keyframe.setValue(keyframe.getValue() + dx);
                        for (Keyframe<Double> keyframe : replay.keyframes.y.getKeyframes()) keyframe.setValue(keyframe.getValue() + dy);
                        for (Keyframe<Double> keyframe : replay.keyframes.z.getKeyframes()) keyframe.setValue(keyframe.getValue() + dz);

                        replay.actions.shift(dx, dy, dz);
                    }
                });
            });

            UIOverlay.addOverlay(context, movePanel, 200, 0.9F);
        });

        menu.action(Icons.TIME, UIKeys.FILM_INSERT_SPACE_TITLE, () ->
        {
            UINumberOverlayPanel numberPanel = new UINumberOverlayPanel(UIKeys.FILM_INSERT_SPACE_TITLE, UIKeys.FILM_INSERT_SPACE_DESCRIPTION, (d) ->
            {
                Film film = this.host.data();

                if (d.intValue() <= 0 || film == null)
                {
                    return;
                }

                int cursor = this.host.getCursor();

                for (Replay replay : film.replays.getList())
                {
                    for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
                    {
                        channel.insertSpace(cursor, d.intValue());
                    }

                    for (KeyframeChannel channel : replay.properties.properties.values())
                    {
                        channel.insertSpace(cursor, d.intValue());
                    }
                }
            });

            numberPanel.value.limit(1).integer().setValue(1D);

            UIOverlay.addOverlay(context, numberPanel);
        });

        menu.action(Icons.GEAR, UIKeys.FILM_PLAYER_SETTINGS, () ->
        {
            UIOverlay.addOverlay(context, new UIFilmPlayerSettingsOverlayPanel(this.host.getData()), 280, 0.8F);
        });

        menu.action(Icons.HELP, UIKeys.FILM_DETAILS_BUTTON, () -> this.host.panel().openFilmProperties());
    }

    public UICRUDOverlayPanel createOverlayPanel()
    {
        UIFilmOverlayPanel crudPanel = new UIFilmOverlayPanel(this.host.getTitle(), this.host.panel(), this.host::pickData);

        UIIcon duplicateFilm = new UIIcon(Icons.SCENE, (b) ->
        {
            UIPromptOverlayPanel prompt = new UIPromptOverlayPanel(
                UIKeys.GENERAL_DUPE,
                UIKeys.PANELS_MODALS_DUPE,
                (str) -> this.dupeData(crudPanel.namesList.getPath(str).toString())
            );

            prompt.text.setText(crudPanel.namesList.getCurrentFirst().getLast());
            prompt.text.filename();

            UIOverlay.addOverlay(this.host.uiContext(), prompt);
        });

        this.host.setDuplicateFilmIcon(duplicateFilm);
        crudPanel.icons.add(duplicateFilm);

        return crudPanel;
    }

    public void dupeCurrentFilmTo(String name)
    {
        this.dupeData(name);
    }

    public void renameFilmId(String from, String to)
    {
        if (from == null || to == null || from.equals(to))
        {
            return;
        }

        Film data = this.host.data();

        if (data != null && from.equals(data.getId()))
        {
            data.setId(to);
        }

        this.host.onDataRenamed(from, to);
    }

    public void renameFilmFolder(String fromPath, String name)
    {
        if (fromPath == null || name == null || name.trim().isEmpty())
        {
            return;
        }

        String oldPrefix = fromPath + "/";
        int slash = fromPath.lastIndexOf('/');
        String parentPath = slash >= 0 ? fromPath.substring(0, slash + 1) : "";
        String newPrefix = parentPath + name + "/";
        Film data = this.host.data();

        if (data != null)
        {
            String id = data.getId();

            if (id != null && id.startsWith(oldPrefix))
            {
                data.setId(newPrefix + id.substring(oldPrefix.length()));
            }
        }

        this.host.onDataFolderRenamed(fromPath, name);
    }

    public void deleteFilmIds(Set<String> ids)
    {
        if (ids == null || ids.isEmpty())
        {
            return;
        }

        for (String id : ids)
        {
            this.host.onDataRemoved(id);
        }

        this.host.updateTabVisibility();
    }

    public void deleteFilmFolders(Set<String> folderPaths)
    {
        if (folderPaths == null || folderPaths.isEmpty())
        {
            return;
        }

        for (String folder : folderPaths)
        {
            if (folder != null && !folder.isEmpty())
            {
                this.host.onDataFolderRemoved(folder);
            }
        }

        this.host.updateTabVisibility();
    }

    private void dupeData(String name)
    {
        if (this.host.getData() != null && !this.host.overlay().namesList.hasInHierarchy(name))
        {
            this.host.save();
            this.host.overlay().namesList.addFile(name);

            Film data = this.createDuplicateFilm(name, this.host.data());

            this.host.fill(data);
            this.host.save();
        }
    }

    /** Gives a replay the modifiers and the constraints another one has in the film, with the values that their tracks have at a tick. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void copyModifiers(Replay replay, Replay copy, int tick)
    {
        copy.contextModifiers.fromData(replay.contextModifiers.toData());
        copy.contextFolders.fromData(replay.contextFolders.toData());
        replay.modifierKeyframes.expressionPaths().forEach((path) -> copy.modifierKeyframes.setExpression(path, replay.modifierKeyframes.getExpression(path)));
        replay.modifierKeyframes.forEachPath((path) ->
        {
            KeyframeChannel channel = replay.modifierKeyframes.get(path);
            KeyframeSegment segment = channel == null || channel.isEmpty() ? null : channel.find(tick);
            KeyframeChannel own = segment == null ? null : copy.modifierKeyframes.getOrCreate(path, channel.getFactory());

            if (own != null)
            {
                own.insert(0, segment.createInterpolated());
            }
        });
    }

    private Film createDuplicateFilm(String name, Film source)
    {
        Film data = new Film();
        Position position = new Position();
        IdleClip idle = new IdleClip();
        int tick = this.host.getCursor();

        position.set(this.host.getCamera());
        idle.duration.set(BBSSettings.getDefaultDuration());
        idle.position.set(position);
        data.camera.addClip(idle);
        data.setId(name);
        data.stampCreationTimeNow();

        for (Replay replay : source.replays.getList())
        {
            Replay copy = new Replay(replay.getId());

            copy.form.set(FormUtils.copy(replay.form.get()));
            /* What other replays follow or are tied to is known by it */
            copy.uid.set(replay.uid.get());
            copyModifiers(replay, copy, tick);

            for (KeyframeChannel<?> channel : replay.keyframes.getChannels())
            {
                if (!channel.isEmpty())
                {
                    KeyframeChannel newChannel = (KeyframeChannel) copy.keyframes.get(channel.getId());

                    newChannel.insert(0, channel.interpolate(tick));
                }
            }

            for (Map.Entry<String, KeyframeChannel> entry : replay.properties.properties.entrySet())
            {
                KeyframeChannel channel = entry.getValue();

                if (channel.isEmpty())
                {
                    continue;
                }

                KeyframeChannel newChannel = new KeyframeChannel(channel.getId(), channel.getFactory());
                KeyframeSegment segment = channel.find(tick);

                if (segment != null)
                {
                    newChannel.insert(0, segment.createInterpolated());
                }

                if (!newChannel.isEmpty())
                {
                    copy.properties.properties.put(newChannel.getId(), newChannel);
                    copy.properties.add(newChannel);
                }
            }

            data.replays.add(copy);
        }

        return data;
    }
}
