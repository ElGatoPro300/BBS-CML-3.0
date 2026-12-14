package mchorse.bbs_mod.ui.dashboard.welcome;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Slide 2: Theme color configuration with primary/secondary gradient pickers and quick presets.
 */
public class UIWelcomeThemeSlide extends UIElement
{
    private UILabel title;
    private UILabel subtitle;
    private UIElement colorsRow;
    private UIElement presetsRow;

    private UIColor primaryPicker;
    private UIColor secondaryPicker;

    public UIWelcomeThemeSlide()
    {
        super();

        this.title = UI.label(UIKeys.WELCOME_TITLE).labelAnchor(0.5F, 0.5F);
        this.subtitle = UI.label(UIKeys.WELCOME_SUBTITLE_LOOK).labelAnchor(0.5F, 0.5F);
        this.subtitle.color(Colors.LIGHTER_GRAY, true);

        this.colorsRow = new UIElement();
        this.colorsRow.row(10);

        this.primaryPicker = new UIColor((c) -> BBSSettings.primaryColor.set(c));
        this.primaryPicker.picker.setColor(BBSSettings.primaryColor.get());
        this.primaryPicker.tooltip(UIKeys.WELCOME_PRIMARY_COLOR);

        this.secondaryPicker = new UIColor((c) -> BBSSettings.secondaryColor.set(c));
        this.secondaryPicker.picker.setColor(BBSSettings.secondaryColor.get());
        this.secondaryPicker.tooltip(UIKeys.WELCOME_SECONDARY_COLOR);

        this.colorsRow.add(this.primaryPicker, this.secondaryPicker);

        this.presetsRow = new UIElement();
        this.presetsRow.row(8);

        this.presetsRow.add(
            new PresetCard(UIKeys.WELCOME_PRESET_DARK, 0x18181b, 0x2e2e36, 0x0c0d12),
            new PresetCard(UIKeys.WELCOME_PRESET_LIGHT, 0xffffff, 0xd4d4d8, 0xf8fafc),
            new PresetCard(UIKeys.WELCOME_PRESET_WARM, 0xf97316, 0xeab308, 0x161311),
            new PresetCard(UIKeys.WELCOME_PRESET_COOL, 0x00b4d8, 0x0077b6, 0x0c1218)
        );

        this.title.relative(this).x(0.5F).y(12).w(1F).h(18).anchor(0.5F, 0F);
        this.subtitle.relative(this).x(0.5F).y(36).w(1F).h(14).anchor(0.5F, 0F);
        this.colorsRow.relative(this).x(0.5F).y(66).w(260).h(24).anchor(0.5F, 0F);
        this.presetsRow.relative(this).x(0.5F).y(102).w(280).h(44).anchor(0.5F, 0F);

        this.add(this.title, this.subtitle, this.colorsRow, this.presetsRow);
    }

    /**
     * Interactive preset card with dual-color gradient preview swatch and label.
     */
    private class PresetCard extends UIElement
    {
        private final IKey label;
        private final int primary;
        private final int secondary;
        private final int background;

        public PresetCard(IKey label, int primary, int secondary, int background)
        {
            super();

            this.label = label;
            this.primary = primary;
            this.secondary = secondary;
            this.background = background;

            this.h(40);
        }

        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context))
            {
                BBSSettings.primaryColor.set(this.primary);
                BBSSettings.secondaryColor.set(this.secondary);
                BBSSettings.backgroundColor.set(Colors.A100 | this.background);

                UIWelcomeThemeSlide.this.primaryPicker.picker.setColor(this.primary);
                UIWelcomeThemeSlide.this.secondaryPicker.picker.setColor(this.secondary);

                UIUtils.playClick();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            boolean selected = (BBSSettings.primaryColor.get() & Colors.RGB) == (this.primary & Colors.RGB)
                && (BBSSettings.secondaryColor.get() & Colors.RGB) == (this.secondary & Colors.RGB);

            int cardBg = selected ? (0x44000000 | (this.primary & 0x40ffffff)) : (hover ? 0x22ffffff : 0x14ffffff);
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), cardBg);

            int outlineColor = selected ? (Colors.A100 | this.primary) : (hover ? 0x44ffffff : 0x22ffffff);

            if (selected)
            {
                int r = (this.primary >> 16) & 0xff;
                int g = (this.primary >> 8) & 0xff;
                int b = this.primary & 0xff;

                if ((r * 30 + g * 59 + b * 11) / 100 < 50)
                {
                    outlineColor = 0x88ffffff;
                }
            }

            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outlineColor);

            /* Dual-color gradient swatch pill */
            int swatchW = 24;
            int swatchH = 8;
            int swatchX = this.area.mx(swatchW);
            int swatchY = this.area.y + 8;
            int c1 = Colors.A100 | this.primary;
            int c2 = Colors.A100 | this.secondary;

            context.batcher.box(swatchX, swatchY, swatchW, swatchH, c1, c2, c1, c2);
            context.batcher.outline(swatchX, swatchY, swatchX + swatchW, swatchY + swatchH, 0x44ffffff);

            /* Label */
            FontRenderer font = context.batcher.getFont();
            String text = font.limitToWidth(this.label.get(), this.area.w - 4);
            int tx = this.area.mx(font.getWidth(text));
            int ty = this.area.y + 24;
            context.batcher.text(text, tx, ty, hover || selected ? Colors.WHITE : Colors.LIGHTER_GRAY, true);

            super.render(context);
        }
    }
}
