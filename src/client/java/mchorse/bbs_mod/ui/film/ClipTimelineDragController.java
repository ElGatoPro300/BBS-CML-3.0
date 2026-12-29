package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.markers.FilmMarker;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;

import org.joml.Vector3i;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Owns clip timeline grab/drag state and collision/snap logic for {@link UIClips}.
 */
public class ClipTimelineDragController
{
    private final ClipTimelineDragHost host;

    private boolean canGrab;
    private boolean grabbing;
    private int grabMode;
    private int initialX;

    private List<Clip> grabbedClips = Collections.emptyList();
    private List<Clip> otherClips = Collections.emptyList();
    private Set<Integer> snappingPoints = new HashSet<>();
    private List<Vector3i> grabbedData = new ArrayList<>();
    private List<Integer> grabbedOffsets = new ArrayList<>();

    public ClipTimelineDragController(ClipTimelineDragHost host)
    {
        this.host = host;
    }

    public boolean isGrabbing()
    {
        return this.grabbing;
    }

    public boolean canGrab()
    {
        return this.canGrab;
    }

    public int getGrabMode()
    {
        return this.grabMode;
    }

    public void endGrab()
    {
        this.submitGrabUndo();

        this.grabMode = 0;
        this.grabbing = false;
        this.canGrab = false;
        this.grabbedClips = Collections.emptyList();
        this.otherClips = Collections.emptyList();
        this.snappingPoints.clear();
        this.grabbedData.clear();
        this.grabbedOffsets.clear();
    }

    private List<Clip> getUnlockedSelection()
    {
        List<Clip> unlocked = new ArrayList<>(this.host.getClipsFromSelection());

        unlocked.removeIf((c) -> c.locked.get());

        return unlocked;
    }

    public void beginGrab(Clip clip, UIContext context, int mouseX, int mouseY)
    {
        if (clip.locked.get())
        {
            return;
        }

        List<Clip> unlocked = this.getUnlockedSelection();

        if (unlocked.isEmpty())
        {
            return;
        }

        this.grabMode = this.host.getClipHandle(clip, context, this.host.getLayerHeight());
        this.canGrab = false;
        this.grabbing = true;
        this.grabbedClips = unlocked;
        this.otherClips = new ArrayList<>(this.host.getClips().get());
        this.otherClips.removeIf(this.grabbedClips::contains);
        this.snappingPoints.clear();
        this.snappingPoints.add(this.host.getDelegate().getCursor());

        if (BBSSettings.editorSnapToMarkers.get())
        {
            /* TODO: generalize this code. Check also other places getMult() */
            int mult = this.host.getScale().getMult() * 2;
            int start = (int) this.host.getScale().getMinValue();
            int end = (int) this.host.getScale().getMaxValue();
            int max = Integer.MAX_VALUE;

            start -= start % mult;
            end -= end % mult;

            start = MathUtils.clamp(start, 0, max);
            end = MathUtils.clamp(end, mult, max);

            for (int j = start; j <= end; j += mult)
            {
                this.snappingPoints.add(j);
            }
        }
        else
        {
            this.snappingPoints.add(0);
        }

        for (Clip otherClip : this.otherClips)
        {
            this.snappingPoints.add(otherClip.tick.get());
            this.snappingPoints.add(otherClip.tick.get() + otherClip.duration.get());
        }

        Film film = this.host.getDelegate().getFilm();

        if (film != null)
        {
            for (FilmMarker marker : film.markers.getList())
            {
                this.snappingPoints.add(marker.tick.get());
            }
        }

        this.initialX = mouseX;
        this.grabbedData.clear();
        this.grabbedOffsets.clear();

        for (Clip selectedClip : this.grabbedClips)
        {
            this.grabbedData.add(new Vector3i(selectedClip.tick.get(), selectedClip.layer.get(), selectedClip.duration.get()));
            this.grabbedOffsets.add(this.getClipOffset(selectedClip));
        }
    }

