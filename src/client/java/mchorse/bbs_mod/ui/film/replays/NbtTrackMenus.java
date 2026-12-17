package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.film.replays.MobNbtConversion;
import mchorse.bbs_mod.film.replays.MobNbtSnapshot;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.capture.UIExcludedKeysOverlayPanel;
import mchorse.bbs_mod.ui.film.replays.capture.UIRemoveNbtTracksOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeTrackLayout;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.nbt.CompoundTag;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The NBT options of a mob replay: keys added by hand, the conversions between the single track and the tracks per key,
 * the excluded keys, a copy of the whole NBT at the playhead and the removal of tracks. They show on the right click over
 * the NBT group, its data group or one of its tracks, and from the button of the group.
 */
final class NbtTrackMenus
{
    private NbtTrackMenus()
    {}

    static void add(ContextMenuManager menu, UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay, UIKeyframeSheet clicked)
    {
        add(menu, editor, filmPanel, replay, clicked, isOverNbtTracks(editor, clicked));
    }

    /** @param over whether the options of the NBT group are asked for, as on a click over it or on its button */
    static void add(ContextMenuManager menu, UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay, UIKeyframeSheet clicked, boolean over)
    {
        if (replay == null || !(replay.form.get() instanceof MobForm form))
        {
            return;
        }

        if (over)
        {
            NbtKeyEntry entry = new NbtKeyEntry(editor, filmPanel, replay, form);

            menu.action(Icons.ADD, UIKeys.FILM_MOB_CAPTURE_ADD_KEY, entry::openAddKey);
            menu.action(Icons.PASTE, UIKeys.FILM_MOB_CAPTURE_PASTE_NBT, entry::pasteClipboard);
            menu.action(Icons.CONVERT, UIKeys.FILM_MOB_CAPTURE_BASE_NBT, entry::baseToKeyframes);
        }

        boolean onSingle = clicked != null && MobNbtConversion.SINGLE.equals(clicked.id);

        if (MobNbtConversion.hasSingleTrack(replay) && (over || onSingle))
        {
            menu.action(Icons.CONVERT, UIKeys.FILM_MOB_CAPTURE_TO_MULTIPLE, () -> convert(editor, filmPanel, UIKeys.FILM_MOB_CAPTURE_TO_MULTIPLE, UIKeys.FILM_MOB_CAPTURE_TO_MULTIPLE_MESSAGE, () -> MobNbtConversion.toMultiple(replay)));
        }

        if (!over)
        {
            return;
        }

        /* With no track of either kind this is how the single track is started */
        if (MobNbtConversion.countKeyTracks(replay) >= 1 || !MobNbtConversion.hasSingleTrack(replay))
        {
            menu.action(Icons.CONVERT, UIKeys.FILM_MOB_CAPTURE_TO_SINGLE, () -> convert(editor, filmPanel, UIKeys.FILM_MOB_CAPTURE_TO_SINGLE, UIKeys.FILM_MOB_CAPTURE_TO_SINGLE_MESSAGE, () -> MobNbtConversion.toSingle(replay)));
        }

        if (clicked != null && NbtTrackId.isAnyTrack(clicked.id) && isWholeNumber(clicked.channel))
        {
            boolean marked = replay.isWorldTime(clicked.id);

            menu.action(marked ? Icons.CHECKMARK : Icons.TIME, UIKeys.FILM_MOB_CAPTURE_WORLD_TIME, marked, () -> replay.toggleWorldTime(clicked.id));
        }

        Set<String> targets = targets(editor, clicked);

        menu.action(Icons.FILTER, UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS, () -> openExcludedKeys(editor, replay));
        menu.action(Icons.COPY, UIKeys.FILM_MOB_CAPTURE_COPY_NBT, () -> copyNbt(editor, filmPanel, replay));

        if (!targets.isEmpty())
        {
            menu.action(Icons.REMOVE, UIKeys.FILM_MOB_CAPTURE_REMOVE_KEY, () -> remove(editor, filmPanel, replay, targets));
        }
    }

