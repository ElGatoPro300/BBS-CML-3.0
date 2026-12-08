package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.Biome;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed biome selection overlay populated from the active client world registry,
 * displaying live grass, foliage, water, and sky color swatches plus persistent favorites.
 */
public final class UIBiomePickerOverlay extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    private enum Tab
    {
        BIOMES,
        FAVORITES
    }

    private record BiomeEntry(String id, String namespace, String displayName, int grass, int foliage, int water, int sky)
    {}

    private final Consumer<String> callback;
    private final List<BiomeEntry> allBiomes;
    private final Map<String, Integer> namespaceCounts;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton namespaceButton;
    private final UISearchList<BiomeEntry> searchList;
    private final BiomeList biomeList;
    private final UILabel emptyLabel;
    private final UILabel titleLabel;
    private final UILabel idLabel;
    private final UIIcon favoriteButton;
    private final BiomeSwatchesCanvas swatchesCanvas;

    private Tab activeTab = Tab.BIOMES;
    private String selectedNamespace = "";
    private String selectedId = "";

    public static void open(UIContext context, String currentBiome, Consumer<String> callback)
    {
        Minecraft mc = Minecraft.getInstance();

        if (mc.level == null || context == null)
        {
            return;
        }

        Registry<Biome> registry = mc.level.registryAccess().lookupOrThrow(Registries.BIOME);
        List<BiomeEntry> entries = collectBiomes(registry);
        UIBiomePickerOverlay overlay = new UIBiomePickerOverlay(entries, callback);

        overlay.setValue(currentBiome);
        UIOverlay.addOverlay(context, overlay, 0.56F, 0.64F);
    }

    private static List<BiomeEntry> collectBiomes(Registry<Biome> registry)
    {
        List<BiomeEntry> entries = new ArrayList<>();

        for (Identifier id : registry.keySet())
        {
            Biome biome = registry.getValue(id);

            if (biome == null)
            {
                continue;
            }

            String translationKey = "biome." + id.getNamespace() + "." + id.getPath().replace('/', '.');
            String translated = Component.translatable(translationKey).getString();
            String display = translationKey.equals(translated) ? id.toString() : translated;
            int grass = Colors.A100 | (biome.getGrassColor(0D, 0D) & 0xFFFFFF);
            int foliage = Colors.A100 | (biome.getFoliageColor() & 0xFFFFFF);
            int water = Colors.A100 | (biome.getWaterColor() & 0xFFFFFF);
            Vector3fc skyVec = biome.getAttributes().applyModifier(EnvironmentAttributes.SKY_COLOR, new Vector3f(0x78 / 255F, 0xA7 / 255F, 1F));
            int sky = ARGB.colorFromFloat(1F, skyVec.x(), skyVec.y(), skyVec.z());

            entries.add(new BiomeEntry(id.toString(), id.getNamespace(), display, grass, foliage, water, sky));
        }

        entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        return entries;
    }

    private UIBiomePickerOverlay(List<BiomeEntry> allBiomes, Consumer<String> callback)
    {
        super(UIKeys.FORMS_EDITORS_STRUCTURE_PICK_BIOME);

        this.allBiomes = allBiomes;
        this.callback = callback;
        this.namespaceCounts = countNamespaces(allBiomes);
        this.resizable(440, 260);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.56F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.56F, 3).y(TAB_BAR_HEIGHT + 8).w(0.44F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.namespaceButton = new UIButton(IKey.EMPTY, (b) -> this.openNamespaceMenu());
        this.namespaceButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.biomeList = new BiomeList(this::onSelectEntry, this::toggleFavorite);
        this.biomeList.background();

        this.searchList = new UISearchList<>(this.biomeList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);

        this.emptyLabel = UI.label(UIKeys.OVERLAYS_BIOMES_EMPTY_FAVORITES).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.namespaceButton, this.searchList, this.emptyLabel);

        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(this.rightPane).xy(8, 8).w(1F, -36).h(14);

        this.idLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.idLabel.relative(this.rightPane).xy(8, 24).w(1F, -36).h(12);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleFavorite(this.selectedId));
        this.favoriteButton.relative(this.rightPane).x(1F, -24).y(6).wh(20, 20);

        this.swatchesCanvas = new BiomeSwatchesCanvas();
        this.swatchesCanvas.relative(this.rightPane).xy(8, 44).w(1F, -16).h(1F, -52);

        this.rightPane.add(this.titleLabel, this.idLabel, this.favoriteButton, this.swatchesCanvas);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.switchTab(Tab.BIOMES);
    }

    private void setValue(String biomeId)
    {
        this.selectedId = biomeId == null ? "" : biomeId;
        this.biomeList.selectById(this.selectedId);
        this.updateDetails();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.BIOMES, Icons.TREE, UIKeys.OVERLAYS_BIOMES_TAB_ALL));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_BIOMES_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIBiomePickerOverlay.this.activeTab == tab;
                int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                if (selected || this.hover)
                {
                    this.area.render(context.batcher, selected
                        ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                        : Colors.A12);
                }

                context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);

                String rawText = this.label.get();
                int iconSize = 14;
                int gap = 4;
                int maxTextW = Math.max(0, this.area.w - iconSize - gap - 8);
                String text = context.batcher.getFont().limitToWidth(rawText, maxTextW);
                int textW = context.batcher.getFont().getWidth(text);
                int totalW = iconSize + gap + textW;
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, color, startX + iconSize / 2, this.area.my(), 0.5F, 0.5F);
                context.batcher.textShadow(text, startX + iconSize + gap, this.area.my() - context.batcher.getFont().getHeight() / 2, color);
            }
        };

        button.wh(0, TAB_BAR_HEIGHT);

        return button;
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;

        boolean showNs = tab == Tab.BIOMES && this.namespaceCounts.size() > 1;

        this.namespaceButton.setVisible(showNs);

        if (showNs)
        {
            this.searchList.relative(this.leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(1F, -(CONTROL_HEIGHT + 4));
        }
        else
        {
            this.searchList.relative(this.leftPane).xy(0, 0).w(1F).h(1F);
        }

        this.leftPane.resize();
        this.updateNamespaceLabel();
        this.populateList();
    }

    private void populateList()
    {
        List<BiomeEntry> items = new ArrayList<>();

        if (this.activeTab == Tab.FAVORITES)
        {
            for (BiomeEntry entry : this.allBiomes)
            {
                if (KeyFavorites.isFavorite(BBSSettings.favoriteBiomes, entry.id()))
                {
                    items.add(entry);
                }
            }
        }
        else
        {
            for (BiomeEntry entry : this.allBiomes)
            {
                if (this.selectedNamespace.isEmpty() || this.selectedNamespace.equals(entry.namespace()))
                {
                    items.add(entry);
                }
            }
        }

        this.biomeList.clear();
        this.biomeList.add(items);

        String query = this.searchList.search.getText();

        this.biomeList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        this.biomeList.selectById(this.selectedId);
        this.emptyLabel.setVisible(items.isEmpty());
    }

    private void updateNamespaceLabel()
    {
        String current = this.selectedNamespace.isEmpty()
            ? UIKeys.OVERLAYS_BIOMES_NAMESPACE_ALL.get()
            : this.selectedNamespace;

        this.namespaceButton.label = UIKeys.OVERLAYS_BIOMES_NAMESPACE_LABEL.format(current);
    }

    private void openNamespaceMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(
                UIKeys.OVERLAYS_BIOMES_NAMESPACE_ALL.get(),
                this.allBiomes.size()
            );

            menu.action(Icons.FILTER, allLabel, this.selectedNamespace.isEmpty(), () -> this.selectNamespace(""));

            for (Map.Entry<String, Integer> entry : this.namespaceCounts.entrySet())
            {
                String ns = entry.getKey();
                IKey label = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(ns, entry.getValue());

                menu.action(Icons.GLOBE, label, ns.equals(this.selectedNamespace), () -> this.selectNamespace(ns));
            }
        });
    }

    private void selectNamespace(String namespace)
    {
        this.selectedNamespace = namespace == null ? "" : namespace;
        this.updateNamespaceLabel();
        this.populateList();
    }

    private void onSelectEntry(List<BiomeEntry> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        BiomeEntry entry = list.get(0);

        this.selectedId = entry.id();
        this.updateDetails();

        if (this.callback != null)
        {
            this.callback.accept(entry.id());
        }
    }

    private void toggleFavorite(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        KeyFavorites.toggle(BBSSettings.favoriteBiomes, id);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void updateDetails()
    {
        BiomeEntry entry = this.findById(this.selectedId);

        this.swatchesCanvas.setEntry(entry);

        if (entry == null)
        {
            this.titleLabel.label = IKey.EMPTY;
            this.idLabel.label = IKey.EMPTY;
        }
        else
        {
            this.titleLabel.label = IKey.constant(entry.displayName());
            this.idLabel.label = IKey.constant(entry.id());
        }

        this.updateFavoriteButton();
    }

    private void updateFavoriteButton()
    {
        boolean hasSelection = this.selectedId != null && !this.selectedId.isEmpty();

        this.favoriteButton.setEnabled(hasSelection);

        if (!hasSelection)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteBiomes, this.selectedId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    private BiomeEntry findById(String id)
    {
        if (id == null || id.isEmpty())
        {
            return null;
        }

        for (BiomeEntry entry : this.allBiomes)
        {
            if (id.equals(entry.id()))
            {
                return entry;
            }
        }

        return null;
    }

    private static Map<String, Integer> countNamespaces(List<BiomeEntry> entries)
    {
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (BiomeEntry entry : entries)
        {
            counts.put(entry.namespace(), counts.getOrDefault(entry.namespace(), 0) + 1);
        }

        return counts;
    }

    private static final class BiomeList extends UIList<BiomeEntry>
    {
        private final Consumer<String> onToggleFavorite;

        private BiomeList(Consumer<List<BiomeEntry>> callback, Consumer<String> onToggleFavorite)
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
            this.scroll.scrollSpeed *= 2;
        }

        private void selectById(String id)
        {
            if (id == null || id.isEmpty())
            {
                this.deselect();

                return;
            }

            for (int i = 0; i < this.list.size(); i++)
            {
                if (id.equals(this.list.get(i).id()))
                {
                    this.setIndex(i);
                    this.scroll.scrollIntoView(i * this.scroll.scrollItemSize, this.scroll.scrollItemSize);

                    return;
                }
            }

            this.deselect();
        }

        @Override
        protected String elementToString(UIContext context, int i, BiomeEntry element)
        {
            return element == null ? "" : element.displayName() + " " + element.id();
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsideStarZone(context.mouseX))
            {
                BiomeEntry clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null && this.onToggleFavorite != null)
                {
                    this.onToggleFavorite.accept(clicked.id());

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected void renderElementPart(UIContext context, BiomeEntry element, int i, int x, int y, boolean hover, boolean selected)
        {
            if (element == null)
            {
                return;
            }

            int swatchY = y + (this.scroll.scrollItemSize - 8) / 2;

            context.batcher.box(x + 5, swatchY, x + 13, swatchY + 8, element.grass());
            context.batcher.box(x + 14, swatchY, x + 22, swatchY + 8, element.foliage());
            context.batcher.box(x + 23, swatchY, x + 31, swatchY + 8, element.water());

            int textX = x + 36;
            int maxW = Math.max(0, this.area.w - 36 - STAR_ZONE_WIDTH - 10);
            String trimmed = context.batcher.getFont().limitToWidth(element.displayName(), maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, textX, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteBiomes, element.id());

            if (favorite || hover || selected)
            {
                int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
                int starX = x + this.area.w - scrollbar - STAR_ZONE_WIDTH / 2;
                int starY = y + this.scroll.scrollItemSize / 2;
                boolean starHover = hover && this.isInsideStarZone(context.mouseX);
                int color = favorite ? STAR_ACTIVE_COLOR : (starHover ? Colors.WHITE : STAR_INACTIVE_COLOR);

                context.batcher.icon(Icons.FAVORITE, color, starX, starY, 0.5F, 0.5F);
            }
        }

        private boolean isInsideStarZone(int mouseX)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int right = this.area.ex() - scrollbar;

            return mouseX >= right - STAR_ZONE_WIDTH && mouseX < right;
        }
    }

    private static final class BiomeSwatchesCanvas extends UIElement
    {
        private BiomeEntry entry;

        private void setEntry(BiomeEntry entry)
        {
            this.entry = entry;
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0xff0d1118);

            if (this.entry != null)
            {
                int pad = 8;
                int gap = 6;
                int rowH = Math.max(22, (this.area.h - pad * 2 - gap * 3) / 4);
                int y = this.area.y + pad;

                this.drawSwatchRow(context, UIKeys.OVERLAYS_BIOMES_COLOR_GRASS.get(), this.entry.grass(), y, rowH);
                y += rowH + gap;
                this.drawSwatchRow(context, UIKeys.OVERLAYS_BIOMES_COLOR_FOLIAGE.get(), this.entry.foliage(), y, rowH);
                y += rowH + gap;
                this.drawSwatchRow(context, UIKeys.OVERLAYS_BIOMES_COLOR_WATER.get(), this.entry.water(), y, rowH);
                y += rowH + gap;
                this.drawSwatchRow(context, UIKeys.OVERLAYS_BIOMES_COLOR_SKY.get(), this.entry.sky(), y, rowH);
            }

            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
        }

        private void drawSwatchRow(UIContext context, String label, int color, int y, int h)
        {
            int x1 = this.area.x + 8;
            int x2 = this.area.ex() - 8;
            int swatchW = Math.min(36, Math.max(18, h));

            context.batcher.box(x1, y, x2, y + h, 0x22ffffff);
            context.batcher.box(x1 + 3, y + 3, x1 + 3 + swatchW, y + h - 3, color);
            context.batcher.outline(x1 + 3, y + 3, x1 + 3 + swatchW, y + h - 3, Colors.A50);

            FontRenderer font = context.batcher.getFont();
            int textX = x1 + swatchW + 10;
            int textY = y + (h - font.getHeight()) / 2;
            String hex = String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
            int hexW = font.getWidth(hex);

            context.batcher.textShadow(font.limitToWidth(label, Math.max(0, x2 - textX - hexW - 10)), textX, textY, Colors.WHITE);
            context.batcher.text(hex, x2 - hexW - 6, textY, Colors.LIGHTEST_GRAY);
        }
    }
}
