package mchorse.bbs_mod.ui.dashboard.welcome;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Slide 0: Language selection configuration with full dropdown and quick language cards.
 */
public class UIWelcomeLanguageSlide extends UIElement
{
    private UILabel title;
    private UILabel subtitle;
    private UIDropdown dropdown;
    private UIElement presetsRow;

    private List<Label<String>> labels;

    public UIWelcomeLanguageSlide()
    {
        super();

        this.title = UI.label(UIKeys.WELCOME_TITLE).labelAnchor(0.5F, 0.5F);
        this.subtitle = UI.label(UIKeys.WELCOME_SUBTITLE_LANGUAGE).labelAnchor(0.5F, 0.5F);
        this.subtitle.color(Colors.LIGHTER_GRAY, true);

        this.labels = BBSModClient.getL10n().getSupportedLanguageLabels();
        this.dropdown = new UIDropdown((b) -> this.selectLanguageByIndex(b.getValue()));

        for (Label<String> label : this.labels)
        {
            this.dropdown.addLabel(label.title);
        }

        this.syncSelection();

        this.presetsRow = new UIElement();
        this.presetsRow.row(6);

        this.presetsRow.add(
            new LanguageCard("en_us", "English", "EN"),
            new LanguageCard("es_es", "Español", "ES"),
            new LanguageCard("zh_cn", "中文", "ZH"),
            new LanguageCard("ru_ru", "Русский", "RU")
        );

        this.title.relative(this).x(0.5F).y(12).w(1F).h(18).anchor(0.5F, 0F);
        this.subtitle.relative(this).x(0.5F).y(34).w(1F).h(14).anchor(0.5F, 0F);
        this.dropdown.relative(this).x(0.5F).y(58).w(240).h(20).anchor(0.5F, 0F);
        this.presetsRow.relative(this).x(0.5F).y(88).w(280).h(38).anchor(0.5F, 0F);

        this.add(this.title, this.subtitle, this.dropdown, this.presetsRow);
    }

    public void syncSelection()
    {
        String current = BBSSettings.language.get();

        for (int i = 0; i < this.labels.size(); i++)
        {
            if (this.labels.get(i).value.equals(current))
            {
                this.dropdown.setValue(i);

                break;
            }
        }
    }

    private void selectLanguageByIndex(int index)
    {
        if (index >= 0 && index < this.labels.size())
        {
            String code = this.labels.get(index).value;

            BBSSettings.language.set(code);
            UIUtils.playClick();
        }
    }

    @Override
    public void render(UIContext context)
    {
        /* Render translation author / credits dynamically at bottom */
        FontRenderer font = context.batcher.getFont();
        String credits = UIKeys.LANGUAGE_CREDITS.get();

        if (credits != null && !credits.isEmpty())
        {
            String shortCredits = font.limitToWidth(credits, this.area.w - 20);
            int cx = this.area.mx();
            int ty = this.area.y + 140;

            context.batcher.text(shortCredits, cx - font.getWidth(shortCredits) / 2, ty, 0xff888899, true);
        }

        super.render(context);
    }

    /**
     * Interactive preset card for quick one-click language selection.
     */
    private class LanguageCard extends UIElement
    {
        private final String code;
        private final String title;
        private final String badge;

        public LanguageCard(String code, String title, String badge)
        {
            super();

            this.code = code;
            this.title = title;
            this.badge = badge;

            this.h(38);
        }

        @Override
        protected boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context))
            {
                BBSSettings.language.set(this.code);
                UIWelcomeLanguageSlide.this.syncSelection();
                UIUtils.playClick();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            boolean selected = BBSSettings.language.get().equals(this.code);
            int primary = BBSSettings.primaryColor.get();

            int cardBg = selected ? (0x44000000 | (primary & 0x40ffffff)) : (hover ? 0x22ffffff : 0x14ffffff);
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), cardBg);

            int outlineColor = selected ? (Colors.A100 | primary) : (hover ? 0x44ffffff : 0x22ffffff);

            if (selected)
            {
                int r = (primary >> 16) & 0xff;
                int g = (primary >> 8) & 0xff;
                int b = primary & 0xff;

                if ((r * 30 + g * 59 + b * 11) / 100 < 50)
                {
                    outlineColor = 0x88ffffff;
                }
            }

            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outlineColor);

            /* Badge pill (e.g. EN, ES, ZH, DE) */
            FontRenderer font = context.batcher.getFont();
            int badgeW = font.getWidth(this.badge) + 8;
            int badgeH = 10;
            int badgeX = this.area.mx(badgeW);
            int badgeY = this.area.y + 6;
            int badgeBg = selected ? (Colors.A100 | primary) : 0x33ffffff;

            context.batcher.box(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH, badgeBg);
            context.batcher.text(this.badge, badgeX + 4, badgeY + 1, Colors.WHITE, true);

            /* Native language title (e.g. English, Español, etc.) */
            String text = font.limitToWidth(this.title, this.area.w - 4);
            int tx = this.area.mx(font.getWidth(text));
            int ty = this.area.y + 22;
            context.batcher.text(text, tx, ty, hover || selected ? Colors.WHITE : Colors.LIGHTER_GRAY, true);

            super.render(context);
        }
    }
}
