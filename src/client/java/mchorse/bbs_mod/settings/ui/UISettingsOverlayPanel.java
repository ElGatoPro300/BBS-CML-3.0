package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UISettingsOverlayPanel extends UIOverlayPanel
{
    /** Categories carry only a title key, so their icons are mapped here by id. */
    private static final Map<String, Icon> CATEGORY_ICONS = new HashMap<>();

    static
    {
        CATEGORY_ICONS.put("appearance", Icons.GEAR);
        CATEGORY_ICONS.put("gizmos", Icons.ALL_DIRECTIONS);
        CATEGORY_ICONS.put("tutorials", Icons.HELP);
        CATEGORY_ICONS.put("background", Icons.IMAGE);
        CATEGORY_ICONS.put("chroma_sky", Icons.GLOBE);
        CATEGORY_ICONS.put("scrollbars", Icons.LIST);
        CATEGORY_ICONS.put("multiskin", Icons.MATERIAL);
        CATEGORY_ICONS.put("video", Icons.VIDEO_CAMERA);
        CATEGORY_ICONS.put("editor", Icons.CAMERA);
        CATEGORY_ICONS.put("recording", Icons.FILM);
        CATEGORY_ICONS.put("model_blocks", Icons.BLOCK);
        CATEGORY_ICONS.put("entity_selectors", Icons.PROPERTIES);
        CATEGORY_ICONS.put("dc", Icons.CURVES);
        CATEGORY_ICONS.put("shader_curves", Icons.GRAPH);
        CATEGORY_ICONS.put("iris_improvements", Icons.LIGHT);
        CATEGORY_ICONS.put("audio", Icons.SOUND);
        CATEGORY_ICONS.put("cdn", Icons.SERVER);
    }

    private static final int SIDEBAR_W = 150;
    private static final int PADDING = 10;
    private static final int SEARCH_H = 20;
    private static final int LABEL_X = 24;
    /** Keeps option controls from running under the options pane's scrollbar */
    private static final int OPTIONS_PADDING = 16;
    private static final int TITLE_H = 20;
    private static final int TITLE_BG = 0xff23232e;
    private static final int SEARCH_ICON_W = 16;
    private static final int HEADING_BG = 0xff32323f;

    public UITextbox search;
    public UIScrollView categories;
    public UIScrollView options;

    private final ScrollFade categoriesFade = new ScrollFade();
    private final ScrollFade optionsFade = new ScrollFade();

    private Settings settings;
    private UIIcon currentButton;
    private ValueGroup category;
    private String filter = "";

    public UISettingsOverlayPanel()
    {
        super(UIKeys.CONFIG_TITLE);

        /* The icon strip runs along the title bar instead of down the side, which frees
         * the whole content area below for the sidebar and the options pane */
        this.icons.resetFlex().relative(this).x(1F).y(0).h(TITLE_H).anchor(1F, 0F).row(0).resize();
        this.content.resetFlex().relative(this).xy(0, TITLE_H).w(1F).h(1F, -TITLE_H);

        /* Full width so the title centres over the whole bar; dragging still works
         * everywhere on it except over the icons */
        this.title.resetFlex().relative(this).xy(0, 0).w(1F).h(TITLE_H);
        this.title.labelAnchor(0.5F, 0.5F);

        this.search = new UITextbox((t) -> this.setFilter(t));
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.noBorder().background(false);
        this.search.relative(this.content)
            .x(PADDING + SEARCH_ICON_W)
            .y(PADDING)
            .w(SIDEBAR_W - PADDING - SEARCH_ICON_W)
            .h(SEARCH_H);

        this.categories = new UIScrollView(ScrollDirection.VERTICAL);
        this.categories.relative(this.content)
            .x(PADDING)
            .y(PADDING * 2 + SEARCH_H)
            .w(SIDEBAR_W - PADDING)
            .h(1F, -(PADDING * 3 + SEARCH_H));
        this.categories.column(1).scroll().vertical().stretch().height(20);

        this.options = new UIScrollView(ScrollDirection.VERTICAL);
        this.options.scroll.scrollSpeed = 51;
        this.options.relative(this.content)
            .x(SIDEBAR_W + PADDING)
            .y(PADDING)
            .w(1F, -(SIDEBAR_W + PADDING * 2))
            .h(1F, -PADDING * 2);
        this.options.column(4).scroll().vertical().stretch().padding(OPTIONS_PADDING).height(20);

        /* The close button is added by the base panel, so pull it out and put it back
         * after the module icons to keep it at the far right */
        this.close.removeFromParent();

        for (Settings settings : BBSMod.getSettings().modules.values())
        {
            UIIcon icon = new UIIcon(settings.icon, (b) -> this.selectConfig(settings.getId(), b));

            icon.tooltip(L10n.lang(UIValueFactory.getTitleKey(settings)), Direction.BOTTOM);
            this.icons.add(icon);
        }

        this.icons.add(this.close);
        this.content.add(this.search, this.categories, this.options);

        this.selectConfig("bbs", this.icons.getChildren(UIIcon.class).get(0));
        this.resizable(SIDEBAR_W + 200, 200);
        this.markContainer();
    }

    public void selectConfig(String mod, UIIcon currentButton)
    {
        this.settings = BBSMod.getSettings().modules.get(mod);
        this.currentButton = currentButton;
        this.category = null;

        this.refresh();
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        int sidebar = SIDEBAR_W;

        this.search.w(Math.max(1, sidebar - PADDING - SEARCH_ICON_W));
        this.categories.w(Math.max(1, sidebar - PADDING));
        this.options.x(sidebar + PADDING).w(1F, -(sidebar + PADDING * 2));
    }

    public ValueGroup getCategory()
    {
        return this.category;
    }

    public void selectCategory(String mod, String categoryId)
    {
        int index = new ArrayList<>(BBSMod.getSettings().modules.keySet()).indexOf(mod);

        if (index < 0)
        {
            return;
        }

        this.filter = "";
        this.search.setText("");
        this.settings = BBSMod.getSettings().modules.get(mod);
        this.currentButton = this.icons.getChildren(UIIcon.class).get(index);
        this.category = this.settings.categories.get(categoryId);
        this.refresh();
    }

    private void setFilter(String filter)
    {
        this.filter = filter == null ? "" : filter.trim().toLowerCase();

        this.refresh();
    }

    /** A category shows up when its own title matches the filter, or any option in it does. */
    private boolean matches(ValueGroup category)
    {
        if (this.filter.isEmpty() || this.title(category).toLowerCase().contains(this.filter))
        {
            return true;
        }

        for (BaseValue value : category.getAll())
        {
            if (value.isVisible() && this.matches(value))
            {
                return true;
            }
        }

        return false;
    }

    private boolean matches(BaseValue value)
    {
        return this.filter.isEmpty() || this.title(value).toLowerCase().contains(this.filter);
    }

    private String title(ValueGroup category)
    {
        return L10n.lang(UIValueFactory.getCategoryTitleKey(category)).get();
    }

    private String title(BaseValue value)
    {
        return L10n.lang(UIValueFactory.getValueLabelKey(value)).get();
    }

    public void refresh()
    {
        if (this.settings == null)
        {
            return;
        }

        this.categories.removeAll();

        List<ValueGroup> visible = new ArrayList<>();

        for (ValueGroup category : this.settings.categories.values())
        {
            if (category.isVisible() && this.matches(category))
            {
                visible.add(category);
            }
        }

        if (!visible.contains(this.category))
        {
            this.category = visible.isEmpty() ? null : visible.get(0);
        }

        for (ValueGroup category : visible)
        {
            this.categories.add(new UICategoryButton(category, this.title(category)));
        }

        this.refreshOptions();
        this.resize();
    }

    private void selectCategory(ValueGroup category)
    {
        this.category = category;

        this.refreshOptions();
        this.resize();
    }

    private void refreshOptions()
    {
        this.options.removeAll();

        if (this.category == null)
        {
            return;
        }

        UILabel title = UI.label(L10n.lang(UIValueFactory.getCategoryTitleKey(this.category)));

        title.labelAnchor(0, 0.5F)
            .color(BBSSettings.primaryColor(Colors.A100), false)
            .background(HEADING_BG);
        this.options.add(title);

        for (BaseValue value : this.category.getAll())
        {
            if (!value.isVisible() || !this.matches(value))
            {
                continue;
            }

            if (value == BBSSettings.editorPreviewCustomWidth || value == BBSSettings.editorPreviewCustomHeight)
            {
                if (BBSSettings.editorPreviewSizeMode.get() != 1)
                {
                    continue;
                }
            }
            else if (value == BBSSettings.editorPreviewResolutionScale)
            {
                if (BBSSettings.editorPreviewSizeMode.get() != 2)
                {
                    continue;
                }
            }

            for (UIElement element : UIValueMap.create(value, this))
            {
                this.options.add(element.marginTop(8));
            }
        }
    }

    /**
     * Size sticks across sessions; position deliberately does not. Position is kept in
     * UIOverlay's in memory map, so it survives closing the window but not the game.
     */
    @Override
    protected void onResized()
    {
        BBSSettings.settingsWindowWidth.set(this.getFlex().w.offset);
        BBSSettings.settingsWindowHeight.set(this.getFlex().h.offset);

        Settings bbs = BBSMod.getSettings().modules.get("bbs");

        if (bbs != null)
        {
            bbs.saveLater();
        }
    }

    @Override
    /**
     * Replaces the base panel's glow with plain outlines, one per surface: the window
     * itself, its title bar, the category sidebar and the options pane.
     */
    protected void renderBackground(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int ex = this.area.ex();
        int ey = this.area.ey();

        int panes = BBSSettings.surfaceRecessed();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
            panes = 0x22000000;
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.box(x, y, ex, y + TITLE_H, TITLE_BG);
        context.batcher.box(x, y + TITLE_H, ex, y + TITLE_H + 1, BBSSettings.outlineFor(TITLE_BG));

        this.categories.area.render(context.batcher, panes);
        this.options.area.render(context.batcher, panes);

        this.outline(context, this.categories.area, panes);
        this.outline(context, this.options.area, panes);

        /* The frame sits on the window's own body, a tone above the panes inside it */
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BBSSettings.surfaceDark()));

        this.renderSearch(context);
        this.categoriesFade.render(context, this.categories.area, this.categories.scroll);
        this.optionsFade.render(context, this.options.area, this.options.scroll);

        if (this.close.area.isInside(context))
        {
            this.close.area.render(context.batcher, Colors.RED | Colors.A100);
        }

        if (this.currentButton != null)
        {
            this.currentButton.area.render(context.batcher, BBSSettings.primaryColor(Colors.A100));
        }
    }

    /** Outline a pane, stepping from whatever tone the pane itself was filled with. */
    private void outline(UIContext context, Area area, int surface)
    {
        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), BBSSettings.outlineFor(surface));
    }

    /** The search field's chrome, drawn around both the icon and the text area. */
    private void renderSearch(UIContext context)
    {
        int x = this.search.area.x - SEARCH_ICON_W;
        int y = this.search.area.y;
        int ex = this.search.area.ex();
        int ey = this.search.area.ey();
        int surface = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x, y, ex, ey, surface);
        context.batcher.outline(x, y, ex, ey,
            this.search.isFocused() ? BBSSettings.primaryColor(Colors.A100) : BBSSettings.outlineFor(surface));
        context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), x + 4, (y + ey) / 2, 0F, 0.5F);
    }

    /** One row in the category list. */
    public class UICategoryButton extends UIElement
    {
        private final ValueGroup group;
        private final String label;

        public UICategoryButton(ValueGroup group, String label)
        {
            this.group = group;
            this.label = label;

            this.h(20);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context))
            {
                UISettingsOverlayPanel.this.selectCategory(this.group);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean current = UISettingsOverlayPanel.this.category == this.group;
            boolean hover = this.area.isInside(context);

            if (current)
            {
                int color = BBSSettings.primaryColor.get();

                context.batcher.box(this.area.x, this.area.y, this.area.x + 2, this.area.ey(), Colors.A100 | color);
                context.batcher.gradientHBox(this.area.x + 2, this.area.y, this.area.ex(), this.area.ey(),
                    Colors.A50 | color, color);
            }
            else if (hover)
            {
                this.area.render(context.batcher, Colors.A25);
            }

            int color = current || hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);
            Settings settings = UISettingsOverlayPanel.this.settings;
            /* The table is keyed by bbs category ids, and other modules can reuse those
             * ids for something unrelated, so only bbs may look them up */
            Icon icon = "bbs".equals(settings.getId()) ? CATEGORY_ICONS.get(this.group.getId()) : null;

            if (icon == null)
            {
                icon = settings.icon;
            }

            if (icon != null)
            {
                context.batcher.icon(icon, color, this.area.x + 4, this.area.my(), 0F, 0.5F);
            }

            context.batcher.text(this.label, this.area.x + LABEL_X,
                this.area.my() - context.batcher.getFont().getHeight() / 2, color);

            super.render(context);
        }
    }
}
