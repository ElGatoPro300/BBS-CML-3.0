package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UITabbedContextMenu;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Categorized tabbed context menu for selecting the interface language by region.
 */
public class UILanguageContextMenu extends UITabbedContextMenu
{
    private static final String[] EUROPE_CODES = {
        "de_de", "fr_fr", "hu_hu", "pl_pl", "pt_pt", "ru_ru", "uk_ua"
    };
    private static final String[] ASIA_CODES = {
        "zh_cn", "zh_tw", "ko_kr", "id_id", "th_th", "vi_vn", "ur_pk"
    };
    private static final String[] MIDDLE_EAST_CODES = {
        "ar_ar", "az_az", "fa_ir", "he_il", "tr_tr"
    };

    private final Area anchor;

    public UILanguageContextMenu(Area anchor, List<Label<String>> labels, String selectedCode, IntConsumer onPick)
    {
        super();

        this.anchor = anchor;

        Tab americasTab = this.tab(UIKeys.LANGUAGE_TABS_AMERICAS_GLOBAL, Icons.GLOBE);
        Tab europeTab = this.tab(UIKeys.LANGUAGE_TABS_EUROPE, Icons.SPHERE);
        Tab asiaTab = this.tab(UIKeys.LANGUAGE_TABS_ASIA, Icons.SUN);
        Tab middleEastTab = this.tab(UIKeys.LANGUAGE_TABS_MIDDLE_EAST, Icons.MOON);

        Map<String, Tab> tabByCode = new HashMap<>();

        registerCodes(tabByCode, europeTab, EUROPE_CODES);
        registerCodes(tabByCode, asiaTab, ASIA_CODES);
        registerCodes(tabByCode, middleEastTab, MIDDLE_EAST_CODES);

        Tab initialTab = null;

        for (int i = 0; i < labels.size(); i++)
        {
            Label<String> label = labels.get(i);
            int index = i;
            boolean active = label.value.equals(selectedCode);
            /* Unrecognized or custom language codes fall back to the Global & Americas tab */
            Tab targetTab = tabByCode.getOrDefault(label.value, americasTab);
            int color = active ? BBSSettings.primaryColor(0) : 0;

            targetTab.action(active ? Icons.CHECKMARK : Icons.NONE, label.title, color, () -> onPick.accept(index));

            if (active)
            {
                initialTab = targetTab;
            }
        }

        this.setupTabs();

        if (initialTab != null)
        {
            this.setTab(initialTab);
        }
    }

    private static void registerCodes(Map<String, Tab> map, Tab tab, String[] codes)
    {
        for (String code : codes)
        {
            map.put(code, tab);
        }
    }

    @Override
    protected int calculateWidth(UIContext context)
    {
        int w = super.calculateWidth(context);

        if (this.anchor != null)
        {
            w = Math.max(w, this.anchor.w);
        }

        return w;
    }

    @Override
    public void setMouse(UIContext context)
    {
        int w = this.calculateWidth(context);
        int h = this.calculateHeight();
        int x = this.anchor != null ? context.globalX(this.anchor.x) : context.mouseX();
        int y = this.anchor != null ? context.globalY(this.anchor.ey()) : context.mouseY();

        this.set(x, y, w, h).maxH(context.menu.height - 10).bounds(context.menu.overlay, 5);
        this.resize();
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            this.removeFromParent();
        }

        return super.subMouseScrolled(context);
    }
}
