package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.List;

/**
 * Host surface used by {@link ClipTimelineDragController} for timeline clip grab/drag.
 */
public interface ClipTimelineDragHost
{
    IUIClipsDelegate getDelegate();

    Clips getClips();

    Scale getScale();

    int fromGraphX(int mouseX);

    int toGraphX(int value);

    int fromLayerY(int mouseY);

    int getLayerHeight();

    List<Clip> getClipsFromSelection();

    void notifyFillData();

    int getClipHandle(Clip clip, UIContext context, int h);
}
