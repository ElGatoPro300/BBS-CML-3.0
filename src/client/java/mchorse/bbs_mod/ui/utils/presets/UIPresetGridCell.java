package mchorse.bbs_mod.ui.utils.presets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.presets.KeyframePresetPlayer;
import mchorse.bbs_mod.utils.presets.PresetInspection;
import mchorse.bbs_mod.utils.presets.PresetInspection.Kind;
import mchorse.bbs_mod.utils.presets.PresetInspector;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One cell of the presets grid: a folder, or a preset with a small 3D preview, its name and flags for the tracks it carries. */
final class UIPresetGridCell extends UIElement
{
    private static final float LOOP_HOLD_TICKS = 7F;
    private static final float TICKS_PER_SECOND = 20F;
    private static final int INDICATOR_SIZE = 8;
    private static final int INDICATOR_SPACING = 3;

    private final Consumer<String> callback;
    private final Supplier<Form> contextForm;
    private final String scopeKey;
    private final BooleanSupplier showTrackers;
    private final KeyframePresetPlayer player = new KeyframePresetPlayer();
    private final PresetIndicator indicatorTransform = new PresetIndicator(Colors.GREEN, Colors.A100 + Colors.GREEN);
    private final PresetIndicator indicatorPose = new PresetIndicator(Colors.RED, Colors.A100 + Colors.RED);
    private final PresetIndicator indicatorPoseToLimbs = new PresetIndicator(Colors.RED, Colors.WHITE);

    private UIPreset3DPreview preview;
    private PresetInspection inspection;
    private String presetId = "";
    private String label = "";
    private boolean folder;
    private boolean selected;
    private int trackerMask;
    private float playhead;
    private long lastNanos;

    UIPresetGridCell(Consumer<String> callback, Supplier<Form> contextForm, String scopeKey, BooleanSupplier showTrackers)
    {
        this.callback = callback;
        this.contextForm = contextForm;
        this.scopeKey = scopeKey;
        this.showTrackers = showTrackers;

        this.indicatorTransform.tooltip(UIKeys.PRESETS_GRID_INDICATOR_TRANSFORM, Direction.TOP);
        this.indicatorPose.tooltip(UIKeys.PRESETS_GRID_INDICATOR_POSE, Direction.TOP);
        this.indicatorPoseToLimbs.tooltip(UIKeys.PRESETS_GRID_INDICATOR_POSE_TO_LIMBS, Direction.TOP);

        for (PresetIndicator indicator : new PresetIndicator[] {this.indicatorTransform, this.indicatorPose, this.indicatorPoseToLimbs})
        {
            indicator.relative(this);
            indicator.setVisible(false);
            this.add(indicator);
        }
    }

    String getPresetId()
    {
        return this.presetId;
    }

    void setSelected(boolean selected)
    {
        this.selected = selected;
    }

    void bindPreset(String presetId, String label, MapType data)
    {
        this.reset(presetId, label, false);

        if (data == null)
        {
            return;
        }

        this.trackerMask = PresetTrackerMask.of(data);
        this.inspection = PresetInspector.inspect(this.scopeKey, data);

        if (!this.inspection.supports3DPreview)
        {
            return;
        }

        UIPreset3DPreview preview = this.getPreview();

        if (this.isAnimated())
        {
            this.player.load(data);
            preview.showAnimated(this.contextForm.get());
            preview.applyFrame(this.player, 0F);
        }
        else
        {
            preview.showStaticPreset(this.inspection.kind, data);
        }

        preview.setVisible(true);
    }

    void bindFolder(String folderToken, String label)
    {
        this.reset(folderToken, label, true);
    }

    void unbind()
    {
        this.reset("", "", false);
    }

    private void reset(String presetId, String label, boolean folder)
    {
        this.presetId = presetId == null ? "" : presetId;
        this.label = label == null ? "" : label;
        this.folder = folder;
        this.trackerMask = 0;
        this.inspection = null;
        this.playhead = 0F;

        if (this.preview != null)
        {
            this.preview.clearPreview();
            this.preview.setVisible(false);
        }
    }

    private UIPreset3DPreview getPreview()
    {
        if (this.preview == null)
        {
            this.preview = new UIPreset3DPreview();
            this.preview.relative(this);
            this.add(this.preview);
        }

        return this.preview;
    }

    private boolean isAnimated()
    {
        return this.inspection != null && (this.inspection.kind == Kind.KEYFRAMES || this.inspection.kind == Kind.ANIMATION_STATE);
    }

