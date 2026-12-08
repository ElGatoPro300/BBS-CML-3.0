package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.ColorChannelMath;
import mchorse.bbs_mod.utils.colors.ColorPickerMode;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

/**
 * Mode switcher (RGB / HSV / HEX) and numeric channel trackpads (R/G/B/A or H/S/V/A)
 * owned by {@link UIColorPicker}.
 */
public final class UIColorChannelBar
{
    public static final int MODE_BAR_HEIGHT = 20;
    public static final int LABEL_ROW_HEIGHT = 12;
    public static final int INPUT_HEIGHT = 20;
    public static final int CHANNEL_BLOCK_HEIGHT = LABEL_ROW_HEIGHT + 2 + INPUT_HEIGHT;

    public final UITabStrip modeStrip;
    public final UIElement channelBlock;

    private final UIElement labelRow;
    private final UIElement valueRow;
    private final UILabel labelA;
    private final UILabel labelB;
    private final UILabel labelC;
    private final UILabel labelAlpha;
    private final UITrackpad fieldA;
    private final UITrackpad fieldB;
    private final UITrackpad fieldC;
    private final UITrackpad fieldAlpha;
    private final Color previewRgb = new Color();
    private final Color previewHsv = new Color();
    private final Color tempHue = new Color();
    private final Consumer<ColorPickerMode> onModeChanged;
    private final BiConsumer<Integer, Float> onChannelChanged;
    private final Consumer<Float> onAlphaChanged;

    private ColorPickerMode mode = ColorPickerMode.RGB;
    private boolean syncing;

    public UIColorChannelBar(
        Consumer<ColorPickerMode> onModeChanged,
        BiConsumer<Integer, Float> onChannelChanged,
        Consumer<Float> onAlphaChanged
    )
    {
        this.onModeChanged = onModeChanged;
        this.onChannelChanged = onChannelChanged;
        this.onAlphaChanged = onAlphaChanged;

        this.modeStrip = this.buildModeStrip();

        this.labelA = UI.label(IKey.constant("R"), LABEL_ROW_HEIGHT).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.labelB = UI.label(IKey.constant("G"), LABEL_ROW_HEIGHT).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.labelC = UI.label(IKey.constant("B"), LABEL_ROW_HEIGHT).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.labelAlpha = UI.label(IKey.constant("A"), LABEL_ROW_HEIGHT).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);

        this.fieldA = this.createTrackpad(0, (v) -> this.notifyChannel(0, v.floatValue()));
        this.fieldB = this.createTrackpad(1, (v) -> this.notifyChannel(1, v.floatValue()));
        this.fieldC = this.createTrackpad(2, (v) -> this.notifyChannel(2, v.floatValue()));
        this.fieldAlpha = this.createTrackpad(3, (v) -> this.notifyAlpha(v.floatValue()));

