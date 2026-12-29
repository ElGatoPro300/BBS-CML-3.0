package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.ui.film.clips.renderer.UIClipRenderers;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerStrip;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;

import org.joml.Vector3i;

import java.util.List;

/**
 * Unified host adapter implementing {@link ClipTimelineHost}, {@link ClipTimelineDragHost},
 * and {@link ClipTimelineRenderHost} for {@link UIClips}.
 */
final class ClipTimelineHostBridge implements ClipTimelineHost, ClipTimelineDragHost, ClipTimelineRenderHost
{
    private final UIClips clips;

    ClipTimelineHostBridge(UIClips clips)
    {
        this.clips = clips;
    }

    @Override
    public UIContext getContext()
    {
        return this.clips.getContext();
    }

    @Override
    public IUIClipsDelegate getDelegate()
    {
        return this.clips.delegate;
    }

    @Override
    public Clips getClips()
    {
        return this.clips.clips;
    }

    @Override
    public IFactory<Clip, ClipFactoryData> getFactory()
    {
        return this.clips.factory;
    }

    @Override
    public int fromGraphX(int mouseX)
    {
        return this.clips.fromGraphX(mouseX);
    }

    @Override
    public int toGraphX(int value)
    {
        return this.clips.toGraphX(value);
    }

    @Override
    public int fromLayerY(int mouseY)
    {
        return this.clips.fromLayerY(mouseY);
    }

    @Override
    public int toLayerY(int layer)
    {
        return this.clips.toLayerY(layer);
    }

    @Override
    public List<Clip> getClipsFromSelection()
    {
        return this.clips.getClipsFromSelection();
    }

    @Override
    public boolean isSelecting()
    {
        return this.clips.isSelecting();
    }

    @Override
    public void clearSelection()
    {
        this.clips.clearSelection();
    }

    @Override
    public void addSelected(Clip clip)
    {
        this.clips.addSelected(clip);
    }

    @Override
    public void addSelectionIndex(int index)
    {
        this.clips.selection.add(index);
    }

    @Override
    public void pickClip(Clip clip)
    {
        this.clips.pickClip(clip);
    }

    @Override
    public void pickLastSelectedClip()
    {
        this.clips.pickLastSelectedClip();
    }

    @Override
    public void setAddPreview(Vector3i preview)
    {
        this.clips.addPreview = preview;
    }

    @Override
    public Scale getScale()
    {
        return this.clips.scale;
    }

    @Override
    public int getLayerHeight()
    {
        return this.clips.getLayerHeight();
    }

    @Override
    public void notifyFillData()
    {
        this.clips.delegate.fillData();
    }

    @Override
    public int getClipHandle(Clip clip, UIContext context, int h)
    {
        return this.clips.getClipHandle(clip, context, h);
    }

    @Override
    public Area getTimelineArea()
    {
        return this.clips.area;
    }

    @Override
    public Scroll getVerticalScroll()
    {
        return this.clips.vertical;
    }

    @Override
    public UIClipRenderers getClipRenderers()
    {
        return this.clips.renderers;
    }

    @Override
    public UIClips getClipsElement()
    {
        return this.clips;
    }

    @Override
    public int getLayerCount()
    {
        return this.clips.layers;
    }

    @Override
    public boolean hasEmbeddedView()
    {
        return this.clips.hasEmbeddedView();
    }

    @Override
    public boolean hasSelected(int clipIndex)
    {
        return this.clips.hasSelected(clipIndex);
    }

    @Override
    public int getGrabMode()
    {
        return this.clips.drag.getGrabMode();
    }

    @Override
    public Vector3i getAddPreview()
    {
        return this.clips.addPreview;
    }

    @Override
    public boolean isBoxSelecting()
    {
        return this.clips.selecting;
    }

    @Override
    public int getBoxSelectLastX()
    {
        return this.clips.lastX;
    }

    @Override
    public int getBoxSelectLastY()
    {
        return this.clips.lastY;
    }

    @Override
    public int getLoopMin()
    {
        return this.clips.loopMin;
    }

    @Override
    public int getLoopMax()
    {
        return this.clips.loopMax;
    }

    @Override
    public FilmMarkerStrip getMarkers()
    {
        return this.clips.markers;
    }

    @Override
    public Area fillClipArea(Clip clip, Area area, int h)
    {
        return this.clips.getClipArea(clip, area, h);
    }
}
