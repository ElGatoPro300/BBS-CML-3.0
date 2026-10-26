package mchorse.bbs_mod.ui.dashboard.textures;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.textures.TextureFrameExporter;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.utils.resources.Pixels;

import java.io.IOException;

public class UITextureExtractOverlayPanel extends UIOverlayPanel
{
    public UITrackpad frames;
    public UITrackpad frameWidth;
    public UITrackpad frameHeight;
    public UITrackpad frameStepX;
    public UITrackpad frameStepY;
    public UIButton extract;

    public UITextureExtractOverlayPanel(Link link, Pixels pixels)
    {
        super(UIKeys.TEXTURES_EXTRACT_FRAMES_TITLE);

        this.resizable(260, 180);

        this.title.tooltip(UIKeys.TEXTURES_EXTRACT_FRAMES_TOOLTIP);

        this.frames = new UITrackpad(null);
        this.frames.limit(1, 4096).integer().setValue(1);
        this.frameWidth = new UITrackpad(null);
        this.frameWidth.limit(1, pixels.width).integer().setValue(pixels.width);
        this.frameHeight = new UITrackpad(null);
        this.frameHeight.limit(1, pixels.height).integer().setValue(pixels.height);
        this.frameStepX = new UITrackpad(null);
        this.frameStepX.limit(0).integer();
        this.frameStepY = new UITrackpad(null);
        this.frameStepY.limit(0).integer();
        this.extract = new UIButton(UIKeys.TEXTURES_EXTRACT_FRAMES_EXTRACT, (b) ->
        {
            try
            {
                TextureFrameExporter.export(
                    link, pixels,
                    (int) this.frames.getValue(),
                    (int) this.frameWidth.getValue(), (int) this.frameHeight.getValue(),
                    (int) this.frameStepX.getValue(), (int) this.frameStepY.getValue()
                );

                this.close();
            }
            catch (IOException e)
            {
                this.getContext().notifyError(UIKeys.TEXTURES_EXPORT_OVERLAY_ERROR.format(link.toString()));
            }
        });

        UIScrollView fields = UI.scrollView(UIConstants.MARGIN, UIConstants.SCROLL_PADDING,
            UI.label(UIKeys.TEXTURES_EXTRACT_FRAMES_FRAMES), this.frames,
            UI.label(UIKeys.TEXTURES_EXTRACT_FRAMES_RESOLUTION).marginTop(UIConstants.SECTION_GAP), this.frameWidth, this.frameHeight,
            UI.label(UIKeys.TEXTURES_EXTRACT_FRAMES_STEP).marginTop(UIConstants.SECTION_GAP), this.frameStepX, this.frameStepY,
            this.extract.marginTop(UIConstants.SECTION_GAP));
        fields.full(this.content);
        this.content.add(fields);
    }
}
