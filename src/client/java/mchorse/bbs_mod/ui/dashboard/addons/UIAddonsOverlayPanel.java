package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.AddonCatalog;
import mchorse.bbs_mod.api.AddonContext;
import mchorse.bbs_mod.api.BBSApi;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.AddonCatalogManifest;
import mchorse.bbs_mod.news.AddonCompatibilityRule;
import mchorse.bbs_mod.news.AddonDownloadLink;
import mchorse.bbs_mod.news.AddonLoader;
import mchorse.bbs_mod.news.RemoteAddonEntry;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.news.NewsService;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.SharedConstants;

import java.util.List;
import java.util.Locale;

/**
 * Modern Addons window displaying installed BBS addons alongside a real-time
 * community discovery directory synced from CML-NEWS (external browser links only).
 */
public final class UIAddonsOverlayPanel extends UIWindowOverlayPanel
{
    private static final int HEADER_H = 30;

    private enum Tab
    {
        INSTALLED,
        DISCOVER
    }

    private final List<AddonCatalog.Entry> installedEntries;
    private final NewsService service;
    private final String currentMcVersion;
    private final AddonLoader currentLoader;
    private final UIElement installedView = new UIElement();
    private final UIElement discoverView = new UIElement();
    private final UISearchList<AddonCatalog.Entry> addons;
    private final UIScrollView details = new UIScrollView();
    private final UITextbox discoverSearch;
    private final UIScrollView discoverList = new UIScrollView();
    private final UITabButton installedTab;
    private final UITabButton discoverTab;

    private Tab activeTab;
    private int lastRevision = -1;
    private String discoverFilter = "";

    public UIAddonsOverlayPanel()
    {
        this(BBSMod.events.getAddons().snapshot(), null);
    }

    public UIAddonsOverlayPanel(NewsService service)
    {
        this(BBSMod.events.getAddons().snapshot(), service);
    }

    public UIAddonsOverlayPanel(List<AddonCatalog.Entry> entries)
    {
        this(entries, null);
    }

    public UIAddonsOverlayPanel(List<AddonCatalog.Entry> entries, NewsService service)
    {
        super(UIKeys.ADDONS_TITLE);

        this.installedEntries = entries == null ? List.of() : List.copyOf(entries);
        this.service = service;
        this.currentMcVersion = SharedConstants.getCurrentVersion().getName();
        this.currentLoader = detectCurrentLoader();
        this.resizable(460, 280);

        if (this.service != null)
        {
            UIIcon refresh = new UIIcon(Icons.REFRESH, (button) -> this.service.refreshAddons(true));

            refresh.tooltip(UIKeys.ADDONS_REFRESH);
            this.icons.add(refresh);
            this.service.refreshAddons(false);
        }

        /* Header tabs */
        this.installedTab = new UITabButton(Tab.INSTALLED, Icons.BLOCK);
        this.discoverTab = new UITabButton(Tab.DISCOVER, Icons.DOWNLOAD);

        this.installedTab.relative(this.content).xy(8, 6).w(130).h(22);
        this.discoverTab.relative(this.content).xy(144, 6).w(130).h(22);

        /* Installed view */
        this.installedView.relative(this.content).xy(0, HEADER_H + 4).w(1F).h(1F, -(HEADER_H + 4));
        this.addons = new UISearchList<>(new UIAddonList((selected) ->
        {
            if (!selected.isEmpty())
            {
                this.showInstalled(selected.getFirst());
            }
        })).label(UIKeys.GENERAL_SEARCH);
        this.addons.list.add(this.installedEntries);
        this.addons.relative(this.installedView).xy(8, 22).w(0.38F, -11).h(1F, -30);

        this.details.relative(this.installedView).x(0.38F, 3).y(22).w(0.62F, -11).h(1F, -30);
        this.details.column(6).vertical().stretch().scroll().padding(8);

        UIText summary = new UIText(UIKeys.ADDONS_SUMMARY.format(this.installedEntries.size(), BBSApi.getForkId(), BBSApi.VERSION));

        summary.color(Colors.LIGHTER_GRAY, true);
        summary.relative(this.installedView).xy(8, 4).w(1F, -16);
        this.installedView.add(summary, this.addons, this.details);

        if (this.installedEntries.isEmpty())
        {
            this.details.add(new UIText(UIKeys.ADDONS_EMPTY));
        }
        else
        {
            this.addons.list.setCurrentScroll(this.installedEntries.getFirst());
            this.showInstalled(this.installedEntries.getFirst());
        }

        /* Discover view */
        this.discoverView.relative(this.content).xy(0, HEADER_H + 4).w(1F).h(1F, -(HEADER_H + 4));

        this.discoverSearch = new UITextbox(128, (text) ->
        {
            this.discoverFilter = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
            this.rebuildDiscoverList();
        });
        this.discoverSearch.placeholder(UIKeys.GENERAL_SEARCH);
        this.discoverSearch.relative(this.discoverView).xy(8, 2).w(1F, -16).h(20);

        UIText hint = new UIText(UIKeys.ADDONS_DISCOVER_HINT);

        hint.color(Colors.LIGHTER_GRAY, true);
        hint.relative(this.discoverView).xy(8, 26).w(1F, -16);

        this.discoverList.relative(this.discoverView).xy(8, 48).w(1F, -16).h(1F, -56);
        this.discoverList.column(8).vertical().stretch().scroll().padding(4);
        this.discoverView.add(this.discoverSearch, hint, this.discoverList);

        this.content.add(this.installedTab, this.discoverTab, this.installedView, this.discoverView);

        /* Default to Installed when addons exist, otherwise jump straight to Discover */
        this.switchTab(this.installedEntries.isEmpty() ? Tab.DISCOVER : Tab.INSTALLED);
        this.rebuildDiscoverList();
    }

