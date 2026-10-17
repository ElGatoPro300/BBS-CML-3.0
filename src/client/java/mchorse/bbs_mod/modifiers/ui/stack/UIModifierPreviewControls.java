package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.modifiers.runtime.ModifierPreviewClock;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Play/pause, restart, real tick and window length of the form editor modifier
 * preview. Drives a session-only {@link ModifierPreviewClock}.
 */
public class UIModifierPreviewControls extends UIElement
{
    private static final int BUTTON_SIZE = 20;
    private static final int GAP = 2;
    private static final int WINDOW_WIDTH = 56;
    private static final int TICK_X = (BUTTON_SIZE + GAP) * 2;

    public final UIIcon playPause;
    public final UIIcon restart;
    public final UITrackpad tickTrackpad;
    public final UITrackpad windowTrackpad;

    private ModifierPreviewClock clock;

    public UIModifierPreviewControls()
    {
        this.playPause = new UIIcon(() -> this.clock != null && this.clock.isPlaying() ? Icons.PAUSE : Icons.PLAY, (b) -> this.clock.toggle());
        this.playPause.tooltip(UIKeys.CAMERA_EDITOR_KEYS_EDITOR_PLAUSE, Direction.LEFT);

        this.restart = new UIIcon(Icons.REFRESH, (b) -> this.clock.restart());
        this.restart.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_RESTART, Direction.LEFT);

        this.tickTrackpad = new UITrackpad((value) -> this.clock.setTime(value.floatValue()));
        this.tickTrackpad.limit(0D).integer();
        this.tickTrackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_TICK, Direction.LEFT);

        this.windowTrackpad = new UITrackpad((value) -> this.clock.setWindow(value.floatValue()));
        this.windowTrackpad.limit(1D).integer();
        this.windowTrackpad.tooltip(UIKeys.FORMS_EDITORS_MODIFIERS_PREVIEW_WINDOW, Direction.LEFT);

        this.playPause.relative(this).xy(0, 0).w(BUTTON_SIZE).h(BUTTON_SIZE);
        this.restart.relative(this).xy(BUTTON_SIZE + GAP, 0).w(BUTTON_SIZE).h(BUTTON_SIZE);
        this.tickTrackpad.relative(this).xy(TICK_X, 0).w(1F, -(TICK_X + WINDOW_WIDTH + GAP)).h(BUTTON_SIZE);
        this.windowTrackpad.relative(this).x(1F, -WINDOW_WIDTH).y(0).w(WINDOW_WIDTH).h(BUTTON_SIZE);

        this.h(BUTTON_SIZE);
        this.add(this.playPause, this.restart, this.tickTrackpad, this.windowTrackpad);
    }

    public void setClock(ModifierPreviewClock clock)
    {
        this.clock = clock;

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
        if (this.clock != null)
        {
            this.syncTrackpad(this.tickTrackpad, this.clock.getTime());
            this.syncTrackpad(this.windowTrackpad, this.clock.getWindow());
        }

        super.render(context);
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
