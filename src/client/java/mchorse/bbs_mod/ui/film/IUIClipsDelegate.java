package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.function.Consumer;

public interface IUIClipsDelegate extends ICursor
{
    public Film getFilm();

    public Camera getCamera();

    public Clip getClip();

    public default String getClipDisplayName(Clip clip)
    {
        return clip != null ? clip.title.get() : "";
    }

    public void pickClip(Clip clip);

    public void setFlight(boolean flight);

    public boolean isFlying();

    public boolean isRunning();

    public void togglePlayback();

    public boolean canUseKeybinds();

    public void fillData();

    public void embedView(UIElement element);

    /* Undo/redo */

    /**
     * The area where the properties of what is picked are shown (the side panel or the Inspector tab, as the layout of the film editor has it),
     * or null when the editor has none: the panel of a keyframe picked in an embedded view goes there, over the panel of the clip.
     */
    public default UIElement getInspectorTarget()
    {
        return null;
    }

    /** The room that area keeps at its top. */
    public default int getInspectorTopOffset()
    {
        return 0;
    }

    /** Shows or hides the panel of the clip in that area: it is hidden while the panel of a picked keyframe takes its place, so the two do not draw or take clicks together. */
    public default void setInspectorBaseVisible(boolean visible)
    {}

    /** Brings the Inspector tab to the front when the area is a tab. */
    public default void focusInspector()
    {}

    public void markLastUndoNoMerging();

    public void editMultiple(ValueInt property, int value);

    public <T extends BaseValue> void editMultiple(T property, Consumer<T> consumer);
}