    private int getPreviewSize()
    {
        return Math.max(1, Math.min(this.area.w - 8, this.area.h - 22));
    }

    @Override
    public void resize()
    {
        if (this.preview != null)
        {
            int size = this.getPreviewSize();

            this.preview.xy((this.area.w - size) / 2, 4).wh(size, size);
        }

        super.resize();
        this.syncIndicators();
    }

    /** The preview is for looking only: every click on the cell belongs to the cell, none reaches the viewport inside. */
    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        return null;
    }

    @Override
    protected IUIElement childrenMouseScrolled(UIContext context)
    {
        return null;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context) && !this.presetId.isEmpty())
        {
            this.callback.accept(this.presetId);

            return true;
        }

        return super.subMouseClicked(context);
    }

    /** Shows or hides the flags of the tracks, and puts them in the top right corner of the preview. */
    void syncIndicators()
    {
        boolean show = this.showTrackers.getAsBoolean();
        boolean limbs = (this.trackerMask & PresetTrackerMask.POSE_TO_LIMBS) != 0;

        this.indicatorTransform.setVisible(show && (this.trackerMask & PresetTrackerMask.TRANSFORM) != 0);
        this.indicatorPose.setVisible(show && !limbs && (this.trackerMask & PresetTrackerMask.POSE) != 0);
        this.indicatorPoseToLimbs.setVisible(show && limbs);

        int size = this.getPreviewSize();
        int x = (this.area.w - size) / 2 + size - INDICATOR_SIZE - 2;

        for (PresetIndicator indicator : new PresetIndicator[] {this.indicatorTransform, this.indicatorPose, this.indicatorPoseToLimbs})
        {
            if (indicator.isVisible())
            {
                indicator.xy(x, 6).wh(INDICATOR_SIZE, INDICATOR_SIZE);
                x -= INDICATOR_SIZE + INDICATOR_SPACING;
            }
        }
    }

    /** Animated presets play only under the cursor, on the others the first frame stays. */
    private void tickPreview(UIContext context)
    {
        long now = System.nanoTime();
        float delta = MathUtils.clamp((now - this.lastNanos) / 1_000_000_000F, 0F, 0.1F);

        this.lastNanos = now;

        if (this.preview == null || !this.isAnimated() || !this.inspection.supports3DPreview || this.inspection.durationTicks <= 0F)
        {
            return;
        }

        if (this.area.isInside(context))
        {
            this.playhead = (this.playhead + delta * TICKS_PER_SECOND) % (this.inspection.durationTicks + LOOP_HOLD_TICKS);
        }
        else if (this.playhead == 0F)
        {
            return;
        }
        else
        {
            this.playhead = 0F;
        }

        this.preview.applyFrame(this.player, Math.min(this.playhead, this.inspection.durationTicks));
    }

    @Override
    public void render(UIContext context)
    {
        int color = this.selected
            ? Colors.A50 + BBSSettings.primaryColor.get()
            : Colors.A50 + (this.folder ? Colors.DARKER_GRAY : Colors.DARKEST_GRAY);

        this.tickPreview(context);
        this.area.render(context.batcher, color);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.selected ? Colors.WHITE : Colors.A25);

        if (this.folder)
        {
            context.batcher.icon(Icons.FOLDER, Colors.WHITE, this.area.mx(), this.area.my() - 4, 0.5F, 0.5F);
        }
        else if (this.inspection != null && !this.inspection.supports3DPreview)
        {
            FontRenderer font = context.batcher.getFont();
            String kind = font.limitToWidth(UIPresetVisualizerPane.kindLabel(this.inspection.kind).get(), this.area.w - 6);

            context.batcher.text(kind, this.area.mx(font.getWidth(kind)), this.area.my() - font.getHeight(), Colors.LIGHTEST_GRAY);
        }

        super.render(context);

        if (!this.presetId.isEmpty())
        {
            FontRenderer font = context.batcher.getFont();
            String line = font.limitToWidth(this.label, this.area.w - 6);

            context.batcher.text(line, this.area.mx(font.getWidth(line)), this.area.ey() - font.getHeight() - 3, Colors.WHITE);
        }
    }

    private static class PresetIndicator extends UIElement
    {
        private final int fillColor;
        private final int borderColor;

        PresetIndicator(int rgbColor, int borderColor)
        {
            this.fillColor = Colors.A75 + rgbColor;
            this.borderColor = borderColor;
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, this.fillColor);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.borderColor);

            super.render(context);
        }
    }
}
