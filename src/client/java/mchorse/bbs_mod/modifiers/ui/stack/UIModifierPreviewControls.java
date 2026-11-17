package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Play/pause, restart, scrub bar and window length on the first row; real tick on
 * the second row. Labels are as wide as their translated text, so the trackpads
 * give up space instead of truncating the label. Drives a session-only
 * {@link ModifierPreviewClock}.
 */
public class UIModifierPreviewControls extends UIElement
{
    private static final int BUTTON_SIZE = 20;
    private static final int GAP = 2;
    private static final int TIMELINE_X = (BUTTON_SIZE + GAP) * 2;
    private static final int WINDOW_WIDTH = 56;
    /* UILabel keeps 4 px and truncates unless its box is strictly wider than the text */
    private static final int LABEL_PADDING = 5;
    private static final int SECOND_ROW_Y = BUTTON_SIZE + GAP;

    public final UIIcon playPause;
    public final UIIcon restart;
    public final UIModifierPreviewTimeline timeline;
    public final UILabel limitLabel;
    public final UITrackpad windowTrackpad;
    public final UILabel tickLabel;
    public final UITrackpad tickTrackpad;

    private ModifierPreviewClock clock;
    private int limitLabelWidth;
    private int tickLabelWidth;

    public UIModifierPreviewControls()
    {
        this.playPause = new UIIcon(() -> this.clock != null && this.clock.isPlaying() ? Icons.PAUSE : Icons.PLAY, (b) -> this.clock.toggle());
        this.playPause.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE, Direction.LEFT);

        this.restart = new UIIcon(Icons.REFRESH, (b) -> this.clock.restart());
        this.restart.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_RESTART, Direction.LEFT);

        this.timeline = new UIModifierPreviewTimeline();

        this.limitLabel = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_WINDOW_LABEL).labelAnchor(1F, 0.5F);
        this.windowTrackpad = new UITrackpad((value) -> this.clock.setWindow(value.floatValue()));
        this.windowTrackpad.limit(1D).integer();
        this.windowTrackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_WINDOW, Direction.LEFT);

        this.tickLabel = UI.label(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_TICK_LABEL).labelAnchor(1F, 0.5F);
        this.tickTrackpad = new UITrackpad((value) -> this.clock.setTime(value.floatValue()));
        this.tickTrackpad.limit(0D).integer();

        this.playPause.relative(this).xy(0, 0).w(BUTTON_SIZE).h(BUTTON_SIZE);
        this.restart.relative(this).xy(BUTTON_SIZE + GAP, 0).w(BUTTON_SIZE).h(BUTTON_SIZE);
        this.windowTrackpad.relative(this).x(1F, -WINDOW_WIDTH).y(0).w(WINDOW_WIDTH).h(BUTTON_SIZE);

        this.h(SECOND_ROW_Y + BUTTON_SIZE);
        this.add(this.playPause, this.restart, this.timeline, this.limitLabel, this.windowTrackpad, this.tickLabel, this.tickTrackpad);
    }

    public void setClock(ModifierPreviewClock clock)
    {
        this.clock = clock;
        this.timeline.setClock(clock);

        if (clock != null)
        {
            this.tickTrackpad.setValue(clock.getTime());
            this.windowTrackpad.setValue(clock.getWindow());
        }
    }

    public boolean hasClock()
    {
        return this.clock != null;
    }

    @Override
    public void render(UIContext context)
    {
        this.syncLabelWidths(context.batcher.getFont());

        if (this.clock != null)
        {
            this.syncTrackpad(this.tickTrackpad, this.clock.getTime());
            this.syncTrackpad(this.windowTrackpad, this.clock.getWindow());
        }

        super.render(context);
    }

    /** Relays the row only when a translated label changes width (first frame, language switch). */
    private void syncLabelWidths(FontRenderer font)
    {
        int limit = font.getWidth(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_WINDOW_LABEL.get()) + LABEL_PADDING;
        int tick = font.getWidth(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_TICK_LABEL.get()) + LABEL_PADDING;

        if (limit != this.limitLabelWidth || tick != this.tickLabelWidth)
        {
            this.limitLabelWidth = limit;
            this.tickLabelWidth = tick;
            this.layoutRows();
        }
    }

    private void layoutRows()
    {
        this.timeline.relative(this).xy(TIMELINE_X, 0).w(1F, -(TIMELINE_X + this.limitLabelWidth + WINDOW_WIDTH + GAP)).h(BUTTON_SIZE);
        this.limitLabel.relative(this).x(1F, -(this.limitLabelWidth + GAP + WINDOW_WIDTH)).y(0).w(this.limitLabelWidth).h(BUTTON_SIZE);
        this.tickLabel.relative(this).xy(0, SECOND_ROW_Y).w(this.tickLabelWidth).h(BUTTON_SIZE);
        this.tickTrackpad.relative(this).xy(this.tickLabelWidth + GAP, SECOND_ROW_Y).w(1F, -(this.tickLabelWidth + GAP)).h(BUTTON_SIZE);

        /* Only the children whose size depends on the labels are laid out again. Resizing this element, or the panel that holds it,
         * would place it a second time in the column of its container: one slot lower, which leaves an empty gap above it */
        this.timeline.resize();
        this.limitLabel.resize();
        this.tickLabel.resize();
        this.tickTrackpad.resize();
    }

    /** Rewrites the field only when the displayed tick changes, and never while the user types. */
    private void syncTrackpad(UITrackpad trackpad, float value)
    {
        if (!trackpad.isFocused() && (int) trackpad.getValue() != (int) value)
        {
            trackpad.setValue(value);
        }
    }
}
