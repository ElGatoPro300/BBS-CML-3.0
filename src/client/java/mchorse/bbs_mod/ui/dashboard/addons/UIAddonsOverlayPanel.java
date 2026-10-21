package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.AddonCatalog;
import mchorse.bbs_mod.api.AddonContext;
import mchorse.bbs_mod.api.BBSApi;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;

import java.util.List;

/** Read-only UI over detached loader reports; opening it never instantiates addons. */
public final class UIAddonsOverlayPanel extends UIOverlayPanel
{
    private final UISearchList<AddonCatalog.Entry> addons;
    private final UIScrollView details = new UIScrollView();

    public UIAddonsOverlayPanel()
    {
        this(BBSMod.events.getAddons().snapshot());
    }

    public UIAddonsOverlayPanel(List<AddonCatalog.Entry> entries)
    {
        super(UIKeys.ADDONS_TITLE);

        this.resizable(360, 220);
        this.addons = new UISearchList<>(new UIAddonList(selected ->
        {
            if (!selected.isEmpty())
            {
                this.show(selected.getFirst());
            }
        })).label(UIKeys.GENERAL_SEARCH);
        this.addons.list.add(entries);
        this.addons.relative(this.content).xy(6, 30).w(0.38F, -9).h(1F, -36);
        this.details.relative(this.content).x(0.38F, 3).y(30).w(0.62F, -9).h(1F, -36);
        this.details.column(6).vertical().stretch().scroll().padding(6);
        UIText summary = new UIText(UIKeys.ADDONS_SUMMARY.format(entries.size(), BBSApi.getForkId(), BBSApi.VERSION));
        summary.relative(this.content).xy(6, 6).w(1F, -12);
        this.content.add(summary, this.addons, this.details);

        if (entries.isEmpty())
        {
            this.details.add(new UIText(UIKeys.ADDONS_EMPTY));
        }
        else
        {
            this.addons.list.setCurrentScroll(entries.getFirst());
            this.show(entries.getFirst());
        }
    }

    private void show(AddonCatalog.Entry entry)
    {
        this.details.removeAll();
        this.details.scroll.scrollTo(0);
        AddonCatalog.Metadata metadata = entry.metadata();
        this.details.add(new UIText(IKey.constant(metadata.name())),
            new UIText(UIKeys.ADDONS_ID.format(metadata.id())),
            new UIText(UIKeys.ADDONS_VERSION.format(metadata.version())),
            new UIText(UIKeys.ADDONS_AUTHORS.format(metadata.authors().isEmpty()
                ? UIKeys.GENERAL_NONE.get() : String.join(", ", metadata.authors()))));

        if (!metadata.description().isBlank())
        {
            this.details.add(new UIText(IKey.constant(metadata.description())));
        }

        for (AddonCatalog.Entrypoint point : entry.entrypoints())
        {
            IKey side = point.side() == AddonContext.Side.COMMON ? UIKeys.ADDONS_COMMON : UIKeys.ADDONS_CLIENT;
            IKey state = UIAddonList.stateLabel(point.state());
            this.details.add(new UIText(UIKeys.ADDONS_ENTRY.format(side.get(), state.get())));

            if (point.requiredApiVersion() != null)
            {
                this.details.add(new UIText(UIKeys.ADDONS_API.format(point.requiredApiVersion())));
            }

            if (!point.error().isBlank())
            {
                String diagnostic = point.error().replace("\r\n", "\n").replace('\r', '\n').replace("\t", "    ");
                this.details.add(new UIText(UIKeys.ADDONS_ERROR), new UIText(IKey.constant(diagnostic)));
            }
        }

        this.details.resize();
    }
}