        this.labelRow = UI.row(4, 0, LABEL_ROW_HEIGHT, this.labelA, this.labelB, this.labelC);
        this.valueRow = UI.row(4, 0, INPUT_HEIGHT, this.fieldA, this.fieldB, this.fieldC);
        this.channelBlock = UI.column(2, 0, CHANNEL_BLOCK_HEIGHT, this.labelRow, this.valueRow);
    }

    public ColorPickerMode getMode()
    {
        return this.mode;
    }

    public int getControlsHeight()
    {
        return this.mode == ColorPickerMode.HEX ? INPUT_HEIGHT : CHANNEL_BLOCK_HEIGHT;
    }

    public void enableAlpha()
    {
        if (!this.labelAlpha.hasParent())
        {
            this.labelRow.add(this.labelAlpha);
            this.valueRow.add(this.fieldAlpha);
        }

        this.configureLimits();
    }

    public void setVisible(boolean visible, boolean hexMode)
    {
        this.modeStrip.setVisible(visible);
        this.channelBlock.setVisible(visible && !hexMode);
    }

    public void setMode(ColorPickerMode targetMode)
    {
        this.mode = targetMode == null ? ColorPickerMode.RGB : targetMode;
        this.configureLimits();
    }

    public void sync(Color rgb, Color hsv)
    {
        this.previewRgb.copy(rgb);
        this.previewHsv.copy(hsv);
        this.syncing = true;

        int[] values = ColorChannelMath.readChannels(rgb, hsv, this.mode);

        this.fieldA.setValue(values[0]);
        this.fieldB.setValue(values[1]);
        this.fieldC.setValue(values[2]);
        this.fieldAlpha.setValue(values[3]);
        this.syncing = false;
    }

    public void layout(int x, int modeY, int controlsY, int width)
    {
        this.modeStrip.set(x, modeY, width, MODE_BAR_HEIGHT);
        this.channelBlock.set(x, controlsY, width, CHANNEL_BLOCK_HEIGHT);
    }

    public void resize()
    {
        this.modeStrip.resize();
        this.channelBlock.resize();
    }

    private UITrackpad createTrackpad(int channel, Consumer<Double> onChange)
    {
        ChannelTrackpad pad = new ChannelTrackpad(onChange, () -> this.getChannelAccent(channel));

        pad.integer().limit(0D, 255D).increment(1D).h(INPUT_HEIGHT);

        return pad;
    }

    private int getChannelAccent(int channel)
    {
        if (this.mode == ColorPickerMode.HSV)
        {
            if (channel == 0)
            {
                return Colors.HSVtoRGB(this.tempHue, this.previewHsv.r, 1F, 1F).getARGBColor();
            }

            if (channel == 1)
            {
                return Colors.A100 | this.previewRgb.getRGBColor();
            }

            return channel == 2 ? 0xffe4ebf5 : 0xffb8c7d9;
        }

        if (channel == 0)
        {
            return 0xffff5a5a;
        }

        if (channel == 1)
        {
            return 0xff52dc78;
        }

        return channel == 2 ? 0xff5a9cff : 0xffb8c7d9;
    }

    private UITabStrip buildModeStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.mode.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createModeButton(ColorPickerMode.RGB, UIKeys.COLOR_MODE_RGB));
        strip.addTab(this.createModeButton(ColorPickerMode.HSV, UIKeys.COLOR_MODE_HSV));
        strip.addTab(this.createModeButton(ColorPickerMode.HEX, UIKeys.COLOR_MODE_HEX));

        return strip;
    }

    private UIButton createModeButton(ColorPickerMode targetMode, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.onModeChanged.accept(targetMode))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIColorChannelBar.this.mode == targetMode;
                int textColor = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                if (selected || this.hover)
                {
                    this.area.render(context.batcher, selected
                        ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                        : Colors.A12);
                }

                context.batcher.box(this.area.ex() - 1, this.area.y + 3, this.area.ex(), this.area.ey() - 3, Colors.A12);

                String text = this.label.get();
                int textW = context.batcher.getFont().getWidth(text);
                int textY = this.area.my() - context.batcher.getFont().getHeight() / 2;

                context.batcher.textShadow(text, this.area.mx() - textW / 2, textY, textColor);
            }
        };

        button.wh(0, MODE_BAR_HEIGHT);

        return button;
    }

    private void configureLimits()
    {
        boolean hsvMode = this.mode == ColorPickerMode.HSV;

        this.labelA.label = IKey.constant(hsvMode ? "H" : "R");
        this.labelB.label = IKey.constant(hsvMode ? "S" : "G");
        this.labelC.label = IKey.constant(hsvMode ? "V" : "B");

        this.fieldA.limit(0D, ColorChannelMath.getChannelMax(this.mode, 0), true);
        this.fieldB.limit(0D, ColorChannelMath.getChannelMax(this.mode, 1), true);
        this.fieldC.limit(0D, ColorChannelMath.getChannelMax(this.mode, 2), true);
        this.fieldAlpha.limit(0D, ColorChannelMath.getChannelMax(this.mode, 3), true);
    }

    private void notifyChannel(int channel, float value)
    {
        if (!this.syncing && this.onChannelChanged != null)
        {
            this.onChannelChanged.accept(channel, value);
        }
    }

    private void notifyAlpha(float value)
    {
        if (!this.syncing && this.onAlphaChanged != null)
        {
            this.onAlphaChanged.accept(value);
        }
    }

    /**
     * Compact numeric trackpad that stays in trackpad mode (never collapses into a cramped
     * slider knob) and draws a crisp 2px live progress accent along its bottom edge.
     */
    private static final class ChannelTrackpad extends UITrackpad
    {
        private final IntSupplier accentColor;

        private ChannelTrackpad(Consumer<Double> callback, IntSupplier accentColor)
        {
            super(callback);

            this.accentColor = accentColor;
        }

        @Override
        public boolean isSlider()
        {
            return false;
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            if (!this.textbox.isFocused() && this.area.w > 4)
            {
                double range = this.max - this.min;
                float ratio = range > 0D ? (float) MathUtils.clamp((this.getValue() - this.min) / range, 0D, 1D) : 0F;
                int trackW = this.area.w - 2;
                int fillW = Math.round(trackW * ratio);
                int barY = this.area.ey() - 3;

                context.batcher.box(this.area.x + 1, barY, this.area.ex() - 1, this.area.ey() - 1, 0x33ffffff);

                if (fillW > 0)
                {
                    context.batcher.box(this.area.x + 1, barY, this.area.x + 1 + fillW, this.area.ey() - 1, this.accentColor.getAsInt());
                }
            }
        }
    }
}
