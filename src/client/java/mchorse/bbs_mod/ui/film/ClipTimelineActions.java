package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.camera.clips.converters.IClipConverter;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.UIAddClipContextMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Clip timeline add/paste/cut/convert/selection helpers for {@link UIClips}.
 */
public class ClipTimelineActions
{
    private final ClipTimelineHost host;

    public ClipTimelineActions(ClipTimelineHost host)
    {
        this.host = host;
    }

    public void showAdds(int mouseX, int mouseY)
    {
        UIContext context = this.host.getContext();

        context.replaceContextMenu((add) ->
        {
            add.action(Icons.CURSOR, UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_AT_CURSOR, () -> this.showAddsAtCursor(context, mouseX, mouseY));
            add.action(Icons.SHIFT_TO, UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_AT_TICK, () -> this.showAddsAtTick(context, mouseX, mouseY));

            if (this.host.getDelegate().getClip() != null)
            {
                add.action(Icons.UPLOAD, UIKeys.CAMERA_TIMELINE_CONTEXT_ADD_ON_TOP, this::showAddsOnTop);
            }

            if (this.host.getFactory().getKeys().contains(Link.bbs("keyframe")))
            {
                add.action(Icons.EDITOR, UIKeys.CAMERA_TIMELINE_CONTEXT_FROM_PLAYER_RECORDING, () -> this.fromReplay(mouseX, mouseY));
            }
        });
    }

    public void showAddsAtCursor()
    {
        UIContext context = this.host.getContext();

        this.showAddsAtCursor(context, context.mouseX, context.mouseY);
    }

    public void showAddsAtCursor(UIContext context, int mouseX, int mouseY)
    {
        this.showAddClips(context, this.checkSize(this.host.fromGraphX(mouseX), this.host.fromLayerY(mouseY), BBSSettings.getDefaultDuration()));
    }

    public void showAddsAtTick()
    {
        UIContext context = this.host.getContext();

        this.showAddsAtTick(context, context.mouseX, context.mouseY);
    }

    public void showAddsAtTick(UIContext context, int mouseX, int mouseY)
    {
        this.showAddClips(context, this.checkSize(this.host.getDelegate().getCursor(), this.host.fromLayerY(mouseY), BBSSettings.getDefaultDuration()));
    }

    public void showAddsOnTop()
    {
        Clip clip = this.host.getDelegate().getClip();
        UIContext context = this.host.getContext();

        this.showAddClips(context, this.checkSize(clip.tick.get(), clip.layer.get() + 1, clip.duration.get()));
    }

    /** Tick, layer and duration of a new clip there, moved and shortened to leave the clips of the layer alone, or null. */
    public Vector3i fit(int tick, int layer, int duration)
    {
        return this.checkSize(tick, layer, duration);
    }

    /** Opens the list of clip types to add one at a place. */
    public void openPicker(Vector3i place)
    {
        this.showAddClips(this.host.getContext(), place);
    }

    public void add(Link type, Vector3i place)
    {
        this.addClip(type, place.x, place.y, place.z);
    }

    public int getReplayDuration(Replay replay)
    {
        return Math.max(1, createReplayClip(replay).duration.get());
    }

    public void addFromReplay(Replay replay, Vector3i place)
    {
        this.addClip(createReplayClip(replay), place.x, place.y, place.z);
    }

    private Vector3i checkSize(int tick, int layer, int duration)
    {
        for (Clip clip : this.host.getClips().get())
        {
            if (clip.layer.get() == layer)
            {
                int l1 = clip.tick.get();
                int r1 = l1 + clip.duration.get();
                int l2 = tick;
                int r2 = l2 + duration;

                if (MathUtils.isInside(l1, r1, l2, r2))
                {
                    if (l1 < r2 && r2 <= r1)
                    {
                        int diff = r2 - l1;

                        duration -= diff;
                    }
                    else if (l2 < r1 && r1 <= r2)
                    {
                        int diff = r1 - l2;

                        tick = r1;
                        duration -= diff;
                    }
                }
            }
        }

        if (duration <= 0)
        {
            return null;
        }

        return new Vector3i(tick, layer, duration);
    }

    private void showAddClips(UIContext context, Vector3i preview)
    {
        if (preview == null)
        {
            this.host.setAddPreview(null);

            this.host.getContext().notifyError(UIKeys.CAMERA_TIMELINE_CANT_FIT_NOTIFICATION);

            return;
        }

        context.replaceContextMenu(new UIAddClipContextMenu(
            this.host.getFactory(),
            (type) -> this.addClip(type, preview.x, preview.y, preview.z),
            () -> this.host.setAddPreview(null)
        ));

        this.host.setAddPreview(preview);
    }

