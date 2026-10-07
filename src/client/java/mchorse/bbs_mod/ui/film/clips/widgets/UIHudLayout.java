package mchorse.bbs_mod.ui.film.clips.widgets;

import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.camera.clips.hud.HudOverlayClip;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.LinkedHashMap;
import java.util.Map;

/** Shared HUD transform fields; callbacks retain the existing overlay binding contract. */
public final class UIHudLayout
{
    public final Map<KeyframeChannel<Double>, UITrackpad> fields = new LinkedHashMap<>();
    public final UIOverlayTransform transform;
    public final UISection opacity;
    public final UIToggle animate;
    private final UIToggle proportions;
    private final HudOverlayClip clip;
    private final IUIClipsDelegate editor;
    private final Runnable refresh;

    public UIHudLayout(HudOverlayClip clip, IUIClipsDelegate editor, Runnable refresh)
    {
        this.clip = clip;
        this.editor = editor;
        this.refresh = refresh;
        HudLayout layout = clip.getHudLayout();
        this.animate = new UIToggle(UIKeys.HOTBAR.get("animate_layout"), button ->
        {
            OverlayPropertyBinding.animate(this.editor, layout.useKeyframes, button.getValue());
            this.refresh.run();
        });
        this.proportions = new UIToggle(UIKeys.CAMERA_PANELS_IMAGE_UNIFORM_SIZE, button ->
        {
            this.editor.editMultiple(layout.uniformSize, value -> value.set(button.getValue()));
            this.refresh.run();
        });
        for (KeyframeChannel<Double> channel : layout.channels())
        {
            UITrackpad field = new UITrackpad(value -> this.write(channel, channel == layout.opacity ? value / 100D : value));
            if (channel == layout.opacity)
            {
                field.limit(0D, 100D);
            }
            if (channel == layout.width || channel == layout.height)
            {
                field.limit(0.01D, 10000D);
            }
            field.tooltip(UIKeys.HOTBAR.get(channel.getId() + "_tooltip"));
            this.fields.put(channel, field);
        }
        this.transform = new UIOverlayTransform(this.fields.get(layout.x), this.fields.get(layout.y),
            this.fields.get(layout.width), this.fields.get(layout.height), this.fields.get(layout.rotationX),
            this.fields.get(layout.rotationY), this.fields.get(layout.rotation), this.fields.get(layout.anchorX),
            this.fields.get(layout.anchorY), this.fields.get(layout.windowX), this.fields.get(layout.windowY),
            this.proportions, new UIButton(UIKeys.HOTBAR.get("native_size"), button -> this.nativeSize()));
        this.opacity = new UISection(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, this.fields.get(layout.opacity));
    }

    public void fill()
    {
        HudLayout layout = this.clip.getHudLayout();
        float tick = this.editor.getCursor() - this.clip.tick.get();
        this.fields.forEach((channel, field) -> field.setValue(this.clip.layoutValue(channel, tick) * (channel == layout.opacity ? 100D : 1D)));
        this.animate.setValue(layout.useKeyframes.get());
        this.proportions.setValue(layout.uniformSize.get());
    }

    private void write(KeyframeChannel<Double> channel, double value)
    {
        HudLayout layout = this.clip.getHudLayout();
        float tick = this.editor.getCursor() - this.clip.tick.get();
        double previous = this.clip.layoutValue(channel, tick);
        this.bind(channel, value);
        if (layout.uniformSize.get() && previous > 0D && (channel == layout.width || channel == layout.height))
        {
            KeyframeChannel<Double> other = channel == layout.width ? layout.height : layout.width;
            this.bind(other, this.clip.layoutValue(other, tick) * value / previous);
        }
        this.refresh.run();
    }

    private void bind(KeyframeChannel<Double> channel, double value)
    {
        OverlayPropertyBinding.writeDouble(this.editor, channel, (ValueDouble) this.clip.getUniform().get(channel.getId()), value);
    }

    private void nativeSize()
    {
        HudLayout layout = this.clip.getHudLayout();
        this.bind(layout.width, this.clip.nativeWidth() * 100D / Math.max(1, UISubtitleRenderer.getCanvasWidth()));
        this.bind(layout.height, this.clip.nativeHeight() * 100D / Math.max(1, UISubtitleRenderer.getCanvasHeight()));
        this.editor.markLastUndoNoMerging();
        this.refresh.run();
    }
}
