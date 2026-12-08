package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Category;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Classification;
import mchorse.bbs_mod.utils.shaders.ShaderCurveCatalog.Subcategory;
import mchorse.bbs_mod.utils.shaders.ShaderMenu;
import mchorse.bbs_mod.utils.shaders.ShaderMenu.SearchResult;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Collaborator for {@link UIShaderCurvePickerOverlayPanel} that indexes all animatable shader
 * options into universal 2-level semantic categories and builds the Categories tab grid.
 */
final class ShaderCurveCategoryBrowser
{
    private final UIShaderCurvePickerOverlayPanel owner;
    private final ShaderMenu menu;
    private final Map<String, String> rawLang;
    private final Map<Category, List<Entry>> byCategory = new EnumMap<>(Category.class);
    private final Map<Category, Map<Subcategory, List<Entry>>> bySubcategory = new EnumMap<>(Category.class);
    private final List<Entry> allEntries = new ArrayList<>();

    private Category selectedCategory;
    private Subcategory selectedSubcategory;

    ShaderCurveCategoryBrowser(UIShaderCurvePickerOverlayPanel owner, ShaderMenu menu, Map<String, String> rawLang)
    {
        this.owner = owner;
        this.menu = menu;
        this.rawLang = rawLang;

        this.indexAllCurvable();
    }

    boolean canGoBack()
    {
        return this.selectedCategory != null;
    }

    boolean goBack()
    {
        if (this.selectedSubcategory != null)
        {
            this.selectedSubcategory = null;

            /* If the parent category only had 1 subcategory, skip straight back to root */
            if (this.shouldSkipSubcategoryLevel(this.selectedCategory))
            {
                this.selectedCategory = null;
            }

            return true;
        }

        if (this.selectedCategory != null)
        {
            this.selectedCategory = null;

            return true;
        }

        return false;
    }

    String getBreadcrumb()
    {
        List<String> parts = new ArrayList<>();

        parts.add(UIKeys.CURVE_PICKER_TAB_CATEGORIES.get());

        if (this.selectedCategory != null)
        {
            parts.add(CurveClipTrackCatalog.getCategoryTitle(this.selectedCategory).get());
        }

        if (this.selectedSubcategory != null)
        {
            parts.add(CurveClipTrackCatalog.getSubcategoryTitle(this.selectedSubcategory).get());
        }

        return String.join("  ›  ", parts);
    }

    int populate(String query, BiConsumer<List<UIElement>, Integer> rowSink)
    {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        if (!needle.isEmpty())
        {
            return this.populateSearch(needle, rowSink);
        }

        if (this.selectedCategory == null)
        {
            return this.populateCategories(rowSink);
        }

        if (this.selectedSubcategory == null && !this.shouldSkipSubcategoryLevel(this.selectedCategory))
        {
            return this.populateSubcategories(this.selectedCategory, rowSink);
        }

        List<Entry> entries = this.selectedSubcategory != null
            ? this.getSubcategoryEntries(this.selectedCategory, this.selectedSubcategory)
            : this.byCategory.getOrDefault(this.selectedCategory, List.of());

        return this.populateOptions(entries, rowSink);
    }

    private void indexAllCurvable()
    {
        List<SearchResult> curvable = this.menu.searchOptions("", this.rawLang, true);

        for (SearchResult result : curvable)
        {
            Classification classification = ShaderCurveCatalog.classifyShaderOption(result.optionId, this.menu, this.rawLang);
            Entry entry = new Entry(result, classification);

            this.allEntries.add(entry);
            this.byCategory.computeIfAbsent(classification.category, (k) -> new ArrayList<>()).add(entry);

            if (classification.subcategory != null)
            {
                this.bySubcategory
                    .computeIfAbsent(classification.category, (k) -> new LinkedHashMap<>())
                    .computeIfAbsent(classification.subcategory, (k) -> new ArrayList<>())
                    .add(entry);
            }
        }
    }

