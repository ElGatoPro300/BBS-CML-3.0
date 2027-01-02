package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.SettingsPanelEvents;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UISurfaceControl;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.ScrollFade;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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
        CATEGORY_ICONS.put("compatibility", Icons.SAVED);
        CATEGORY_ICONS.put("replays", Icons.PLAYER);
        CATEGORY_ICONS.put("variables", Icons.FOLDER);
        CATEGORY_ICONS.put("timeline_toolbar", Icons.LAYOUT);
        CATEGORY_ICONS.put("model_blocks", Icons.BLOCK);
        CATEGORY_ICONS.put("entity_selectors", Icons.PROPERTIES);
        CATEGORY_ICONS.put("dc", Icons.CURVES);
        CATEGORY_ICONS.put("shader_curves", Icons.GRAPH);
        CATEGORY_ICONS.put("dynamic_lights", Icons.LIGHT);
        CATEGORY_ICONS.put("iris_improvements", Icons.LIGHT);
        CATEGORY_ICONS.put("audio", Icons.SOUND);
        CATEGORY_ICONS.put("cdn", Icons.SERVER);
        CATEGORY_ICONS.put("server", Icons.SERVER);
        CATEGORY_ICONS.put("behaviors", Icons.TIME);
        CATEGORY_ICONS.put("coop", Icons.USER);
        CATEGORY_ICONS.put("mcp", Icons.CODE);
        CATEGORY_ICONS.put("developer", Icons.WRENCH);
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

    public UITextbox search;
    public UIScrollView categories;
    public UIScrollView options;

    private final ScrollFade categoriesFade = new ScrollFade();
    private final ScrollFade optionsFade = new ScrollFade();
    private final Set<String> collapsedGroups = new HashSet<>();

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

        this.selectCategory("bbs", "appearance");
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

        if ("bbs".equals(mod))
        {
            this.collapsedGroups.remove(SettingsOrganization.groupIdForCategory(categoryId));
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

    /** A category shows up when its title, any subcategory title, or any visible option matches. */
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

        if ("bbs".equals(this.settings.getId()))
        {
            for (SettingsOrganization.Subcategory sub : SettingsOrganization.getSubcategories(category.getId()))
            {
                if (sub.title().get().toLowerCase().contains(this.filter))
                {
                    return true;
                }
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

        if ("bbs".equals(this.settings.getId()))
        {
            this.populateGroupedSidebar(visible);
        }
        else
        {
            for (ValueGroup category : visible)
            {
                this.categories.add(new UICategoryButton(category, this.title(category), false));
            }
        }

        this.refreshOptions();
        this.resize();
    }

    private void populateGroupedSidebar(List<ValueGroup> visible)
    {
        Map<String, ValueGroup> byId = new LinkedHashMap<>();

        for (ValueGroup group : visible)
        {
            byId.put(group.getId(), group);
        }

        Set<String> assigned = new HashSet<>();

        for (SettingsOrganization.SidebarGroup group : SettingsOrganization.SIDEBAR_GROUPS)
        {
            List<ValueGroup> groupCategories = new ArrayList<>();

            for (String categoryId : group.categoryIds())
            {
                ValueGroup matched = byId.get(categoryId);

                if (matched != null)
                {
                    groupCategories.add(matched);
                    assigned.add(categoryId);
                }
            }

            this.appendSidebarGroup(group, groupCategories);
        }

        List<ValueGroup> ungrouped = new ArrayList<>();

        for (ValueGroup group : visible)
        {
            if (!assigned.contains(group.getId()))
            {
                ungrouped.add(group);
            }
        }

        this.appendSidebarGroup(SettingsOrganization.OTHER_GROUP, ungrouped);
    }

    private void appendSidebarGroup(SettingsOrganization.SidebarGroup group, List<ValueGroup> groupCategories)
    {
        if (groupCategories.isEmpty())
        {
            return;
        }

        boolean collapsed = this.filter.isEmpty() && this.collapsedGroups.contains(group.id());

        this.categories.add(new UISidebarGroupHeader(group, collapsed));

        if (!collapsed)
        {
            for (ValueGroup cat : groupCategories)
            {
                this.categories.add(new UICategoryButton(cat, this.title(cat), true));
            }
        }
    }

    private void selectCategory(ValueGroup category)
    {
        this.category = category;

        this.refreshOptions();
        this.resize();
    }

    private void refreshOptions()
    {
        SettingsPanelEvents.Options options = this.category == null || this.settings == null
            ? null
            : new SettingsPanelEvents.Options(this.settings, this.category, this.options, this.filter, this::refresh);

        if (options != null)
        {
            SettingsPanelEvents.BEFORE_OPTIONS.invoker().onOptions(options);
        }

        this.buildOptions();

        if (options != null)
        {
            SettingsPanelEvents.AFTER_OPTIONS.invoker().onOptions(options);
        }
    }

    private void buildOptions()
    {
        this.options.removeAll();

        if (this.category == null)
        {
            return;
        }

        IKey categoryTitle = L10n.lang(UIValueFactory.getCategoryTitleKey(this.category));
        UIElement titleBanner = this.createCategoryHeader(categoryTitle);

        this.options.add(titleBanner);
        this.options.add(new UIText(() ->
            StorageSettingsUI.failed() ? UIKeys.STORAGE_SAVE_FAILED.get() : "").updates());

        if ("bbs".equals(this.settings.getId()) && "background".equals(this.category.getId()))
        {
            this.options.add(new UIBackgroundPreviewCard().marginTop(6));
        }

        boolean categoryTitleMatches = this.filter.isEmpty()
            || this.title(this.category).toLowerCase().contains(this.filter);

        List<SettingsOrganization.Subcategory> subcategories = "bbs".equals(this.settings.getId())
            ? SettingsOrganization.getSubcategories(this.category.getId())
            : List.of();

        if (subcategories.isEmpty())
        {
            this.addFlatOptions(this.category.getAll(), categoryTitleMatches);

            return;
        }

        this.addGroupedOptions(subcategories, categoryTitleMatches);
    }

    private void addFlatOptions(Collection<BaseValue> values, boolean showAllInCategory)
    {
        for (BaseValue value : values)
        {
            if (!this.shouldDisplayValue(value) || (!showAllInCategory && !this.matches(value)))
            {
                continue;
            }

            for (UIElement element : UIValueMap.create(value, this))
            {
                StorageSettingsUI.scope(element, this.settings, value, this::refresh);
                this.options.add(element.marginTop(8));
            }
        }
    }

    private void addGroupedOptions(List<SettingsOrganization.Subcategory> subcategories, boolean categoryTitleMatches)
    {
        Map<String, BaseValue> byId = new LinkedHashMap<>();

        for (BaseValue value : this.category.getAll())
        {
            byId.put(value.getId(), value);
        }

        Set<String> placed = new HashSet<>();
        int sectionIndex = 0;

        for (SettingsOrganization.Subcategory sub : subcategories)
        {
            boolean subMatches = categoryTitleMatches
                || (!this.filter.isEmpty() && sub.title().get().toLowerCase().contains(this.filter));
            List<BaseValue> sectionValues = new ArrayList<>();

            for (String valueId : sub.valueIds())
            {
                BaseValue value = byId.get(valueId);

                if (value == null)
                {
                    continue;
                }

                placed.add(valueId);

                if (this.shouldDisplayValue(value) && (subMatches || this.matches(value)))
                {
                    sectionValues.add(value);
                }
            }

            if (!sectionValues.isEmpty())
            {
                int accent = SettingsOrganization.accentColor(sectionIndex++, BBSSettings.primaryColor(Colors.A100));

                this.appendOptionSection(sub.id(), sub.title(), accent, sectionValues);
            }
        }

        List<BaseValue> remaining = new ArrayList<>();

        for (BaseValue value : this.category.getAll())
        {
            if (!placed.contains(value.getId()) && this.shouldDisplayValue(value)
                && (categoryTitleMatches || this.matches(value)))
            {
                remaining.add(value);
            }
        }

        if (!remaining.isEmpty())
        {
            int accent = SettingsOrganization.accentColor(sectionIndex, BBSSettings.primaryColor(Colors.A100));

            this.appendOptionSection("other", UIKeys.CONFIG_SUB_OTHER, accent, remaining);
        }
    }

    private UIElement createCategoryHeader(IKey titleKey)
    {
        UIElement header = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int x = this.area.x;
                int y = this.area.y;
                int ex = this.area.ex();
                int ey = this.area.ey();
                int accent = BBSSettings.primaryColor(Colors.A100);
                FontRenderer font = context.batcher.getFont();

                context.batcher.box(x, y, ex, ey, 0x26000000);
                context.batcher.gradientHBox(x, y, ex, ey, Colors.setA(accent, 0.28F), Colors.setA(accent, 0.04F));
                context.batcher.box(x, y, x + 3, ey, accent);
                context.batcher.outline(x, y, ex, ey, Colors.setA(Colors.WHITE, 0.08F));

                String text = font.limitToWidth(titleKey.get(), Math.max(8, this.area.w - 16));

                context.batcher.textShadow(text, x + 10, this.area.my(font.getHeight()), Colors.WHITE);

                super.render(context);
            }
        };

        header.h(22);

        return header;
    }

    private void appendOptionSection(String subId, IKey title, int accentColor, List<BaseValue> values)
    {
        if (values.isEmpty())
        {
            return;
        }

        UISection section = new UISection(title).accent(accentColor, values.size());

        if (this.filter.isEmpty())
        {
            section.stateId("settings." + this.category.getId() + "." + subId);
        }

        for (BaseValue value : values)
        {
            for (UIElement element : UIValueMap.create(value, this))
            {
                StorageSettingsUI.scope(element, this.settings, value, this::refresh);
                section.addFields(element);
            }
        }

        this.options.add(section.marginTop(6));
    }

    private boolean shouldDisplayValue(BaseValue value)
    {
        if (!value.isVisible())
        {
            return false;
        }

        if (value == BBSSettings.editorPreviewCustomWidth || value == BBSSettings.editorPreviewCustomHeight)
        {
            return BBSSettings.editorPreviewSizeMode.get() == 1;
        }
        else if (value == BBSSettings.editorPreviewResolutionScale)
        {
            return BBSSettings.editorPreviewSizeMode.get() == 2;
        }

        return true;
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

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.isInsideSearchIcon(context))
        {
            context.focus(this.search);
            this.search.textbox.moveCursorToEnd();

            return true;
        }

        return super.subMouseClicked(context);
    }

    private boolean isInsideSearchIcon(UIContext context)
    {
        int x = this.search.area.x - SEARCH_ICON_W;
        int y = this.search.area.y;

        return context.mouseX >= x && context.mouseX < this.search.area.x
            && context.mouseY >= y && context.mouseY < this.search.area.ey();
    }

    /** The search field's chrome, drawn around both the icon and the text area. */
    private void renderSearch(UIContext context)
    {
        int x = this.search.area.x - SEARCH_ICON_W;
        int y = this.search.area.y;
        int ex = this.search.area.ex();
        int ey = this.search.area.ey();
        boolean hover = this.search.area.isInside(context) || this.isInsideSearchIcon(context);

        UISurfaceControl.renderInput(context, x, y, ex, ey, this.search.isFocused(), hover, true);
        context.batcher.icon(Icons.SEARCH, Colors.setA(Colors.WHITE, 0.5F), x + 4, (y + ey) / 2, 0F, 0.5F);
    }

    /** Collapsible sidebar group header for BBS settings categories. */
    public class UISidebarGroupHeader extends UIElement
    {
        private final SettingsOrganization.SidebarGroup group;
        private final boolean collapsed;

        public UISidebarGroupHeader(SettingsOrganization.SidebarGroup group, boolean collapsed)
        {
            this.group = group;
            this.collapsed = collapsed;

            this.h(18);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && UISettingsOverlayPanel.this.filter.isEmpty())
            {
                if (UISettingsOverlayPanel.this.collapsedGroups.contains(this.group.id()))
                {
                    UISettingsOverlayPanel.this.collapsedGroups.remove(this.group.id());
                }
                else
                {
                    UISettingsOverlayPanel.this.collapsedGroups.add(this.group.id());
                }

                UISettingsOverlayPanel.this.refresh();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            FontRenderer font = context.batcher.getFont();
            int accent = BBSSettings.primaryColor(Colors.A100);

            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), hover ? 0x30000000 : 0x1E000000);
            context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), 0x12FFFFFF);

            Icon chevron = this.collapsed ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW;
            int chevronX = this.area.ex() - chevron.w - 2;
            int chevronY = this.area.my() - chevron.h / 2;

            context.batcher.icon(chevron, hover ? Colors.WHITE : 0xFFBBBBBB, chevronX, chevronY);

            int textX = this.area.x + 5;
            String title = font.limitToWidth(this.group.title().get(), Math.max(8, chevronX - textX - 4));
            int textColor = hover ? Colors.WHITE : Colors.interpolate(accent, Colors.WHITE, 0.45F);

            context.batcher.text(title, textX, this.area.my(font.getHeight()), textColor, true);

            super.render(context);
        }
    }

    /** One row in the category list. */
    public class UICategoryButton extends UIElement
    {
        private final ValueGroup group;
        private final String label;
        private final boolean indented;

        public UICategoryButton(ValueGroup group, String label, boolean indented)
        {
            this.group = group;
            this.label = label;
            this.indented = indented;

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
                icon = settings.getCategoryIcon(this.group.getId());
            }

            if (icon == null)
            {
                icon = settings.icon;
            }

            int iconOffset = this.indented ? 8 : 4;
            int textOffset = this.indented ? LABEL_X + 4 : LABEL_X;

            if (icon != null)
            {
                context.batcher.icon(icon, color, this.area.x + iconOffset, this.area.my(), 0F, 0.5F);
            }

            FontRenderer font = context.batcher.getFont();
            int textX = this.area.x + textOffset;
            String text = font.limitToWidth(this.label, Math.max(8, this.area.ex() - textX - 4));

            context.batcher.text(text, textX, this.area.my() - font.getHeight() / 2, color);

            super.render(context);
        }
    }
}
