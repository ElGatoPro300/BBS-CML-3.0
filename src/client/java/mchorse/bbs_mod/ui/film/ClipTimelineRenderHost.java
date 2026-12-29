package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.film.clips.renderer.UIClipRenderers;
import mchorse.bbs_mod.ui.film.markers.FilmMarkerStrip;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import org.joml.Vector3i;

/**
 * Read-only surface for {@link ClipTimelineRenderer}.
 */
public interface ClipTimelineRenderHost
{
    Area getTimelineArea();

    Scroll getVerticalScroll();

    Scale getScale();

    Clips getClips();

    UIClipRenderers getClipRenderers();

    IUIClipsDelegate getDelegate();

    UIClips getClipsElement();

    int getLayerCount();

    int getLayerHeight();

    int toGraphX(int value);

    int toLayerY(int layer);

    boolean hasEmbeddedView();

    boolean hasSelected(int clipIndex);

    int getClipHandle(Clip clip, UIContext context, int h);

    int getGrabMode();

    Vector3i getAddPreview();

    boolean isBoxSelecting();

    int getBoxSelectLastX();

    int getBoxSelectLastY();

    int getLoopMin();

    int getLoopMax();

    FilmMarkerStrip getMarkers();

    Area fillClipArea(Clip clip, Area area, int h);
}