    /** Asks before converting, then converts and shows the result. */
    private static void convert(UIReplaysEditor editor, UIFilmPanel filmPanel, IKey title, IKey message, Runnable conversion)
    {
        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(title, message, (confirmed) ->
        {
            if (confirmed)
            {
                conversion.run();
                editor.updateChannelsList();
                filmPanel.getController().createEntities();
            }
        });

        UIOverlay.addOverlay(editor.getContext(), panel, 260, 170);
    }

    /** Whether the track holds whole numbers long enough to be a world time. */
    private static boolean isWholeNumber(KeyframeChannel<?> channel)
    {
        if (channel.getFactory() == KeyframeFactories.INTEGER || channel.getFactory() == KeyframeFactories.LONG)
        {
            return true;
        }

        return !channel.isEmpty() && channel.getKeyframes().get(0).getValue() instanceof NbtTrackValue value
            && (value.kind() == NbtValueKind.INT || value.kind() == NbtValueKind.LONG);
    }

    /** Whether the click is on the group of the NBT tracks, on its data group, or on one of the tracks. */
    private static boolean isOverNbtTracks(UIReplaysEditor editor, UIKeyframeSheet clicked)
    {
        if (clicked != null)
        {
            return NbtTrackId.isAnyTrack(clicked.id);
        }

        if (!(editor.keyframeEditor.view.getGraph() instanceof UIKeyframeDopeSheet dopeSheet))
        {
            return false;
        }

        UIKeyframeGroup group = dopeSheet.getGroup(editor.getContext().mouseY);

        return group instanceof UIKeyframeTrackLayout.TrackGroup track && (track.id.endsWith(":nbt") || track.id.endsWith(":nbt:data"));
    }

    /** The NBT and data tracks an action acts on: the one under the cursor and those with selected keyframes. */
    private static Set<String> targets(UIReplaysEditor editor, UIKeyframeSheet clicked)
    {
        Set<String> ids = new LinkedHashSet<>();

        if (clicked != null && NbtTrackId.isAnyTrack(clicked.id))
        {
            ids.add(clicked.id);
        }

        for (UIKeyframeSheet sheet : editor.keyframeEditor.view.getGraph().getSheets())
        {
            if (NbtTrackId.isAnyTrack(sheet.id) && !sheet.selection.getSelected().isEmpty())
            {
                ids.add(sheet.id);
            }
        }

        return ids;
    }

    private static void openExcludedKeys(UIReplaysEditor editor, Replay replay)
    {
        UIExcludedKeysOverlayPanel panel = new UIExcludedKeysOverlayPanel(replay.excludedNbtKeys.get(), replay.excludedNbtKeys::set);

        UIOverlay.addOverlay(editor.getContext(), panel, 260, 300);
    }

    private static void copyNbt(UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay)
    {
        CompoundTag nbt = MobNbtSnapshot.of(replay, replay.getTick(filmPanel.getCursor()));

        if (nbt != null)
        {
            Window.setClipboard(nbt.toString());
            editor.getContext().notifySuccess(UIKeys.FILM_MOB_CAPTURE_NBT_COPIED);
        }
    }

    private static void remove(UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay, Set<String> ids)
    {
        UIRemoveNbtTracksOverlayPanel panel = new UIRemoveNbtTracksOverlayPanel(ids.size(), (exclude) ->
        {
            BaseValue.edit(replay.properties, (properties) -> ids.forEach(properties::removeChannel));

            if (exclude)
            {
                Set<String> keys = new HashSet<>(replay.excludedNbtKeys.get());

                /* The excluded list holds a data entry by the id of its track and an NBT key by its path */
                for (String id : ids)
                {
                    keys.add(NbtTrackId.isDataTrack(id) ? id : NbtTrackId.flatKey(id));
                }

                replay.excludedNbtKeys.set(keys);
            }

            editor.updateChannelsList();
            /* The entities of the film hold the values the removed tracks gave them */
            filmPanel.getController().createEntities();
        });

        UIOverlay.addOverlay(editor.getContext(), panel, 260, 150);
    }
}