    private AddonCatalogManifest manifest()
    {
        return this.service != null ? this.service.addons() : AddonCatalogManifest.defaults();
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;
        this.installedView.setVisible(tab == Tab.INSTALLED);
        this.discoverView.setVisible(tab == Tab.DISCOVER);
        this.resize();
    }

    private boolean isAddonInstalled(RemoteAddonEntry remote)
    {
        for (AddonCatalog.Entry entry : this.installedEntries)
        {
            if (remote.matchesInstalled(entry.metadata().id(), entry.metadata().name()))
            {
                return true;
            }
        }

        FabricLoader loader = FabricLoader.getInstance();

        if (!remote.id().isEmpty() && loader.isModLoaded(remote.id()))
        {
            return true;
        }

        for (String alias : remote.aliases())
        {
            if (!alias.isEmpty() && loader.isModLoaded(alias))
            {
                return true;
            }
        }

        return false;
    }

    private RemoteAddonEntry findMatchingRemote(AddonCatalog.Entry entry)
    {
        String id = entry.metadata().id();
        String name = entry.metadata().name();

        for (RemoteAddonEntry remote : this.manifest().addons())
        {
            if (remote.matchesInstalled(id, name))
            {
                return remote;
            }
        }

        return null;
    }

    private void showInstalled(AddonCatalog.Entry entry)
    {
        this.details.removeAll();
        this.details.scroll.scrollTo(0);

        AddonCatalog.Metadata metadata = entry.metadata();

        this.details.add(
            new UIText(IKey.constant(metadata.name())).color(Colors.WHITE, true),
            new UIText(UIKeys.ADDONS_ID.format(metadata.id())).color(Colors.LIGHTER_GRAY, true),
            new UIText(UIKeys.ADDONS_VERSION.format(metadata.version())).color(Colors.LIGHTER_GRAY, true),
            new UIText(UIKeys.ADDONS_AUTHORS.format(metadata.authors().isEmpty()
                ? UIKeys.GENERAL_NONE.get() : String.join(", ", metadata.authors()))).color(Colors.LIGHTER_GRAY, true)
        );

        if (!metadata.description().isBlank())
        {
            this.details.add(new UIText(IKey.constant(metadata.description())).marginTop(4));
        }

        RemoteAddonEntry matched = this.findMatchingRemote(entry);

        if (matched != null && !matched.downloads().isEmpty())
        {
            this.details.add(UI.label(UIKeys.ADDONS_DOWNLOADS).color(Colors.LIGHTEST_GRAY, true).marginTop(6));

            UIElement row = new UIElement();

            row.h(UIAddonDownloadButton.HEIGHT);
            row.row(6);

            for (AddonDownloadLink link : matched.downloads())
            {
                row.add(new UIAddonDownloadButton(link));
            }

            this.details.add(row);
        }

        for (AddonCatalog.Entrypoint point : entry.entrypoints())
        {
            IKey side = point.side() == AddonContext.Side.COMMON ? UIKeys.ADDONS_COMMON : UIKeys.ADDONS_CLIENT;
            IKey state = UIAddonList.stateLabel(point.state());
            int color = point.state() == AddonCatalog.State.FAILED ? 0xFFFF7777 : Colors.LIGHTEST_GRAY;

            this.details.add(new UIText(UIKeys.ADDONS_ENTRY.format(side.get(), state.get())).color(color, true).marginTop(4));

            if (point.requiredApiVersion() != null)
            {
                this.details.add(new UIText(UIKeys.ADDONS_API.format(point.requiredApiVersion())).color(Colors.LIGHTER_GRAY, true));
            }

            if (!point.error().isBlank())
            {
                String diagnostic = point.error().replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");

                this.details.add(new UIText(UIKeys.ADDONS_ERROR).color(0xFFFF7777, true), new UIText(IKey.constant(diagnostic)));
            }
        }

        this.details.resize();
    }

