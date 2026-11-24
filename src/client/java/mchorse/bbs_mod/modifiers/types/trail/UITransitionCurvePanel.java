package mchorse.bbs_mod.modifiers.types.trail;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.trail.TrailTransitionCurve;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Overlay that edits the keyframed curve of a Trail transition: x is the
 * progress in percent (0 to 100), y the opacity factor. Same editor the clips
 * use for their keyframed envelopes, on a single channel.
 */
public class UITransitionCurvePanel extends UIOverlayPanel
{
    public final UIKeyframeEditor editor;

    public UITransitionCurvePanel(IKey title, KeyframeChannel<Double> channel)
    {
        super(title);

        this.editor = new UIKeyframeEditor((consumer) -> new UIKeyframes(consumer));
        this.editor.view.single().duration(() -> (int) TrailTransitionCurve.CHANNEL_WIDTH);
        this.editor.full(this.content);
        this.content.add(this.editor);
        this.editor.setChannel(channel, Colors.ACTIVE);
    }

    /** Fits the view to the curve; call once the panel has been laid out. */
    public void fit()
    {
        this.editor.view.resetView();
    }
}
