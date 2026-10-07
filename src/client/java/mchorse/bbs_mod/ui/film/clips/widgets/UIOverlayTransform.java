package mchorse.bbs_mod.ui.film.clips.widgets;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;

/** Common screen layout editor for image, video and HUD clips. No clip data is converted. */
public final class UIOverlayTransform extends UISection
{
    public final UISection position;
    public final UISection size;
    public final UISection rotation;
    public final UISection anchor;
    public final UISection window;

    public UIOverlayTransform(UITrackpad x, UITrackpad y, UITrackpad width, UITrackpad height,
        UITrackpad rotationX, UITrackpad rotationY, UITrackpad rotationZ,
        UITrackpad anchorX, UITrackpad anchorY, UITrackpad windowX, UITrackpad windowY,
        UIElement uniformSize, UIElement nativeSize)
    {
        super(UIKeys.KEYFRAMES_TRACK_GROUP_TRANSFORMS);

        this.position = new UISection(UIKeys.CAMERA_PANELS_IMAGE_OFFSET, new UITransformRow(x, y));
        UIElement proportions = uniformSize instanceof UIIcon
            ? UI.row(UI.label(UIKeys.CAMERA_PANELS_IMAGE_UNIFORM_SIZE).tooltip(UIKeys.CAMERA_PANELS_IMAGE_UNIFORM_SIZE),
                uniformSize.w(UIConstants.ICON_SIZE)) : uniformSize;
        this.size = new UISection(UIKeys.CAMERA_PANELS_IMAGE_SIZE, new UITransformRow(width, height), proportions, nativeSize);
        this.rotation = new UISection(UIKeys.CAMERA_PANELS_IMAGE_ROTATION,
            new UITransformRow(rotationX.degrees(), rotationY.degrees(), rotationZ.degrees()));
        this.anchor = new UISection(UIKeys.CAMERA_PANELS_IMAGE_ANCHOR, new UITransformRow(anchorX, anchorY));
        this.window = new UISection(UIKeys.CAMERA_PANELS_IMAGE_WINDOW, new UITransformRow(windowX, windowY));
        this.addFields(this.position, this.size, this.rotation, this.anchor, this.window);
    }
}