    private void addClip(Link type, int tick, int layer, int duration)
    {
        Clip clip = this.host.getFactory().create(type);

        if (clip instanceof CameraClip)
        {
            ((CameraClip) clip).fromCamera(this.host.getDelegate().getCamera());
        }

        if (clip instanceof SoundActionClip sound)
        {
            /* A new sound clip cuts its sound at its end when the setting of real durations is on */
            sound.fit.set(BBSSettings.recordingSoundRealDuration.get());
        }

        this.addClip(clip, tick, layer, duration);
    }

    /**
     * Add a new clip of given type at mouse coordinates.
     */
    private void addClip(Clip clip, int tick, int layer, int duration)
    {
        clip.layer.set(layer);
        clip.tick.set(tick);
        clip.duration.set(duration);

        this.host.getClips().addClip(clip);
        this.host.pickClip(clip);
    }

    public MapType copyClips()
    {
        MapType data = new MapType();
        ListType clips = new ListType();

        data.put("clips", clips);

        for (Clip clip : this.host.getClipsFromSelection())
        {
            clips.add(this.host.getFactory().toData(clip));
        }

        return data;
    }

    public void pasteClips(MapType data, int mouseX, int mouseY)
    {
        this.pasteClips(data, this.host.fromGraphX(mouseX));
    }

    /**
     * Paste given clip data to timeline.
     */
    public void pasteClips(MapType data, int tick)
    {
        this.host.clearSelection();

        ListType clipsList = data.getList("clips");
        List<Clip> newClips = new ArrayList<>();
        int min = Integer.MAX_VALUE;

        try
        {
            for (BaseType type : clipsList)
            {
                MapType typeMap = type.asMap();
                Clip clip = this.host.getFactory().fromData(typeMap);

                /* fromData keeps uid; pasted clips must not share CLIP binding identity. */
                clip.uid.set("");

                min = Math.min(min, clip.tick.get());

                newClips.add(clip);
            }

            for (Clip clip : newClips)
            {
                clip.tick.set(tick + (clip.tick.get() - min));
                clip.layer.set(this.host.getClips().findFreeLayer(clip));
                this.host.getClips().addClip(clip);
                this.host.addSelected(clip);
            }

            this.host.pickLastSelectedClip();
        }
        catch (Exception e)
        {
            e.printStackTrace();

            this.host.getContext().notifyError(UIKeys.CAMERA_TIMELINE_INCOMPATIBLE_PASTE);
        }
    }

    /**
     * Breakdown currently selected clip into two.
     */
    public void cut()
    {
        List<Clip> selectedClips = this.host.isSelecting() ? this.host.getClipsFromSelection() : new ArrayList<>(this.host.getClips().get());
        Clip original = this.host.getDelegate().getClip();
        int offset = this.host.getDelegate().getCursor();

        this.host.getClips().preNotify();

        for (Clip clip : selectedClips)
        {
            if (clip.locked.get() || !clip.isInside(offset))
            {
                continue;
            }

            Clip copy = clip.breakDown(offset - clip.tick.get());

            if (copy != null)
            {
                clip.duration.set(clip.duration.get() - copy.duration.get());
                copy.tick.set(copy.tick.get() + clip.duration.get());
                this.host.getClips().addClip(copy);
                this.host.addSelected(copy);
            }
        }

        this.host.getClips().postNotify();

        this.host.addSelected(original);
    }

    /**
     * Add available converters to context menu.
     */
    public void addConverters(ContextMenuManager menu, UIContext context)
    {
        ClipFactoryData data = this.host.getFactory().getData(this.host.getDelegate().getClip());
        Collection<Link> converters = data.converters.keySet();

        if (converters.isEmpty())
        {
            return;
        }

        menu.action(Icons.REFRESH, UIKeys.CAMERA_TIMELINE_CONTEXT_CONVERT, () ->
        {
            context.replaceContextMenu((add) ->
            {
                for (Link type : converters)
                {
                    IKey label = UIKeys.CAMERA_TIMELINE_CONTEXT_CONVERT_TO.format(UIKeys.C_CLIP.get(type));

                    add.action(Icons.REFRESH, label, this.host.getFactory().getData(type).color, () -> this.convertTo(type));
                }
            });
        });
    }