    public boolean tryArmGrab(int mouseX, int mouseY, int initialX, int initialY)
    {
        if (!this.canGrab && (Math.abs(mouseX - initialX) > 1 || Math.abs(mouseY - initialY) > 1 || Window.isAltPressed()))
        {
            this.canGrab = true;

            return true;
        }

        return this.canGrab;
    }

    public void updateDrag(int mouseX, int mouseY, int initialX, int initialY)
    {
        if (!this.canGrab)
        {
            return;
        }

        this.initialX = initialX;
        this.dragClips(mouseX, mouseY, initialX, initialY);
    }

    public void moveSelectedBy(int dx)
    {
        List<Clip> selected = this.getUnlockedSelection();

        if (selected.isEmpty())
        {
            return;
        }

        List<Vector3i> data = new ArrayList<>(selected.size());

        for (Clip clip : selected)
        {
            data.add(new Vector3i(clip.tick.get(), clip.layer.get(), clip.duration.get()));
        }

        List<Clip> others = new ArrayList<>(this.host.getClips().get());
        others.removeIf(selected::contains);

        int[] adjusted = this.resolveCollisions(others, data, dx, 0);

        if (adjusted[0] == 0)
        {
            return;
        }

        for (int i = 0; i < selected.size(); i++)
        {
            Vector3i clipData = data.get(i);

            this.setClipData(selected.get(i), clipData.x() + adjusted[0], clipData.y(), clipData.z());
        }

        this.host.notifyFillData();
    }

    private void dragClips(int mouseX, int mouseY, int initialX, int initialY)
    {
        List<Clip> others = Window.isAltPressed() ? Collections.emptyList() : this.otherClips;
        int dx = this.host.fromGraphX(mouseX) - this.host.fromGraphX(initialX);
        int dy = this.host.fromLayerY(mouseY) - this.host.fromLayerY(initialY);

        if (this.grabMode == 0) this.moveClips(others, dx, dy);
        else if (this.grabMode == 1) this.dragLeftEdge(others, dx, dy);
        else if (this.grabMode == 2) this.dragRightEdge(others, dx, dy);

        this.host.notifyFillData();
    }

    private void moveClips(List<Clip> others, int dx, int dy)
    {
        Anchor anchor = this.findClosestAnchor(this.grabbedData);

        if (anchor != null)
        {
            Vector3i ref = this.grabbedData.get(anchor.clipIndex());
            int edgeTick = ref.x() + (anchor.isLeft() ? 0 : ref.z());
            int snapped = this.snap(edgeTick + dx);

            dx += snapped - (edgeTick + dx);
        }

        int[] adjusted = this.resolveCollisions(others, this.grabbedData, dx, dy);

        for (int i = 0; i < this.grabbedClips.size(); i++)
        {
            Vector3i v = this.grabbedData.get(i);

            this.setClipData(this.grabbedClips.get(i), v.x() + adjusted[0], v.y() + adjusted[1], v.z());
        }
    }

    private void dragLeftEdge(List<Clip> others, int dx, int dy)
    {
        Vector3i data = this.grabbedData.get(this.grabbedData.size() - 1);
        Clip clip = this.grabbedClips.get(this.grabbedClips.size() - 1);
        int tick = data.x();
        int duration = data.z();
        int newTick = tick + dx;
        int newDuration = duration - dx;
        int snapped = this.snap(newTick);
        int minLeft = others.stream()
            .filter((o) -> this.sameLayer(o, clip) && o.tick.get() + o.duration.get() <= tick)
            .mapToInt((o) -> o.tick.get() + o.duration.get())
            .max()
            .orElse(0);

        newDuration += newTick - snapped;
        newTick = Math.max(minLeft, snapped);

        if (newDuration < 1)
        {
            newDuration = 1;
            newTick = tick + duration - 1;
        }

        this.setClipData(clip, newTick, data.y(), newDuration);
    }

