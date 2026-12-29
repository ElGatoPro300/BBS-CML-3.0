package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.misc.CurveClip;
import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.iris.ShaderCurves;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;
import mchorse.bbs_mod.utils.shaders.ShaderMenu.Cell;
import mchorse.bbs_mod.utils.shaders.ShaderMenu.CellKind;
import mchorse.bbs_mod.utils.shaders.ShaderMenu.Screen;
import mchorse.bbs_mod.utils.shaders.ShaderMenu.SearchResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * CML 3.0 visual shader curve picker mirroring the active Iris shader pack's menu hierarchy
 * (screens, submenus, columns, and translated short names), with global search, world-curve
 * quick cards, and instant multi-add highlighting.
 */
public final class UIShaderCurvePickerOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int GAP = 6;
    private static final int TAB_H = 22;
    private static final int NAV_H = 22;
    static final int CARD_H = 34;
    static final int ADDED_COLOR = 0xff3fd477;
    private static final int REMOVE_COLOR = 0xffe85d5d;

    private enum Tab
    {
        SHADER,
        CATEGORIES,
        WORLD
    }

    private final ShaderMenu menu;
    private final Map<String, String> rawLang;
    private final ShaderCurveCategoryBrowser categoryBrowser;
    private final Set<String> addedKeys = new HashSet<>();
    private final Consumer<String> callback;
    private final Consumer<String> onRemove;
    private final Runnable onOpenClassic;

    private final UITabStrip tabs;
    private final UIElement statsBadge;
    private final UIElement navBar;
    private final UIIcon backButton;
    private final UILabel breadcrumbLabel;
    private final UITextbox search;
    private final UIIcon onlyCurvableButton;
    private final UIScrollView gridScroll;
    private final UILabel emptyLabel;

    private final Deque<String> screenStack = new ArrayDeque<>();
    private Tab activeTab = Tab.SHADER;
    private boolean onlyCurvable;

    public UIShaderCurvePickerOverlayPanel(
        ShaderMenu menu,
        Map<String, String> rawLang,
        List<String> existing,
        Consumer<String> callback,
        Consumer<String> onRemove,
        Runnable onOpenClassic
    )
    {
        super(UIKeys.CURVE_PICKER_TITLE);

        this.resizable(520, 340);

        this.menu = menu;
        this.rawLang = rawLang;
        this.categoryBrowser = new ShaderCurveCategoryBrowser(this, menu, rawLang);
        this.callback = callback;
        this.onRemove = onRemove;
        this.onOpenClassic = onOpenClassic;

        if (existing != null)
        {
            this.addedKeys.addAll(existing);
        }

        UIIcon classicIcon = new UIIcon(Icons.LIST, (b) ->
        {
            this.close();

            if (this.onOpenClassic != null)
            {
                this.onOpenClassic.run();
            }
        });
        classicIcon.tooltip(UIKeys.CURVE_PICKER_CLASSIC_LIST, Direction.BOTTOM);
        this.icons.addBefore(this.close, classicIcon);
        this.icons.resize();

        /* Top tab bar + curvable summary pill */
        UIElement topBar = new UIElement();
        topBar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(TAB_H);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(topBar).xy(0, 0).w(1F, -150).h(TAB_H);

        this.statsBadge = new StatsBadge();
        this.statsBadge.relative(topBar).x(1F, -146).y(0).wh(146, TAB_H);

        topBar.add(this.tabs, this.statsBadge);

        /* Navigation & search bar for shader tab */
        this.navBar = new UIElement();
        this.navBar.relative(this.content).xy(PADDING, PADDING + TAB_H + GAP).w(1F, -PADDING * 2).h(NAV_H);

        this.backButton = new UIIcon(Icons.ARROW_LEFT, (b) -> this.goBack());
        this.backButton.tooltip(UIKeys.TEXTURES_BROWSER_BACK, Direction.BOTTOM);
        this.backButton.relative(this.navBar).xy(0, 1).wh(20, 20);

        this.breadcrumbLabel = UI.label(IKey.EMPTY).labelAnchor(0F, 0.5F).color(Colors.WHITE);
        this.breadcrumbLabel.relative(this.navBar).xy(24, 0).w(1F, -206).h(NAV_H);

        this.search = new UITextbox(100, (t) -> this.rebuildGrid());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(this.navBar).x(1F, -176).y(1).wh(150, 20);

        this.onlyCurvableButton = new UIIcon(Icons.FILTER, (b) ->
        {
            this.onlyCurvable = !this.onlyCurvable;
            this.updateFilterIcon();
            this.rebuildGrid();
        });
        this.onlyCurvableButton.tooltip(UIKeys.CURVE_PICKER_ONLY_ANIMATABLE, Direction.LEFT);
        this.onlyCurvableButton.relative(this.navBar).x(1F, -22).y(1).wh(20, 20);

        this.navBar.add(this.backButton, this.breadcrumbLabel, this.search, this.onlyCurvableButton);

        this.gridScroll = new UIScrollView();
        this.gridScroll.column(GAP).vertical().stretch().scroll().padding(6);
        this.gridScroll.scroll.scrollSpeed = CARD_H * 2;

        this.emptyLabel = UI.label(UIKeys.CURVE_PICKER_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.gridScroll).xy(10, 0).w(1F, -20).h(1F);

        this.content.add(topBar, this.navBar, this.gridScroll, this.emptyLabel);

        this.screenStack.push(ShaderMenu.MAIN_SCREEN);
        this.updateFilterIcon();
        this.applyTabLayout();
        this.rebuildGrid();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.search);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        this.renderPane(context, this.gridScroll.area.x, this.gridScroll.area.y, this.gridScroll.area.ex(), this.gridScroll.area.ey());

        if (this.navBar.isVisible())
        {
            this.renderField(context, this.search.area, this.search.isFocused());
        }
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.addTab(this.createTabButton(Tab.SHADER, Icons.MATERIAL, UIKeys.CURVE_PICKER_TAB_SHADER));
        strip.addTab(this.createTabButton(Tab.CATEGORIES, Icons.FOLDER, UIKeys.CURVE_PICKER_TAB_CATEGORIES));
        strip.addTab(this.createTabButton(Tab.WORLD, Icons.GLOBE, UIKeys.CURVE_PICKER_TAB_WORLD));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) ->
        {
            if (this.activeTab != tab)
            {
                this.activeTab = tab;
                this.applyTabLayout();
                this.rebuildGrid();
            }
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = UIShaderCurvePickerOverlayPanel.this.activeTab == tab;
                boolean hover = this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = active ? Colors.setA(primary, 0.34F) : (hover ? 0x2cffffff : 0x1c000000);

                this.area.render(context.batcher, bg);

                if (active)
                {
                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), primary);
                }

                FontRenderer font = context.batcher.getFont();
                String text = this.label.get();
                int totalW = 16 + 4 + font.getWidth(text);
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, active ? Colors.WHITE : Colors.LIGHTEST_GRAY, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - font.getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        button.h(TAB_H);

        return button;
    }

    private void applyTabLayout()
    {
        boolean showNav = this.activeTab == Tab.SHADER || this.activeTab == Tab.CATEGORIES;
        boolean showFilter = this.activeTab == Tab.SHADER;

        this.navBar.setVisible(showNav);
        this.onlyCurvableButton.setVisible(showFilter);

        if (showFilter)
        {
            this.breadcrumbLabel.relative(this.navBar).xy(24, 0).w(1F, -206).h(NAV_H);
            this.search.relative(this.navBar).x(1F, -176).y(1).wh(150, 20);
        }
        else
        {
            this.breadcrumbLabel.relative(this.navBar).xy(24, 0).w(1F, -182).h(NAV_H);
            this.search.relative(this.navBar).x(1F, -152).y(1).wh(150, 20);
        }

        int gridTop = showNav ? (PADDING + TAB_H + GAP + NAV_H + GAP) : (PADDING + TAB_H + GAP);

        this.gridScroll.relative(this.content).xy(PADDING, gridTop).w(1F, -PADDING * 2).h(1F, -(gridTop + PADDING));
        this.resize();
    }

    private void updateFilterIcon()
    {
        this.onlyCurvableButton.iconColor(this.onlyCurvable ? (Colors.A100 | BBSSettings.primaryColor.get()) : Colors.LIGHTER_GRAY);
    }

    void refreshFromBrowser()
    {
        this.rebuildGrid();
    }

    UIElement createOptionCard(String optionId, String title, String subtitle, String value, boolean curvable)
    {
        return new OptionCard(optionId, title, subtitle, value, curvable);
    }

    private void goBack()
    {
        if (this.activeTab == Tab.CATEGORIES)
        {
            if (this.categoryBrowser.goBack())
            {
                this.rebuildGrid();
            }

            return;
        }

        if (this.screenStack.size() > 1)
        {
            this.screenStack.pop();
            this.rebuildGrid();
        }
    }

    private void openScreen(String screenId)
    {
        if (screenId == null || screenId.isEmpty())
        {
            return;
        }

        this.screenStack.push(screenId);
        this.rebuildGrid();
    }

    private void updateBreadcrumb()
    {
        if (this.activeTab == Tab.CATEGORIES)
        {
            this.backButton.setEnabled(this.categoryBrowser.canGoBack());
            this.breadcrumbLabel.label = IKey.constant(this.categoryBrowser.getBreadcrumb());

            return;
        }

        this.backButton.setEnabled(this.screenStack.size() > 1);

        List<String> parts = new ArrayList<>();
        List<String> stack = new ArrayList<>(this.screenStack);

        for (int i = stack.size() - 1; i >= 0; i--)
        {
            String id = stack.get(i);

            if (ShaderMenu.MAIN_SCREEN.equals(id))
            {
                parts.add(this.menu.packName.isEmpty() ? UIKeys.CURVE_PICKER_MAIN_SCREEN.get() : this.menu.packName);
            }
            else
            {
                parts.add(ShaderMenu.translateScreen(id, this.rawLang));
            }
        }

        this.breadcrumbLabel.label = IKey.constant(String.join("  ›  ", parts));
    }

    private void rebuildGrid()
    {
        this.gridScroll.removeAll();
        this.gridScroll.scroll.setScroll(0D);

        if (this.activeTab == Tab.WORLD)
        {
            this.populateWorldCurves();
            this.emptyLabel.setVisible(false);
            this.gridScroll.resize();

            return;
        }

        this.updateBreadcrumb();

        String query = this.search.getText();

        if (this.activeTab == Tab.CATEGORIES)
        {
            int rendered = this.categoryBrowser.populate(query, this::addGridRow);

            this.emptyLabel.setVisible(rendered == 0);
            this.gridScroll.resize();

            return;
        }

        if (query != null && !query.trim().isEmpty())
        {
            this.populateSearchResults(query);
            this.gridScroll.resize();

            return;
        }

        String currentId = this.screenStack.peek();
        Screen screen = this.menu.getScreen(currentId);
        int columns = Math.min(3, Math.max(1, screen.columns));
        List<UIElement> pendingRow = new ArrayList<>();
        int renderedCards = 0;

        for (Cell cell : screen.cells)
        {
            if (this.onlyCurvable)
            {
                if (cell.kind == CellKind.EMPTY || cell.kind == CellKind.PROFILE)
                {
                    continue;
                }

                if (cell.kind == CellKind.OPTION && !cell.curvable)
                {
                    continue;
                }

                if (cell.kind == CellKind.LINK && this.menu.countCurvableInScreen(cell.targetScreenId) == 0)
                {
                    continue;
                }
            }

            pendingRow.add(this.createCellWidget(cell));
            renderedCards += 1;

            if (pendingRow.size() == columns)
            {
                this.addGridRow(pendingRow, columns);
                pendingRow.clear();
            }
        }

        if (!pendingRow.isEmpty())
        {
            this.addGridRow(pendingRow, columns);
        }

        this.emptyLabel.setVisible(renderedCards == 0);
        this.gridScroll.resize();
    }

    private void populateSearchResults(String query)
    {
        List<SearchResult> results = this.menu.searchOptions(query, this.rawLang, this.onlyCurvable);
        List<UIElement> pendingRow = new ArrayList<>();

        for (SearchResult result : results)
        {
            String subtitle = result.screenId.isEmpty()
                ? result.optionId
                : ShaderMenu.translateScreen(result.screenId, this.rawLang) + " · " + result.optionId;
            String value = ShaderMenu.formatOptionValue(result.optionId, result.currentValue, this.rawLang);

            pendingRow.add(new OptionCard(result.optionId, result.label, subtitle, value, result.curvable));

            if (pendingRow.size() == 2)
            {
                this.addGridRow(pendingRow, 2);
                pendingRow.clear();
            }
        }

        if (!pendingRow.isEmpty())
        {
            this.addGridRow(pendingRow, 2);
        }

        this.emptyLabel.setVisible(results.isEmpty());
    }

    private void populateWorldCurves()
    {
        List<UIElement> cards = new ArrayList<>();

        cards.add(new WorldCurveCard(ShaderCurves.BRIGHTNESS, UIKeys.CAMERA_PANELS_CURVES_BRIGHTNESS));
        cards.add(new WorldCurveCard(ShaderCurves.SUN_ROTATION, UIKeys.CAMERA_PANELS_CURVES_SUN_ROTATION));
        cards.add(new WorldCurveCard(CurveClip.SUN_PATH_ROTATION, UIKeys.WORLD_SUN_PATH_ROTATION));
        cards.add(new WorldCurveCard(ShaderCurves.WEATHER, UIKeys.CAMERA_PANELS_CURVES_WEATHER));
        cards.add(new WorldCurveCard(CurveClip.CHROMA_SKY, UIKeys.CHROMA_SKY_TITLE));

        for (String id : SkyCurves.getIds())
        {
            cards.add(new WorldCurveCard(id, CurveClipTrackCatalog.getSkyTitle(id)));
        }

        List<UIElement> pending = new ArrayList<>();

        for (UIElement card : cards)
        {
            pending.add(card);

            if (pending.size() == 2)
            {
                this.addGridRow(pending, 2);
                pending.clear();
            }
        }

        if (!pending.isEmpty())
        {
            this.addGridRow(pending, 2);
        }
    }

    private void addGridRow(List<UIElement> items, int columns)
    {
        UIElement row = new UIElement();

        row.row(GAP).height(CARD_H);

        for (UIElement item : items)
        {
            row.add(item);
        }

        while (items.size() < columns)
        {
            UIElement spacer = new UIElement();

            spacer.h(CARD_H);
            row.add(spacer);
            items.add(spacer);
        }

        this.gridScroll.add(row);
    }

    private UIElement createCellWidget(Cell cell)
    {
        if (cell.kind == CellKind.LINK)
        {
            return new LinkCard(cell.targetScreenId);
        }

        if (cell.kind == CellKind.OPTION)
        {
            String label = ShaderMenu.translateOption(cell.optionId, this.rawLang);
            String value = ShaderMenu.formatOptionValue(cell.optionId, cell.currentValue, this.rawLang);

            return new OptionCard(cell.optionId, label, cell.optionId, value, cell.curvable);
        }

        if (cell.kind == CellKind.PROFILE)
        {
            return new ProfileCard(cell.profileName);
        }

        UIElement spacer = new UIElement();

        spacer.h(CARD_H);

        return spacer;
    }

    private boolean isShaderOptionAdded(String optionId)
    {
        return this.addedKeys.contains(optionId) || this.addedKeys.contains(CurveClip.SHADER_CURVES_PREFIX + optionId);
    }

    private boolean isWorldCurveAdded(String key)
    {
        if (CurveClip.CHROMA_SKY.equals(key))
        {
            return this.addedKeys.containsAll(List.of(
                CurveClip.CHROMA_SKY_ENABLED,
                CurveClip.CHROMA_SKY_COLOR,
                CurveClip.CHROMA_SKY_TERRAIN,
                CurveClip.CHROMA_SKY_CLOUDS,
                CurveClip.CHROMA_SKY_BILLBOARD
            ));
        }

        return this.addedKeys.contains(key);
    }

    private void toggleCurve(String curveKey, String rawOptionId)
    {
        if (CurveClip.CHROMA_SKY.equals(curveKey))
        {
            if (this.isWorldCurveAdded(curveKey))
            {
                if (this.onRemove == null)
                {
                    return;
                }

                this.addedKeys.remove(CurveClip.CHROMA_SKY_ENABLED);
                this.addedKeys.remove(CurveClip.CHROMA_SKY_COLOR);
                this.addedKeys.remove(CurveClip.CHROMA_SKY_TERRAIN);
                this.addedKeys.remove(CurveClip.CHROMA_SKY_CLOUDS);
                this.addedKeys.remove(CurveClip.CHROMA_SKY_BILLBOARD);
                UIUtils.playClick();
                this.onRemove.accept(curveKey);

                return;
            }

            this.addedKeys.add(CurveClip.CHROMA_SKY_ENABLED);
            this.addedKeys.add(CurveClip.CHROMA_SKY_COLOR);
            this.addedKeys.add(CurveClip.CHROMA_SKY_TERRAIN);
            this.addedKeys.add(CurveClip.CHROMA_SKY_CLOUDS);
            this.addedKeys.add(CurveClip.CHROMA_SKY_BILLBOARD);
        }
        else
        {
            boolean alreadyAdded = this.addedKeys.contains(curveKey)
                || (rawOptionId != null && this.addedKeys.contains(rawOptionId));

            if (alreadyAdded)
            {
                if (this.onRemove == null)
                {
                    return;
                }

                this.addedKeys.remove(curveKey);

                if (rawOptionId != null && !rawOptionId.isEmpty())
                {
                    this.addedKeys.remove(rawOptionId);
                }

                UIUtils.playClick();
                this.onRemove.accept(curveKey);

                return;
            }

            this.addedKeys.add(curveKey);

            if (rawOptionId != null && !rawOptionId.isEmpty())
            {
                this.addedKeys.add(rawOptionId);
            }
        }

        UIUtils.playClick();

        if (this.callback != null)
        {
            this.callback.accept(curveKey);
        }
    }

    private final class StatsBadge extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String text = UIKeys.CURVE_PICKER_ANIMATABLE_COUNT.format(UIShaderCurvePickerOverlayPanel.this.menu.totalCurvableCount()).get();
            int pillW = font.getWidth(text) + 12;
            int x = this.area.ex() - pillW;
            int y = this.area.my() - 7;

            context.batcher.box(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.22F));
            context.batcher.outline(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.65F));
            context.batcher.textShadow(text, x + 6, y + (14 - font.getHeight()) / 2, Colors.WHITE);
        }
    }

    private final class LinkCard extends UIElement
    {
        private final String targetScreenId;
        private final String title;
        private final int curvableCount;

        private LinkCard(String targetScreenId)
        {
            this.targetScreenId = targetScreenId;
            this.title = ShaderMenu.translateScreen(targetScreenId, UIShaderCurvePickerOverlayPanel.this.rawLang);
            this.curvableCount = UIShaderCurvePickerOverlayPanel.this.menu.countCurvableInScreen(targetScreenId);
            this.h(CARD_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIUtils.playClick();
                UIShaderCurvePickerOverlayPanel.this.openScreen(this.targetScreenId);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            int primary = Colors.A100 | BBSSettings.primaryColor.get();
            int bg = hover ? 0x34ffffff : 0x24000000;
            int border = hover ? Colors.setA(primary, 0.85F) : 0x35ffffff;

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), this.curvableCount > 0 ? primary : Colors.GRAY);

            FontRenderer font = context.batcher.getFont();
            int iconY = this.area.my() - 8;

            context.batcher.icon(Icons.FOLDER, hover ? Colors.WHITE : Colors.LIGHTER_GRAY, this.area.x + 8, iconY);

            String countStr = String.valueOf(this.curvableCount);
            int badgeW = font.getWidth(countStr) + 8;
            int chevronX = this.area.ex() - 14;
            int badgeX = chevronX - badgeW - 4;
            int textX = this.area.x + 28;
            int maxW = Math.max(20, badgeX - textX - 6);

            context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.my() - font.getHeight() / 2, Colors.WHITE);

            if (this.curvableCount > 0)
            {
                context.batcher.box(badgeX, this.area.my() - 6, badgeX + badgeW, this.area.my() + 7, Colors.setA(ADDED_COLOR, 0.22F));
                context.batcher.textShadow(countStr, badgeX + 4, this.area.my() - font.getHeight() / 2, ADDED_COLOR);
            }

            context.batcher.textShadow("›", chevronX, this.area.my() - font.getHeight() / 2, Colors.LIGHTER_GRAY);
        }
    }

    private final class OptionCard extends UIElement
    {
        private final String optionId;
        private final String label;
        private final String subtitle;
        private final String value;
        private final boolean curvable;

        private OptionCard(String optionId, String label, String subtitle, String value, boolean curvable)
        {
            this.optionId = optionId;
            this.label = label;
            this.subtitle = subtitle;
            this.value = value;
            this.curvable = curvable;
            this.h(CARD_H);

            if (!curvable)
            {
                this.tooltip(UIKeys.CURVE_PICKER_NOT_ANIMATABLE, Direction.TOP);
            }
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.curvable && this.area.isInside(context) && context.mouseButton == 0)
            {
                UIShaderCurvePickerOverlayPanel.this.toggleCurve(CurveClip.SHADER_CURVES_PREFIX + this.optionId, this.optionId);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean added = UIShaderCurvePickerOverlayPanel.this.isShaderOptionAdded(this.optionId);
            boolean hover = this.curvable && this.area.isInside(context);
            boolean hoverRemove = added && hover && UIShaderCurvePickerOverlayPanel.this.onRemove != null;
            int primary = Colors.A100 | BBSSettings.primaryColor.get();

            int bg;
            int border;

            if (hoverRemove)
            {
                bg = Colors.setA(REMOVE_COLOR, 0.24F);
                border = Colors.setA(REMOVE_COLOR, 0.90F);
            }
            else if (added)
            {
                bg = Colors.setA(ADDED_COLOR, 0.20F);
                border = Colors.setA(ADDED_COLOR, 0.85F);
            }
            else if (!this.curvable)
            {
                bg = 0x16000000;
                border = 0x1cffffff;
            }
            else if (hover)
            {
                bg = Colors.setA(primary, 0.26F);
                border = Colors.setA(primary, 0.85F);
            }
            else
            {
                bg = 0x22000000;
                border = 0x30ffffff;
            }

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

            if (added)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), hoverRemove ? REMOVE_COLOR : ADDED_COLOR);
            }

            FontRenderer font = context.batcher.getFont();
            int rightReserve = 8;

            if (added)
            {
                context.batcher.icon(hoverRemove ? Icons.REMOVE : Icons.CHECKMARK, hoverRemove ? REMOVE_COLOR : ADDED_COLOR, this.area.ex() - 20, this.area.my() - 8);
                rightReserve = 24;
            }
            else if (!this.value.isEmpty())
            {
                String valText = font.limitToWidth(this.value, Math.max(24, this.area.w / 3));
                int valW = font.getWidth(valText);

                context.batcher.textShadow(valText, this.area.ex() - valW - 8, this.area.y + 6, this.curvable ? Colors.LIGHTER_GRAY : Colors.GRAY);
                rightReserve = valW + 14;
            }

            int textX = this.area.x + 8;
            int maxTitleW = Math.max(20, this.area.w - 8 - rightReserve);
            int maxSubW = Math.max(20, this.area.w - 16 - (added ? 18 : 0));

            context.batcher.textShadow(
                font.limitToWidth(this.label, maxTitleW),
                textX,
                this.area.y + 5,
                hoverRemove ? 0xffffa6a6 : (added ? 0xff9dffb5 : (this.curvable ? Colors.WHITE : Colors.GRAY))
            );
            context.batcher.textShadow(
                font.limitToWidth(this.subtitle, maxSubW),
                textX,
                this.area.y + 18,
                this.curvable ? Colors.LIGHTEST_GRAY : 0xff5e6673
            );
        }
    }

    private final class WorldCurveCard extends UIElement
    {
        private final String curveKey;
        private final IKey label;

        private WorldCurveCard(String curveKey, IKey label)
        {
            this.curveKey = curveKey;
            this.label = label;
            this.h(CARD_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIShaderCurvePickerOverlayPanel.this.toggleCurve(this.curveKey, null);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean added = UIShaderCurvePickerOverlayPanel.this.isWorldCurveAdded(this.curveKey);
            boolean hover = this.area.isInside(context);
            boolean hoverRemove = added && hover && UIShaderCurvePickerOverlayPanel.this.onRemove != null;
            int primary = Colors.A100 | BBSSettings.primaryColor.get();
            int bg = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.24F)
                : (added ? Colors.setA(ADDED_COLOR, 0.20F) : (hover ? Colors.setA(primary, 0.26F) : 0x22000000));
            int border = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.90F)
                : (added ? Colors.setA(ADDED_COLOR, 0.85F) : (hover ? Colors.setA(primary, 0.85F) : 0x30ffffff));

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

            if (added)
            {
                int stateColor = hoverRemove ? REMOVE_COLOR : ADDED_COLOR;

                context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), stateColor);
                context.batcher.icon(hoverRemove ? Icons.REMOVE : Icons.CHECKMARK, stateColor, this.area.ex() - 20, this.area.my() - 8);
            }

            FontRenderer font = context.batcher.getFont();
            int textX = this.area.x + 10;
            int maxW = Math.max(20, this.area.w - (added ? 36 : 18));

            context.batcher.textShadow(font.limitToWidth(this.label.get(), maxW), textX, this.area.y + 5, hoverRemove ? 0xffffa6a6 : (added ? 0xff9dffb5 : Colors.WHITE));
            context.batcher.textShadow(font.limitToWidth(this.curveKey, maxW), textX, this.area.y + 18, Colors.LIGHTEST_GRAY);
        }
    }

    private static final class ProfileCard extends UIElement
    {
        private final String profileName;

        private ProfileCard(String profileName)
        {
            this.profileName = profileName == null ? "" : profileName;
            this.h(CARD_H);
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0x16000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x1cffffff);

            FontRenderer font = context.batcher.getFont();
            String label = this.profileName.isEmpty()
                ? UIKeys.CURVE_PICKER_PROFILE_CUSTOM.get()
                : UIKeys.CURVE_PICKER_PROFILE.format(this.profileName).get();

            context.batcher.textShadow(
                font.limitToWidth(label, Math.max(20, this.area.w - 16)),
                this.area.x + 8,
                this.area.my() - font.getHeight() / 2,
                Colors.GRAY
            );
        }
    }
}