    private void rebuildDiscoverList()
    {
        this.discoverList.removeAll();
        this.discoverList.scroll.scrollTo(0);

        List<RemoteAddonEntry> all = this.manifest().addons();
        int shown = 0;

        for (RemoteAddonEntry remote : all)
        {
            if (!this.matchesDiscoverFilter(remote))
            {
                continue;
            }

            this.discoverList.add(new UIRemoteAddonCard(
                this.service,
                remote,
                this.isAddonInstalled(remote),
                this.currentMcVersion,
                this.currentLoader
            ));
            shown += 1;
        }

        if (shown == 0)
        {
            UIText empty = new UIText(UIKeys.ADDONS_DISCOVER_EMPTY);

            empty.color(Colors.LIGHTER_GRAY, true);
            this.discoverList.add(empty);
        }

        this.discoverList.resize();
    }

    private boolean matchesDiscoverFilter(RemoteAddonEntry entry)
    {
        if (this.discoverFilter.isEmpty())
        {
            return true;
        }

        if (entry.name().toLowerCase(Locale.ROOT).contains(this.discoverFilter)
            || entry.id().toLowerCase(Locale.ROOT).contains(this.discoverFilter)
            || entry.summary().toLowerCase(Locale.ROOT).contains(this.discoverFilter)
            || entry.category().toLowerCase(Locale.ROOT).contains(this.discoverFilter))
        {
            return true;
        }

        for (String author : entry.authors())
        {
            if (author.toLowerCase(Locale.ROOT).contains(this.discoverFilter))
            {
                return true;
            }
        }

        for (AddonDownloadLink link : entry.downloads())
        {
            if (link.displayLabel().toLowerCase(Locale.ROOT).contains(this.discoverFilter)
                || link.platform().id().contains(this.discoverFilter))
            {
                return true;
            }
        }

        for (AddonCompatibilityRule rule : entry.compatibility())
        {
            for (AddonLoader loader : rule.loaders())
            {
                if (loader.id().contains(this.discoverFilter) || loader.displayName().toLowerCase(Locale.ROOT).contains(this.discoverFilter))
                {
                    return true;
                }
            }

            for (String version : rule.minecraftVersions())
            {
                if (version.toLowerCase(Locale.ROOT).contains(this.discoverFilter))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static AddonLoader detectCurrentLoader()
    {
        FabricLoader loader = FabricLoader.getInstance();

        if (loader.isModLoaded("quilt_loader"))
        {
            return AddonLoader.QUILT;
        }

        return AddonLoader.FABRIC;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.service != null && this.service.revision() != this.lastRevision)
        {
            this.lastRevision = this.service.revision();
            this.rebuildDiscoverList();

            if (!this.installedEntries.isEmpty() && this.addons.list.getCurrentFirst() != null)
            {
                this.showInstalled(this.addons.list.getCurrentFirst());
            }
        }

        super.render(context);
    }

    private final class UITabButton extends UIClickable<UITabButton>
    {
        private final Tab tab;
        private final Icon icon;

        private UITabButton(Tab tab, Icon icon)
        {
            super(null);

            this.tab = tab;
            this.icon = icon;
            this.callback = (button) -> UIAddonsOverlayPanel.this.switchTab(this.tab);
        }

        @Override
        protected UITabButton get()
        {
            return this;
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            boolean selected = UIAddonsOverlayPanel.this.activeTab == this.tab;
            int accent = BBSSettings.primaryColor(Colors.A100);
            int bg = selected ? Colors.setA(accent, 0.28F) : (this.hover ? 0x28FFFFFF : 0x16FFFFFF);
            int border = selected ? Colors.setA(accent, 0.85F) : 0x26FFFFFF;

            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

            String label = this.tab == Tab.INSTALLED
                ? UIKeys.ADDONS_TAB_INSTALLED.format(UIAddonsOverlayPanel.this.installedEntries.size()).get()
                : UIKeys.ADDONS_TAB_DISCOVER.format(UIAddonsOverlayPanel.this.manifest().addons().size()).get();
            FontRenderer font = context.batcher.getFont();
            int fg = selected ? Colors.WHITE : Colors.LIGHTEST_GRAY;

            context.batcher.icon(this.icon, selected ? accent : fg, this.area.x + 12, this.area.my(), 0.5F, 0.5F);
            context.batcher.textShadow(font.limitToWidth(label, this.area.w - 26), this.area.x + 24, this.area.my() - font.getHeight() / 2, fg);
        }
    }
}