    private boolean shouldSkipSubcategoryLevel(Category category)
    {
        if (category == null)
        {
            return true;
        }

        Map<Subcategory, List<Entry>> subs = this.bySubcategory.get(category);

        return subs == null || subs.size() <= 1;
    }

    private List<Entry> getSubcategoryEntries(Category category, Subcategory subcategory)
    {
        Map<Subcategory, List<Entry>> subs = this.bySubcategory.get(category);

        if (subs == null)
        {
            return List.of();
        }

        return subs.getOrDefault(subcategory, List.of());
    }

    private int populateCategories(BiConsumer<List<UIElement>, Integer> rowSink)
    {
        List<UIElement> cards = new ArrayList<>();

        for (Category category : Category.values())
        {
            List<Entry> list = this.byCategory.get(category);

            if (list == null || list.isEmpty())
            {
                continue;
            }

            String title = CurveClipTrackCatalog.getCategoryTitle(category).get();
            String subtitle = this.buildCategorySubtitle(category);
            Icon icon = CurveClipTrackCatalog.getCategoryIcon(category);
            int color = CurveClipTrackCatalog.getCategoryColor(category);

            cards.add(new CategoryCard(title, subtitle, icon, color, list.size(), () ->
            {
                this.selectedCategory = category;
                this.selectedSubcategory = null;
                this.owner.refreshFromBrowser();
            }));
        }

        return this.flushTwoColumn(cards, rowSink);
    }

    private int populateSubcategories(Category category, BiConsumer<List<UIElement>, Integer> rowSink)
    {
        Map<Subcategory, List<Entry>> subs = this.bySubcategory.get(category);

        if (subs == null || subs.isEmpty())
        {
            return 0;
        }

        List<Subcategory> ordered = new ArrayList<>(subs.keySet());

        ordered.sort((a, b) -> Integer.compare(a.order, b.order));

        List<UIElement> cards = new ArrayList<>();

        for (Subcategory sub : ordered)
        {
            List<Entry> list = subs.get(sub);

            if (list == null || list.isEmpty())
            {
                continue;
            }

            String title = CurveClipTrackCatalog.getSubcategoryTitle(sub).get();
            Icon icon = CurveClipTrackCatalog.getSubcategoryIcon(sub);
            int color = CurveClipTrackCatalog.getSubcategoryColor(sub);

            cards.add(new CategoryCard(title, "", icon, color, list.size(), () ->
            {
                this.selectedSubcategory = sub;
                this.owner.refreshFromBrowser();
            }));
        }

        return this.flushTwoColumn(cards, rowSink);
    }

    private int populateSearch(String needle, BiConsumer<List<UIElement>, Integer> rowSink)
    {
        List<Entry> matched = new ArrayList<>();

        for (Entry entry : this.allEntries)
        {
            String catName = CurveClipTrackCatalog.getCategoryTitle(entry.classification.category).get().toLowerCase(Locale.ROOT);
            String subName = entry.classification.subcategory == null
                ? ""
                : CurveClipTrackCatalog.getSubcategoryTitle(entry.classification.subcategory).get().toLowerCase(Locale.ROOT);

            if (entry.result.optionId.toLowerCase(Locale.ROOT).contains(needle)
                || entry.result.label.toLowerCase(Locale.ROOT).contains(needle)
                || catName.contains(needle)
                || subName.contains(needle))
            {
                matched.add(entry);
            }
        }

        return this.populateOptions(matched, rowSink);
    }

    private int populateOptions(List<Entry> entries, BiConsumer<List<UIElement>, Integer> rowSink)
    {
        List<UIElement> cards = new ArrayList<>(entries.size());

        for (Entry entry : entries)
        {
            SearchResult res = entry.result;
            String catTag = entry.classification.subcategory != null
                ? CurveClipTrackCatalog.getCategoryTitle(entry.classification.category).get()
                    + " › " + CurveClipTrackCatalog.getSubcategoryTitle(entry.classification.subcategory).get()
                : CurveClipTrackCatalog.getCategoryTitle(entry.classification.category).get();
            String subtitle = catTag + " · " + res.optionId;
            String value = ShaderMenu.formatOptionValue(res.optionId, res.currentValue, this.rawLang);

            cards.add(this.owner.createOptionCard(res.optionId, res.label, subtitle, value, res.curvable));
        }

        return this.flushTwoColumn(cards, rowSink);
    }