    /**
     * Convert currently editing camera clip into given type.
     */
    public void convertTo(Link type)
    {
        List<Clip> clipsFromSelection = this.host.getClipsFromSelection();

        if (clipsFromSelection.isEmpty())
        {
            return;
        }

        for (Clip clip : clipsFromSelection)
        {
            if (clip.getClass() != clipsFromSelection.get(0).getClass())
            {
                return;
            }
        }

        ClipFactoryData data = this.host.getFactory().getData(clipsFromSelection.get(clipsFromSelection.size() - 1));
        IClipConverter converter = data.converters.get(type);
        List<Clip> newClips = new ArrayList<>();

        for (Clip clip : clipsFromSelection)
        {
            Clip converted = converter.convert(clip);

            if (converted == null)
            {
                continue;
            }

            this.host.getClips().remove(clip);
            this.host.getClips().addClip(converted);
            newClips.add(converted);
        }

        if (newClips.isEmpty())
        {
            return;
        }

        this.host.clearSelection();

        for (Clip newClip : newClips)
        {
            this.host.addSelected(newClip);
        }

        this.host.pickLastSelectedClip();
    }

    public void fromReplay(int mouseX, int mouseY)
    {
        Film film = this.host.getDelegate().getFilm();

        this.host.getContext().replaceContextMenu((menu) ->
        {
            for (Replay replay : film.replays.getList())
            {
                Form form = replay.form.get();

                menu.action(Icons.EDITOR, IKey.constant(form == null ? "-" : form.getFormIdOrName()), () ->
                {
                    KeyframeClip clip = createReplayClip(replay);

                    this.addClip(clip, this.host.fromGraphX(mouseX), this.host.fromLayerY(mouseY), clip.duration.get());
                });
            }
        });
    }

    /** A camera keyframe clip with the path of the recording, as long as it. */
    private static KeyframeClip createReplayClip(Replay replay)
    {
        KeyframeClip clip = new KeyframeClip();

        clip.fov.insert(0, 50D);

        clip.x.copyKeyframes(replay.keyframes.x);
        clip.y.copyKeyframes(replay.keyframes.y);
        clip.z.copyKeyframes(replay.keyframes.z);

        clip.yaw.copyKeyframes(replay.keyframes.yaw);
        clip.pitch.copyKeyframes(replay.keyframes.pitch);

        for (Keyframe<Double> keyframe : clip.yaw.getKeyframes())
        {
            keyframe.setValue(180D + keyframe.getValue());
        }

        double size = Math.max(
            clip.x.getLength(),
            Math.max(clip.y.getLength(), Math.max(clip.z.getLength(), Math.max(clip.yaw.getLength(), clip.pitch.getLength())))
        );

        clip.duration.set((int) size);

        return clip;
    }

    public void fadeIn()
    {
        Clip clip = this.host.getDelegate().getClip();

        clip.envelope.fadeIn.set((float) Math.max(0, this.host.getDelegate().getCursor() - clip.tick.get()));
        this.host.getDelegate().fillData();
    }

    public void fadeOut()
    {
        Clip clip = this.host.getDelegate().getClip();

        clip.envelope.fadeOut.set((float) Math.max(0, clip.tick.get() + clip.duration.get() - this.host.getDelegate().getCursor()));
        this.host.getDelegate().fillData();
    }

    private List<Clip> getUnlockedSelection()
    {
        List<Clip> unlocked = new ArrayList<>(this.host.getClipsFromSelection());

        unlocked.removeIf((c) -> c.locked.get());

        return unlocked;
    }

    /**
     * Move clips to cursor.
     */
    public void shiftToCursor()
    {
        List<Clip> clips = this.getUnlockedSelection();

        if (clips.isEmpty())
        {
            return;
        }

        int min = Integer.MAX_VALUE;

        for (Clip clip : clips)
        {
            min = Math.min(min, clip.tick.get());
        }

        int diff = this.host.getDelegate().getCursor() - min;

        for (Clip clip : clips)
        {
            clip.tick.set(clip.tick.get() + diff);
        }

        this.host.getDelegate().fillData();
    }

    /**
     * Move duration of currently selected clip(s) to cursor.
     */
    public void shiftDurationToCursor()
    {
        List<Clip> clips = this.getUnlockedSelection();

        if (clips.isEmpty())
        {
            return;
        }

        for (Clip clip : clips)
        {
            int offset = clip.tick.get();

            if (this.host.getDelegate().getCursor() > offset)
            {
                clip.duration.set(this.host.getDelegate().getCursor() - offset);
            }
            else if (this.host.getDelegate().getCursor() < offset + clip.duration.get())
            {
                clip.tick.set(this.host.getDelegate().getCursor());
                clip.duration.set(clip.duration.get() + offset - this.host.getDelegate().getCursor());
            }
        }

        this.host.getDelegate().fillData();
    }

