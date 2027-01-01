package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.AboutEntry;
import mchorse.bbs_mod.news.AboutManifest;
import mchorse.bbs_mod.news.AboutQuickLink;
import mchorse.bbs_mod.news.AboutSection;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Modernized About window displaying online community banners with offline fallback. */
public final class UIAboutOverlayPanel extends UIWindowOverlayPanel
{
    private static final int GRID_COLS = 3;
    private static final int HERO_H = 104;
    private static final int SECTION_H = 22;

    private final NewsService service;
    private final String modVersion;
    private final UIScrollView scroll;
    private int revision = -1;

    private static IKey resolveSectionTitle(AboutSection section)
    {
        if ("developers".equalsIgnoreCase(section.id()))
        {
            return UIKeys.ABOUT_DEVELOPERS;
        }
        else if ("contributors".equalsIgnoreCase(section.id()))
        {
            return UIKeys.ABOUT_CONTRIBUTORS;
        }
        else if ("founders".equalsIgnoreCase(section.id()))
        {
            return UIKeys.ABOUT_FOUNDERS;
        }
        else if ("thanks".equalsIgnoreCase(section.id()))
        {
            return UIKeys.ABOUT_THANKS;
        }

        return IKey.constant(section.title());
    }

    private static IKey resolveLinkLabel(AboutQuickLink link)
    {
        if ("community".equalsIgnoreCase(link.id()))
        {
            return UIKeys.ABOUT_COMMUNITY;
        }
        else if ("tutorials".equalsIgnoreCase(link.id()))
        {
            return UIKeys.WELCOME_TUTORIALS;
        }
        else if ("wiki".equalsIgnoreCase(link.id()))
        {
            return UIKeys.WELCOME_WIKI;
        }
        else if ("donate".equalsIgnoreCase(link.id()))
        {
            return UIKeys.ABOUT_DONATE;
        }

        return IKey.constant(link.label());
    }

    private static Icon resolveLinkIcon(AboutQuickLink link)
    {
        if ("community".equalsIgnoreCase(link.id()))
        {
            return Icons.DISCORD;
        }
        else if ("tutorials".equalsIgnoreCase(link.id()))
        {
            return Icons.YOUTUBE;
        }
        else if ("wiki".equalsIgnoreCase(link.id()))
        {
            return Icons.HELP;
        }
        else if ("donate".equalsIgnoreCase(link.id()))
        {
            return Icons.HEART_ALT;
        }

        Icon detected = UIAboutBannerCard.getIconForLink(link.url());

        return detected == Icons.NONE ? Icons.GLOBE : detected;
    }

    public UIAboutOverlayPanel(NewsService service)
    {
        super(UIKeys.ABOUT_TITLE);

        this.service = service;
        this.modVersion = FabricLoader.getInstance().getModContainer(BBSMod.MOD_ID)
            .map((container) -> container.getMetadata().getVersion().getFriendlyString())
            .orElse("3.0");

        UIIcon refresh = new UIIcon(Icons.REFRESH, (button) -> this.service.refreshAbout(true));
        refresh.tooltip(UIKeys.ABOUT_REFRESH);
        this.icons.addBefore(this.close, refresh);
        this.icons.resize();

        this.scroll = UI.scrollView(10, 12);
        this.scroll.full(this.content);
        this.content.add(this.scroll);

        this.service.refreshAbout(false);
        this.rebuild();
    }

    private void rebuild()
    {
        AboutManifest manifest = this.service.about();

        this.revision = this.service.revision();
        this.scroll.removeAll();
        this.scroll.add(this.buildHero());

        if (manifest.sections().isEmpty())
        {
            this.scroll.add(this.buildEmptyState());
        }
        else
        {
            for (AboutSection section : manifest.sections())
            {
                this.scroll.add(this.buildSection(section));
            }
        }

        this.scroll.resize();
    }