    private String buildCategorySubtitle(Category category)
    {
        Map<Subcategory, List<Entry>> subs = this.bySubcategory.get(category);

        if (subs == null || subs.isEmpty())
        {
            return "";
        }

        List<Subcategory> ordered = new ArrayList<>(subs.keySet());

        ordered.sort((a, b) -> Integer.compare(a.order, b.order));

        List<String> names = new ArrayList<>(ordered.size());

        for (Subcategory sub : ordered)
        {
            names.add(CurveClipTrackCatalog.getSubcategoryTitle(sub).get());
        }

        return String.join(" · ", names);
    }

    private int flushTwoColumn(List<UIElement> cards, BiConsumer<List<UIElement>, Integer> rowSink)
    {
        List<UIElement> pending = new ArrayList<>(2);

        for (UIElement card : cards)
        {
            pending.add(card);

            if (pending.size() == 2)
            {
                rowSink.accept(pending, 2);
                pending = new ArrayList<>(2);
            }
        }

        if (!pending.isEmpty())
        {
            rowSink.accept(pending, 2);
        }

        return cards.size();
    }

    private static final class Entry
    {
        final SearchResult result;
        final Classification classification;

        Entry(SearchResult result, Classification classification)
        {
            this.result = result;
            this.classification = classification;
        }
    }

    private static final class CategoryCard extends UIElement
    {
        private final String title;
        private final String subtitle;
        private final Icon icon;
        private final int accentColor;
        private final int count;
        private final Runnable onClick;

        private CategoryCard(String title, String subtitle, Icon icon, int accentColor, int count, Runnable onClick)
        {
            this.title = title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.icon = icon;
            this.accentColor = Colors.A100 | accentColor;
            this.count = count;
            this.onClick = onClick;
            this.h(UIShaderCurvePickerOverlayPanel.CARD_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIUtils.playClick();

                if (this.onClick != null)
                {
                    this.onClick.run();
                }

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean hover = this.area.isInside(context);
            int bg = hover ? Colors.setA(this.accentColor, 0.20F) : 0x24000000;
            int border = hover ? Colors.setA(this.accentColor, 0.85F) : 0x35ffffff;

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), this.accentColor);

            FontRenderer font = context.batcher.getFont();
            int iconY = this.area.my() - 8;

            context.batcher.icon(this.icon, hover ? Colors.WHITE : this.accentColor, this.area.x + 8, iconY);

            String countStr = String.valueOf(this.count);
            int badgeW = font.getWidth(countStr) + 8;
            int chevronX = this.area.ex() - 14;
            int badgeX = chevronX - badgeW - 4;
            int textX = this.area.x + 28;
            int maxW = Math.max(20, badgeX - textX - 6);

            if (this.subtitle.isEmpty())
            {
                context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.my() - font.getHeight() / 2, Colors.WHITE);
            }
            else
            {
                context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.y + 7, Colors.WHITE);
                context.batcher.text(font.limitToWidth(this.subtitle, maxW), textX, this.area.y + 19, Colors.LIGHTEST_GRAY);
            }

            context.batcher.box(badgeX, this.area.my() - 6, badgeX + badgeW, this.area.my() + 7, Colors.setA(this.accentColor, 0.24F));
            context.batcher.textShadow(countStr, badgeX + 4, this.area.my() - font.getHeight() / 2, Colors.WHITE);
            context.batcher.textShadow("›", chevronX, this.area.my() - font.getHeight() / 2, Colors.LIGHTER_GRAY);
        }
    }
}
