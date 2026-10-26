package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.textures.TextureResizeRequest;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.Consumer;

/** Image scaling and canvas resizing are explicit independent modes. */
public class UIResizeTextureOverlayPanel extends UIOverlayPanel
{
    private final UITrackpad width;
    private final UITrackpad height;
    private final UIToggle scale;
    private final UIToggle center;
    private final UIToggle ratio;
    private boolean updating;
    private final double aspect;

    public UIResizeTextureOverlayPanel(int width, int height, Consumer<TextureResizeRequest> callback)
    {
        super(UIKeys.TEXTURES_RESIZE_TITLE);
        this.resizable(260, 160);
        this.aspect = width / (double) height;
        this.scale = new UIToggle(UIKeys.TEX_RESCALE, true, (button) -> {});
        this.center = new UIToggle(UIKeys.GIZMO_ANCHOR_CENTER, true, (button) -> {});
        this.ratio = new UIToggle(UIKeys.TEX_KEEP_RATIO, true, (button) -> {});
        this.width = new UITrackpad((value) -> this.adjust(true, value.doubleValue()));
        this.height = new UITrackpad((value) -> this.adjust(false, value.doubleValue()));
        this.width.integer().limit(1, 4096, true).setValue(width);
        this.height.integer().limit(1, 16384, true).setValue(height);
        UIButton apply = new UIButton(UIKeys.TEXTURES_RESIZE, (button) ->
        {
            callback.accept(new TextureResizeRequest((int) this.width.getValue(), (int) this.height.getValue(),
                this.scale.getValue(), this.center.getValue() ? 1 : 0, this.center.getValue() ? 1 : 0));
            this.close();
        });
        UIScrollView fields = UI.scrollView(6, 10, UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_WIDTH, this.width),
            UI.labelRow(UIKeys.SNOWSTORM_APPEARANCE_HEIGHT, this.height), this.scale.h(20), this.center.h(20), this.ratio.h(20), apply.h(20));
        fields.full(this.content);
        this.content.add(fields);
    }

    private void adjust(boolean width, double value)
    {
        if (this.updating || this.width == null || this.height == null || !this.ratio.getValue())
        {
            return;
        }
        this.updating = true;
        if (width)
        {
            this.height.setValue(Math.max(1, Math.round(value / this.aspect)));
        }
        else
        {
            this.width.setValue(Math.max(1, Math.round(value * this.aspect)));
        }
        this.updating = false;
    }
}