    private void dragRightEdge(List<Clip> others, int dx, int dy)
    {
        Vector3i data = this.grabbedData.get(this.grabbedData.size() - 1);
        Clip clip = this.grabbedClips.get(this.grabbedClips.size() - 1);
        int tick = data.x();
        int duration = data.z();
        int newDuration = duration + dx;
        int snapped = this.snap(tick + newDuration);
        int maxRight = others.stream()
            .filter((o) -> this.sameLayer(o, clip) && o.tick.get() >= tick + duration)
            .mapToInt((o) -> o.tick.get())
            .min()
            .orElse(Integer.MAX_VALUE);

        newDuration = snapped - tick;

        if (tick + newDuration >= maxRight)
        {
            newDuration = maxRight - tick;
        }

        if (newDuration < 1)
        {
            newDuration = 1;
        }

        this.setClipData(clip, tick, data.y(), newDuration);
    }

    private Anchor findClosestAnchor(List<Vector3i> data)
    {
        return IntStream.range(0, data.size())
            .boxed()
            .flatMap((i) ->
            {
                Vector3i v = data.get(i);
                int left = this.host.toGraphX(v.x());
                int right = this.host.toGraphX(v.x() + v.z());

                return Stream.of(new Anchor(i, true, left), new Anchor(i, false, right));
            })
            .min(Comparator.comparingInt((a) -> Math.abs(a.graphX() - this.initialX)))
            .orElse(null);
    }

    private int[] resolveCollisions(List<Clip> others, List<Vector3i> data, int dx, int dy)
    {
        int dir = 0;

        /* At no move the clips are where they already were: they may overlap (an older recording) and that is not a collision to solve, or the loop never ends */
        while ((dx != 0 || dy != 0) && this.collisionExists(others, data, dx, dy))
        {
            if (dir % 2 == 0 && dx != 0) dx -= Integer.signum(dx);
            if (dir % 2 == 1 && dy != 0) dy -= Integer.signum(dy);

            dir += 1;
        }

        return new int[]{dx, dy};
    }

