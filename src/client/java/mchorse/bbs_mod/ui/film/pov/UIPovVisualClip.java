package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovVisualClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** Native visual clips share metrics, undo, source-local editing and HUD layout sheets. */
public abstract class UIPovVisualClip<T extends PovVisualClip> extends UIClip<T>
{
    protected UIKeyframeEditor keyframes;

    protected UIPovVisualClip(T clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    protected final void sheet(KeyframeChannel<?> channel, IKey label)
    {
        this.sheet(channel.getId(), channel, label);
    }

    protected final void sheet(String id, KeyframeChannel<?> channel, IKey label)
    {
        this.keyframes.view.addSheet(new UIKeyframeSheet(id, label, 0x55CCFF, false, channel, null));
    }

    @Override
    protected void registerUI()
    {
        this.resetKeyframes();
    }

    protected final void resetKeyframes()
    {
        this.keyframes = new UIKeyframeEditor(consumer -> new UIPovVisualKeyframes(this.clip, this.editor, consumer));
        this.keyframes.setUndoId("pov_visual_keyframes");
        this.keyframes.view.duration(() -> Math.max(1, this.clip.duration.get() + this.clip.sourceOffset.get()));
        this.contentSheets();
        for (KeyframeChannel<Double> channel : this.clip.layout.channels())
        {
            this.keyframes.view.addSheet(new UIKeyframeSheet("layout/" + channel.getId(), UIKeys.HOTBAR.get(channel.getId()), 0x55CCAA, false, channel, null));
        }
        this.keyframes.view.organizeTracks();
    }

    protected abstract void contentSheets();

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES,
            new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, button -> this.editor.embedView(this.keyframes))));
    }
}
