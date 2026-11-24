package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.presets.UIPresetContextMenu;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Supplier;

/**
 * Context menu and keybind wiring for {@link UIClips}.
 */
final class ClipTimelineKeys
{
    private ClipTimelineKeys()
    {}

    static void fillContextMenu(UIClips clips, ContextMenuManager menu)
    {
        if (!clips.canEditTimeline())
        {
            return;
        }

        UIContext context = clips.getContext();
        int mouseX = context.mouseX;
        int mouseY = context.mouseY;
        boolean hasSelected = clips.delegate.getClip() != null;

        menu.custom(new UIPresetContextMenu(clips.copyPasteController, mouseX, mouseY)
            .labels(UIKeys.CAMERA_TIMELINE_CONTEXT_COPY, UIKeys.CAMERA_TIMELINE_CONTEXT_PASTE));

        if (clips.fromLayerY(mouseY) < 0)
        {
            return;
        }

        menu.action(Icons.ADD, UIKeys.CAMERA_TIMELINE_CONTEXT_ADD, () -> clips.actions.showAdds(mouseX, mouseY));

        if (hasSelected)
        {
            Clip current = clips.delegate.getClip();
            boolean locked = current != null && current.locked.get();

            clips.actions.addConverters(menu, context);
            menu.action(locked ? Icons.UNLOCKED : Icons.LOCKED, locked ? UIKeys.CAMERA_TIMELINE_CONTEXT_UNLOCK : UIKeys.CAMERA_TIMELINE_CONTEXT_LOCK, clips.actions::toggleLocked);
            menu.action(Icons.CUT, UIKeys.CAMERA_TIMELINE_CONTEXT_CUT, clips.actions::cut);
            menu.action(Icons.MOVE_TO, UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT, clips.actions::shiftToCursor);
            menu.action(Icons.SHIFT_TO, UIKeys.CAMERA_TIMELINE_CONTEXT_SHIFT_DURATION, clips.actions::shiftDurationToCursor);
        }

        menu.action(Icons.EXCHANGE, UIKeys.CAMERA_TIMELINE_CONTEXT_REORGANIZE, () -> clips.clips.sortLayers());

        if (hasSelected)
        {
            menu.action(Icons.REMOVE, UIKeys.CAMERA_TIMELINE_CONTEXT_REMOVE_CLIPS, Colors.NEGATIVE, clips.actions::removeSelected);
        }
    }

    static void register(UIClips clips)
    {
        Supplier<Boolean> canUseKeybinds = () -> clips.delegate.canUseKeybinds() && !clips.hasEmbeddedView();
        Supplier<Boolean> canUseKeybindsSelected = () -> clips.delegate.getClip() != null && canUseKeybinds.get();
        Supplier<Boolean> canEditKeybinds = () -> canUseKeybinds.get() && clips.canEditTimeline();
        Supplier<Boolean> canEditKeybindsSelected = () -> canUseKeybindsSelected.get() && clips.canEditTimeline();

        clips.keys().register(Keys.KEYFRAMES_MAXIMIZE, clips::resetView).category(UIClips.KEYS_CATEGORY);
        clips.keys().register(Keys.DESELECT, () -> clips.pickClip(null)).category(UIClips.KEYS_CATEGORY).active(canUseKeybindsSelected);
        clips.keys().register(Keys.ADD_ON_TOP, clips.actions::showAddsOnTop).category(UIClips.KEYS_CATEGORY).active(canEditKeybindsSelected);
        clips.keys().register(Keys.ADD_AT_CURSOR, clips.actions::showAddsAtCursor).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.ADD_AT_TICK, clips.actions::showAddsAtTick).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.COPY, () ->
        {
            if (clips.copyPasteController.copy())
            {
                UIUtils.playClick();
            }
        }).category(UIClips.KEYS_CATEGORY).active(canUseKeybindsSelected);
        clips.keys().register(Keys.CUT, () ->
        {
            if (clips.copyPasteController.cut(clips.actions::removeSelected))
            {
                UIUtils.playClick();
            }
        }).category(UIClips.KEYS_CATEGORY).active(canEditKeybindsSelected);
        clips.keys().register(Keys.PASTE, () ->
        {
            UIContext context = clips.getContext();

            if (clips.copyPasteController.paste(context.mouseX, context.mouseY))
            {
                UIUtils.playClick();
            }
        }).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.PRESETS, () ->
        {
            UIContext context = clips.getContext();

            if (clips.copyPasteController.canPreviewPresets())
            {
                clips.copyPasteController.openPresets(context, context.mouseX, context.mouseY);
                UIUtils.playClick();
            }
        }).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_CUT, clips.actions::cut).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.CLIP_SHIFT, clips.actions::shiftToCursor).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.CLIP_DURATION, clips.actions::shiftDurationToCursor).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.DELETE, clips.actions::removeSelected).label(UIKeys.CAMERA_TIMELINE_CONTEXT_REMOVE_CLIPS).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.CLIP_ENABLE, clips.actions::toggleEnabled).category(UIClips.KEYS_CATEGORY).active(canEditKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_ALL, clips.actions::selectAll).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_TRACK, clips.actions::selectTrack).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_TRACK_BEFORE, clips.actions::selectTrackBefore).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_TRACK_AFTER, clips.actions::selectTrackAfter).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_AFTER, clips.actions::selectAfter).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.CLIP_SELECT_BEFORE, clips.actions::selectBefore).category(UIClips.KEYS_CATEGORY).active(canUseKeybinds);
        clips.keys().register(Keys.FADE_IN, () ->
        {
            Clip clip = clips.delegate.getClip();
            int tick = Math.max(0, clips.delegate.getCursor() - clip.tick.get());

            clip.envelope.fadeIn.set((float) tick);
            clips.delegate.fillData();
        }).category(UIClips.KEYS_CATEGORY).active(canUseKeybindsSelected);
        clips.keys().register(Keys.FADE_OUT, () ->
        {
            Clip clip = clips.delegate.getClip();
            int tick = Math.max(0, clip.tick.get() + clip.duration.get() - clips.delegate.getCursor());

            clip.envelope.fadeOut.set((float) tick);
            clips.delegate.fillData();
        }).category(UIClips.KEYS_CATEGORY).active(canUseKeybindsSelected);
    }
}