    private boolean collisionExists(List<Clip> others, List<Vector3i> data, int dx, int dy)
    {
        for (int i = 0; i < data.size(); i++)
        {
            Vector3i v = data.get(i);

            int newTick = v.x() + dx;
            int newLayer = v.y() + dy;
            int newDuration = newTick + v.z();

            if (newTick < 0 || newLayer < 0)
            {
                return true;
            }

            for (Clip other : others)
            {
                if (other.layer.get() == newLayer && MathUtils.isInside(newTick, newDuration, other.tick.get(), other.tick.get() + other.duration.get()))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean sameLayer(Clip a, Clip b)
    {
        return a.layer.get().equals(b.layer.get());
    }

    private void setClipData(Clip clip, int newTick, int newLayer, int newDuration)
    {
        /* A drag changes the clip on every mouse move. Each notified change is an undo step, so
         * while dragging the values are set silently and the whole move is reported once, when
         * the mouse is released */
        if (clip.tick.get() != newTick && clip.duration.get() != newDuration)
        {
            clip.shiftLeft(newTick, this.canGrab);
        }

        if (this.canGrab)
        {
            clip.tick.setDirect(newTick);
            clip.duration.setDirect(newDuration);
            clip.layer.setDirect(newLayer);
        }
        else
        {
            clip.tick.set(newTick);
            clip.duration.set(newDuration);
            clip.layer.set(newLayer);
        }
    }

    private int getClipOffset(Clip clip)
    {
        ValueInt offset = this.getClipOffsetValue(clip);

        return offset == null ? 0 : offset.get();
    }

    private ValueInt getClipOffsetValue(Clip clip)
    {
        return clip instanceof AudioClip audio ? audio.offset : null;
    }

    /**
     * Reports a finished drag as a single undoable change. The clips are put back to where the drag
     * started and then moved to where it ended with the listeners told in between, so undo returns
     * to the start instead of replaying every row the clip travelled through.
     */
    private void submitGrabUndo()
    {
        if (!this.canGrab || this.grabbedClips.isEmpty())
        {
            return;
        }

        List<Clip> changed = new ArrayList<>();
        List<Vector3i> initialData = new ArrayList<>();
        List<Vector3i> finalData = new ArrayList<>();
        List<Integer> initialOffsets = new ArrayList<>();
        List<Integer> finalOffsets = new ArrayList<>();

        for (int i = 0; i < this.grabbedClips.size() && i < this.grabbedData.size(); i++)
        {
            Clip clip = this.grabbedClips.get(i);
            Vector3i initial = this.grabbedData.get(i);
            int initialOffset = i < this.grabbedOffsets.size() ? this.grabbedOffsets.get(i) : this.getClipOffset(clip);
            int currentOffset = this.getClipOffset(clip);

            if (initial.x() != clip.tick.get() || initial.y() != clip.layer.get() || initial.z() != clip.duration.get() || initialOffset != currentOffset)
            {
                changed.add(clip);
                initialData.add(initial);
                finalData.add(new Vector3i(clip.tick.get(), clip.layer.get(), clip.duration.get()));
                initialOffsets.add(initialOffset);
                finalOffsets.add(currentOffset);
            }
        }

        if (changed.isEmpty())
        {
            return;
        }

        for (int i = 0; i < changed.size(); i++)
        {
            this.applyDirect(changed.get(i), initialData.get(i), initialOffsets.get(i));
        }

        for (int i = 0; i < changed.size(); i++)
        {
            this.notifyChanges(changed.get(i), initialData.get(i), finalData.get(i), initialOffsets.get(i), finalOffsets.get(i), true);
        }

        for (int i = 0; i < changed.size(); i++)
        {
            this.applyDirect(changed.get(i), finalData.get(i), finalOffsets.get(i));
        }

        for (int i = 0; i < changed.size(); i++)
        {
            this.notifyChanges(changed.get(i), initialData.get(i), finalData.get(i), initialOffsets.get(i), finalOffsets.get(i), false);
        }
    }

    private void applyDirect(Clip clip, Vector3i data, int offset)
    {
        clip.tick.setDirect(data.x());
        clip.layer.setDirect(data.y());
        clip.duration.setDirect(data.z());

        ValueInt offsetValue = this.getClipOffsetValue(clip);

        if (offsetValue != null)
        {
            offsetValue.setDirect(offset);
        }
    }

    /** Tells the listeners of every value that really changed, before or after the final values are set. */
    private void notifyChanges(Clip clip, Vector3i initial, Vector3i end, int initialOffset, int finalOffset, boolean before)
    {
        if (initial.x() != end.x())
        {
            this.notifyValue(clip.tick, before);
        }

        if (initial.y() != end.y())
        {
            this.notifyValue(clip.layer, before);
        }

        if (initial.z() != end.z())
        {
            this.notifyValue(clip.duration, before);
        }

        ValueInt offsetValue = this.getClipOffsetValue(clip);

        if (offsetValue != null && initialOffset != finalOffset)
        {
            this.notifyValue(offsetValue, before);
        }
    }

    private void notifyValue(BaseValue value, boolean before)
    {
        if (before)
        {
            value.preNotify(IValueListener.FLAG_UNMERGEABLE);
        }
        else
        {
            value.postNotify(IValueListener.FLAG_UNMERGEABLE);
        }
    }

    private int snap(int tick)
    {
        if (Window.isAltPressed())
        {
            return tick;
        }

        int diff = 11;
        int closest = tick;

        for (int point : this.snappingPoints)
        {
            int pointX = this.host.toGraphX(point);
            int abs = Math.abs(this.host.toGraphX(tick) - pointX);

            if (abs <= 10 && abs < diff)
            {
                closest = point;
                diff = abs;
            }
        }

        return closest;
    }

    private record Anchor(int clipIndex, boolean isLeft, int graphX)
    {}
}
