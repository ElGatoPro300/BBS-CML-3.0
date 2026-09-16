package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.factory.IFactory;

import org.joml.Vector3i;

import java.util.List;

/**
 * Orchestrator surface used by {@link ClipTimelineActions}.
 */
public interface ClipTimelineHost
{
    UIContext getContext();

    IUIClipsDelegate getDelegate();

    Clips getClips();

    IFactory<Clip, ClipFactoryData> getFactory();

    int fromGraphX(int mouseX);

    int fromLayerY(int mouseY);

    List<Clip> getClipsFromSelection();

    boolean isSelecting();

    void clearSelection();

    void addSelected(Clip clip);

    void addSelectionIndex(int index);

    void pickClip(Clip clip);

    void pickLastSelectedClip();

    void setAddPreview(Vector3i preview);
}