    private UIElement buildEmptyState()
    {
        UIElement box = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int x = this.area.x;
                int y = this.area.y;
                int ex = this.area.ex();
                int ey = this.area.ey();
                FontRenderer font = context.batcher.getFont();
                String message = font.limitToWidth((UIAboutOverlayPanel.this.service.aboutLoading()
                    ? UIKeys.ABOUT_LOADING
                    : UIKeys.ABOUT_EMPTY).get(), Math.max(40, this.area.w - 24));

                ListingChrome.paintHomeWash(context, x, y, ex, ey, BBSSettings.neutralDarkest());
                context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BBSSettings.neutralDarkest()));
                context.batcher.textShadow(message, this.area.mx() - font.getWidth(message) / 2, y + 18, Colors.LIGHTER_GRAY);

                super.render(context);
            }
        };
        box.h(72);

        UIButton retry = new UIButton(UIKeys.ABOUT_REFRESH, (button) -> this.service.refreshAbout(true));
        retry.relative(box).x(0.5F).y(1F, -12).w(150).h(20).anchor(0.5F, 1F);
        box.add(retry);

        return box;
    }

    private UIElement buildHero()
    {
        AboutManifest manifest = this.service.about();

        UIElement hero = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int x = this.area.x;
                int y = this.area.y;
                int ex = this.area.ex();
                int ey = this.area.ey();
                FontRenderer font = context.batcher.getFont();

                ListingChrome.paintHomeWash(context, x, y, ex, ey, BBSSettings.neutralDarkest());
                context.batcher.box(x, y, ex, y + 2, BBSSettings.primaryColor(Colors.A100));
                context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BBSSettings.neutralDarkest()));

                GuiGraphicsExtractor graphics = context.batcher.getContext();
                String brand = "BBS CML";
                float brandScale = 2.2F;

                GuiMatrices.push(graphics);
                GuiMatrices.translate(graphics, this.area.mx(), y + 14F);
                GuiMatrices.scale(graphics, brandScale, brandScale);
                context.batcher.textShadow(brand, -font.getWidth(brand) / 2, 0, Colors.WHITE);
                GuiMatrices.pop(graphics);

                String version = UIKeys.ABOUT_VERSION.format(UIAboutOverlayPanel.this.modVersion).get();
                context.batcher.textShadow(version, this.area.mx() - font.getWidth(version) / 2, y + 38, Colors.LIGHTER_GRAY);

                String subtitle = UIKeys.ABOUT_SUBTITLE.get();
                context.batcher.textShadow(subtitle, this.area.mx() - font.getWidth(subtitle) / 2, y + 51, Colors.GRAY);

                String status = UIAboutOverlayPanel.this.service.aboutLoading()
                    ? UIKeys.ABOUT_LOADING.get()
                    : (!UIAboutOverlayPanel.this.service.aboutSynced() ? UIKeys.ABOUT_OFFLINE.get() : "");

                if (!status.isEmpty())
                {
                    int sw = font.getWidth(status);
                    context.batcher.text(status, ex - sw - 8, y + 8, Colors.GRAY, true);
                }

                super.render(context);
            }
        };

        hero.h(HERO_H);

        UIElement linksRow = new UIElement();
        linksRow.relative(hero).x(12).y(1F, -30).w(1F, -24).h(22).row(6);

        for (AboutQuickLink link : manifest.links())
        {
            linksRow.add(new UIQuickLinkPill(resolveLinkIcon(link), resolveLinkLabel(link), link.url()));
        }

        hero.add(linksRow);

        return hero;
    }

    private UIElement buildSection(AboutSection section)
    {
        UIElement container = new UIElement();
        container.column(6).vertical().stretch();

        IKey labelKey = resolveSectionTitle(section);
        int count = section.entries().size();
        int accent = section.color();

        UIElement header = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int x = this.area.x;
                int y = this.area.y;
                int ex = this.area.ex();
                int ey = this.area.ey();
                FontRenderer font = context.batcher.getFont();
                int tint = (accent & 0x00FFFFFF) | 0x22000000;

                context.batcher.box(x, y, ex, ey, tint);
                context.batcher.box(x, y, x + 3, ey, accent | Colors.A100);
                context.batcher.outline(x, y, ex, ey, Colors.setA(Colors.WHITE, 0.08F));

                String text = labelKey.get();
                int ty = this.area.my(font.getHeight());
                context.batcher.textShadow(text, x + 10, ty, Colors.WHITE);

                String countText = String.valueOf(count);
                int cw = font.getWidth(countText);
                context.batcher.textShadow(countText, ex - cw - 8, ty, Colors.LIGHTER_GRAY);

                super.render(context);
            }
        };
        header.h(SECTION_H);

        UIElement grid = new UIElement();
        grid.grid(6).items(GRID_COLS);

        for (AboutEntry entry : section.entries())
        {
            grid.add(new UIAboutBannerCard(this.service, entry));
        }

        container.add(header, grid);

        return container;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.revision != this.service.revision())
        {
            this.rebuild();
        }

        super.render(context);
        UIImageLoadStatusBar.render(context, this.content.area, this.service);
    }

    /** Pill button matching the 3.0 welcome external link aesthetic. */
    private static final class UIQuickLinkPill extends UIClickable<UIQuickLinkPill>
    {
        private final Icon icon;
        private final IKey label;

        private UIQuickLinkPill(Icon icon, IKey label, String url)
        {
            super((button) ->
            {
                if (url != null && !url.isBlank())
                {
                    UIUtils.openWebLink(url);
                }
            });

            this.icon = icon;
            this.label = label;
            this.h(22);

            if (url != null && !url.isBlank())
            {
                this.tooltip(IKey.constant(url));
            }
        }

        @Override
        protected UIQuickLinkPill get()
        {
            return this;
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            int x = this.area.x;
            int y = this.area.y;
            int ex = this.area.ex();
            int ey = this.area.ey();
            FontRenderer font = context.batcher.getFont();

            ListingChrome.paintHomeWash(context, x, y, ex, ey,
                this.hover ? BBSSettings.neutralLight() : BBSSettings.neutralDark());
            context.batcher.outline(x, y, ex, ey,
                this.hover ? BBSSettings.primaryColor(Colors.A100) : BBSSettings.outlineFor(BBSSettings.neutralDark()));

            int iconColor = this.hover ? Colors.WHITE : Colors.LIGHTEST_GRAY;
            int textColor = this.hover ? Colors.WHITE : Colors.LIGHTER_GRAY;
            String text = font.limitToWidth(this.label.get(), Math.max(8, this.area.w - 34));
            int textY = this.area.my(font.getHeight());

            context.batcher.icon(this.icon, iconColor, x + 11, this.area.my(), 0.5F, 0.5F);
            context.batcher.text(text, x + 22, textY, textColor, true);

            if (this.hover)
            {
                context.batcher.icon(Icons.EXTERNAL, 0x88FFFFFF, ex - 10, this.area.my(), 0.5F, 0.5F);
            }
        }
    }
}
