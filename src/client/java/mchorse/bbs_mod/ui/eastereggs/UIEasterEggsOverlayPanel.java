package mchorse.bbs_mod.ui.eastereggs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.eastereggs.EasterEggCategory;
import mchorse.bbs_mod.eastereggs.EasterEggDefinition;
import mchorse.bbs_mod.eastereggs.EasterEggProgress;
import mchorse.bbs_mod.eastereggs.EasterEggRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Window overlay accessible from Help -> Achievements displaying Secret and Animator
 * BBS CML achievements with progress bar and replay triggers on unlocked items.
 */
public final class UIEasterEggsOverlayPanel extends UIWindowOverlayPanel
{
    private static final int HEADER_H = 44;
    private static final int SECTION_H = 22;
    private static final int CARD_H = 62;
    private static final int ICON_SIZE = 40;
    private static final int GOLD_ACCENT = 0xFFFCDF4B;
    private static final int GOLD_BORDER = 0xFFB06208;

    private final EasterEggEventHost eventHost;
    private final UIScrollView scroll;

    public UIEasterEggsOverlayPanel(EasterEggEventHost eventHost)
    {
        super(UIKeys.ACHIEVEMENTS_TITLE);

        this.eventHost = eventHost;

        UIElement header = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                UIEasterEggsOverlayPanel.this.renderProgressHeader(context, this);
                super.render(context);
            }
        };

        header.relative(this.content).xy(0, 0).w(1F).h(HEADER_H);

        this.scroll = UI.scrollView(6, 12);
        this.scroll.relative(this.content).xy(0, HEADER_H).w(1F).h(1F, -HEADER_H);

        this.content.add(header, this.scroll);
        this.rebuildList();
    }

    private void rebuildList()
    {
        this.scroll.removeAll();

        for (EasterEggCategory category : EasterEggCategory.values())
        {
            List<EasterEggDefinition> entries = EasterEggRegistry.byCategory(category);

            if (entries.isEmpty())
            {
                continue;
            }

            this.scroll.add(new SectionHeader(L10n.lang(category.titleKey)));

            for (EasterEggDefinition definition : entries)
            {
                this.scroll.add(new AchievementCard(definition));
            }
        }

        this.scroll.resize();
    }

    private void renderProgressHeader(UIContext context, UIElement header)
    {
        int x = header.area.x + 12;
        int ex = header.area.ex() - 12;
        int y = header.area.y + 8;

        int unlocked = EasterEggProgress.getUnlockedCount();
        int total = Math.max(1, EasterEggProgress.getTotalCount());
        float ratio = Math.max(0F, Math.min(1F, (float) unlocked / total));

        String progressText = UIKeys.ACHIEVEMENTS_PROGRESS.format(unlocked, total).get();

        context.batcher.textShadow(progressText, x, y, Colors.WHITE);

        int barY = y + 16;
        int barH = 8;
        int barW = Math.max(10, ex - x);
        int fillW = Math.round(barW * ratio);
        int bg = BBSSettings.isSurfaceBlur() ? 0x44000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x, barY, ex, barY + barH, bg);

        if (fillW > 0)
        {
            context.batcher.gradientHBox(x, barY, x + fillW, barY + barH, GOLD_BORDER, GOLD_ACCENT);
        }

        context.batcher.outline(x, barY, ex, barY + barH, BBSSettings.outlineFor(bg));
        context.batcher.box(header.area.x, header.area.ey() - 1, header.area.ex(), header.area.ey(), BBSSettings.outlineFor(TITLE_BG));
    }

    private static final class SectionHeader extends UIElement
    {
        private final IKey label;

        public SectionHeader(IKey label)
        {
            super();

            this.label = label;
            this.h(SECTION_H);
        }

        @Override
        public void render(UIContext context)
        {
            String text = this.label.get();
            int y = this.area.y + this.area.h - 11;
            int lineX = this.area.x + context.batcher.getFont().getWidth(text) + 10;

            context.batcher.textShadow(text, this.area.x + 2, y, GOLD_ACCENT);

            if (lineX < this.area.ex())
            {
                context.batcher.box(lineX, y + 4, this.area.ex(), y + 5, Colors.setA(GOLD_BORDER, 0.45F));
            }

            super.render(context);
        }
    }

    private final class AchievementCard extends UIElement
    {
        private final EasterEggDefinition definition;
        private final boolean unlocked;

        public AchievementCard(EasterEggDefinition definition)
        {
            super();

            this.definition = definition;
            this.unlocked = EasterEggProgress.isUnlocked(definition.id());

            this.h(CARD_H);

            if (this.unlocked && UIEasterEggsOverlayPanel.this.eventHost != null && UIEasterEggsOverlayPanel.this.eventHost.hasReplayableEffect(definition.id()))
            {
                UIButton replay = new UIButton(UIKeys.ACHIEVEMENTS_REPLAY, (b) ->
                {
                    String id = this.definition.id();

                    UIEasterEggsOverlayPanel.this.close();
                    UIEasterEggsOverlayPanel.this.eventHost.replay(id);
                });

                replay.relative(this).x(1F, -10).y(0.5F).w(86).h(20).anchor(1F, 0.5F);
                this.add(replay);
            }
        }

        @Override
        public void render(UIContext context)
        {
            int x = this.area.x;
            int y = this.area.y;
            int ex = this.area.ex();
            int ey = this.area.ey();

            UIEasterEggsOverlayPanel.this.renderPane(context, x, y, ex, ey);

            if (this.unlocked)
            {
                context.batcher.outline(x, y, ex, ey, Colors.setA(GOLD_BORDER, 0.75F));
            }

            this.renderCardIcon(context, x + 10, y + (this.area.h - ICON_SIZE) / 2);
            this.renderCardText(context, x + 10 + ICON_SIZE + 12, y, ex);

            super.render(context);
        }

        private void renderCardIcon(UIContext context, int ix, int iy)
        {
            int iconBg = BBSSettings.isSurfaceBlur() ? 0x33000000 : BBSSettings.surfaceDark();

            context.batcher.box(ix, iy, ix + ICON_SIZE, iy + ICON_SIZE, iconBg);
            context.batcher.outline(ix, iy, ix + ICON_SIZE, iy + ICON_SIZE, this.unlocked ? GOLD_BORDER : BBSSettings.outlineFor(iconBg));

            boolean showIcon = this.unlocked || !this.definition.secret();

            if (!showIcon)
            {
                context.batcher.icon(Icons.LOCKED, Colors.LIGHTEST_GRAY, ix + ICON_SIZE / 2F, iy + ICON_SIZE / 2F, 0.5F, 0.5F);

                return;
            }

            if (this.definition.iconTexture() != null)
            {
                Texture texture = context.render.getTextures().getTexture(this.definition.iconTexture());
                int tint = this.unlocked ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.35F);

                context.batcher.fullTexturedBox(texture, tint, ix + 3, iy + 3, ICON_SIZE - 6, ICON_SIZE - 6);
            }
            else
            {
                Icon icon = this.definition.iconId() != null ? Icons.ICONS.get(this.definition.iconId()) : Icons.FAVORITE;

                if (icon == null)
                {
                    icon = Icons.FAVORITE;
                }

                int color = this.unlocked ? GOLD_ACCENT : Colors.GRAY;
                context.batcher.icon(icon, color, ix + ICON_SIZE / 2F, iy + ICON_SIZE / 2F, 0.5F, 0.5F);
            }
        }

        private void renderCardText(UIContext context, int textX, int y, int ex)
        {
            FontRenderer font = context.batcher.getFont();
            int rightLimit = this.getChildren().isEmpty() ? ex - 12 : ex - 106;
            int maxTextW = Math.max(40, rightLimit - textX);

            boolean revealInfo = this.unlocked || !this.definition.secret();
            IKey titleKey = revealInfo ? L10n.lang(this.definition.titleKey()) : UIKeys.ACHIEVEMENTS_SECRET_TITLE;
            IKey descKey = this.unlocked ? L10n.lang(this.definition.descriptionKey()) : L10n.lang(this.definition.hintKey());
            IKey statusKey = this.unlocked ? UIKeys.ACHIEVEMENTS_STATUS_UNLOCKED : UIKeys.ACHIEVEMENTS_STATUS_LOCKED;

            String titleText = titleKey.get();
            String statusText = statusKey.get();

            int titleY = y + 10;
            context.batcher.textShadow(titleText, textX, titleY, this.unlocked ? GOLD_ACCENT : Colors.LIGHTEST_GRAY);

            int badgeX = textX + font.getWidth(titleText) + 8;

            if (badgeX + font.getWidth(statusText) + 8 <= rightLimit)
            {
                int badgeBg = this.unlocked ? Colors.setA(GOLD_BORDER, 0.35F) : Colors.setA(Colors.WHITE, 0.08F);
                int badgeTextColor = this.unlocked ? GOLD_ACCENT : Colors.GRAY;

                context.batcher.box(badgeX, titleY - 1, badgeX + font.getWidth(statusText) + 8, titleY + font.getHeight() + 2, badgeBg);
                context.batcher.text(statusText, badgeX + 4, titleY + 1, badgeTextColor, false);
            }

            List<String> lines = font.wrap(descKey.get(), maxTextW);
            int lineY = titleY + 16;
            int lineColor = this.unlocked ? Colors.LIGHTEST_GRAY : Colors.GRAY;

            for (int i = 0; i < Math.min(2, lines.size()); i++)
            {
                context.batcher.textShadow(lines.get(i), textX, lineY, lineColor);
                lineY += font.getHeight() + 3;
            }
        }
    }
}
