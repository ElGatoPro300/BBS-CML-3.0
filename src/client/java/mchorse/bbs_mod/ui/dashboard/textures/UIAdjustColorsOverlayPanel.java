package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.function.BiConsumer;

/** Brightness and contrast of the pixels, each from -100 to 100 percent. */
public class UIAdjustColorsOverlayPanel extends UIOverlayPanel
{
    private final UITrackpad brightness;
    private final UITrackpad contrast;

    public UIAdjustColorsOverlayPanel(BiConsumer<Float, Float> callback)
    {
        super(UIKeys.TEXTURE_PAINTER_ADJUST_COLORS);
        this.resizable(260, 130);
        this.brightness = new UITrackpad((value) -> {});
        this.contrast = new UITrackpad((value) -> {});
        this.brightness.integer().limit(-100, 100, true).setValue(0);
        this.contrast.integer().limit(-100, 100, true).setValue(0);

        UIButton apply = new UIButton(UIKeys.GENERAL_OK, (button) ->
        {
            callback.accept((float) this.brightness.getValue() / 100F, (float) this.contrast.getValue() / 100F);
            this.close();
        });
        UIScrollView fields = UI.scrollView(6, 10, UI.labelRow(UIKeys.TEXTURE_PAINTER_BRIGHTNESS, this.brightness),
            UI.labelRow(UIKeys.TEXTURE_PAINTER_CONTRAST, this.contrast), apply.h(20));

        fields.full(this.content);
        this.content.add(fields);
    }
}