    /**
     * Remove currently selected camera clip(s) from the camera work.
     */
    public void removeSelected()
    {
        List<Clip> selectedClips = this.getUnlockedSelection();

        if (selectedClips.isEmpty())
        {
            return;
        }

        for (Clip clip : selectedClips)
        {
            this.host.getClips().remove(clip);
        }

        this.host.pickClip(null);
    }

    /**
     * Toggle enabled option of all selected clips
     */
    public void toggleEnabled()
    {
        List<Clip> clips = this.host.getClipsFromSelection();

        if (clips.isEmpty())
        {
            return;
        }

        for (Clip clip : clips)
        {
            clip.enabled.set(!clip.enabled.get());
        }

        this.host.getDelegate().fillData();
    }

    /**
     * Toggle locked option of all selected clips
     */
    public void toggleLocked()
    {
        List<Clip> clips = this.host.getClipsFromSelection();

        if (clips.isEmpty())
        {
            return;
        }

        boolean lock = clips.stream().anyMatch((c) -> !c.locked.get());

        for (Clip clip : clips)
        {
            clip.locked.set(lock);
        }

        this.host.getDelegate().fillData();
    }

    public void selectBefore()
    {
        int i = 0;

        this.host.clearSelection();

        for (Clip clip : this.host.getClips().get())
        {
            if (clip.tick.get() < this.host.getDelegate().getCursor())
            {
                this.host.addSelectionIndex(i);
            }

            i += 1;
        }

        this.host.getDelegate().pickClip(!this.host.isSelecting() ? null : this.host.getClipsFromSelection().get(0));
    }

    public void selectAll()
    {
        this.host.clearSelection();

        for (Clip clip : this.host.getClips().get())
        {
            this.host.addSelected(clip);
        }

        this.host.pickLastSelectedClip();
    }

    public void selectTrack()
    {
        Clip clip = this.host.getDelegate().getClip();
        int layer = this.host.fromLayerY(this.host.getContext().mouseY);

        if (layer < 0 && clip != null)
        {
            layer = clip.layer.get();
        }

        if (layer < 0)
        {
            return;
        }

        this.host.clearSelection();

        for (Clip c : this.host.getClips().get())
        {
            if (c.layer.get() == layer)
            {
                this.host.addSelected(c);
            }
        }

        this.host.pickLastSelectedClip();
    }

    /**
     * Like {@link #selectBefore()} but only clips on the layer under the mouse (same rules as {@link #selectTrack()}).
     */
    public void selectTrackBefore()
    {
        Clip clip = this.host.getDelegate().getClip();
        int layer = this.host.fromLayerY(this.host.getContext().mouseY);

        if (layer < 0 && clip != null)
        {
            layer = clip.layer.get();
        }

        if (layer < 0)
        {
            return;
        }

        int cursor = this.host.getDelegate().getCursor();
        int i = 0;

        this.host.clearSelection();

        for (Clip c : this.host.getClips().get())
        {
            if (c.layer.get() == layer && c.tick.get() < cursor)
            {
                this.host.addSelectionIndex(i);
            }

            i += 1;
        }

        this.host.getDelegate().pickClip(!this.host.isSelecting() ? null : this.host.getClipsFromSelection().get(0));
    }

    /**
     * Like {@link #selectAfter()} but only clips on the layer under the mouse (same rules as {@link #selectTrack()}).
     */
    public void selectTrackAfter()
    {
        Clip clip = this.host.getDelegate().getClip();
        int layer = this.host.fromLayerY(this.host.getContext().mouseY);

        if (layer < 0 && clip != null)
        {
            layer = clip.layer.get();
        }

        if (layer < 0)
        {
            return;
        }

        int cursor = this.host.getDelegate().getCursor();
        int i = 0;

        this.host.clearSelection();

        for (Clip c : this.host.getClips().get())
        {
            if (c.layer.get() == layer && c.tick.get() + c.duration.get() > cursor)
            {
                this.host.addSelectionIndex(i);
            }

            i += 1;
        }

        this.host.getDelegate().pickClip(!this.host.isSelecting() ? null : this.host.getClipsFromSelection().get(0));
    }

    public void selectAfter()
    {
        int i = 0;

        this.host.clearSelection();

        for (Clip clip : this.host.getClips().get())
        {
            if (clip.tick.get() + clip.duration.get() > this.host.getDelegate().getCursor())
            {
                this.host.addSelectionIndex(i);
            }

            i += 1;
        }

        this.host.getDelegate().pickClip(!this.host.isSelecting() ? null : this.host.getClipsFromSelection().get(0));
    }
}
