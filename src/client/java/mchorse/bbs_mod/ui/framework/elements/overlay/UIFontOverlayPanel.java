package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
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

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Tabbed font picker overlay with persistent favorites and live multi-scale typography preview.
 */
public class UIFontOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int STAR_ZONE_WIDTH = 22;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;
    private static final String GLYPH_SHOWCASE = "AaBbCcDdEeFfGg 0123456789 !?#%&";

    private enum Tab
    {
        FONTS,
        FAVORITES
    }

    private final Consumer<String> callback;
    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UISearchList<String> searchList;
    private final FontList fontList;
    private final UILabel emptyLabel;
    private final UILabel nameLabel;
    private final UILabel typeLabel;
    private final UIIcon favoriteButton;
    private final UITextbox sampleInput;
    private final FontPreviewCanvas previewCanvas;

    private List<String> availableFonts = new ArrayList<>();
    private Tab activeTab = Tab.FONTS;
    private String selectedFontId = "";

    public static IKey labelFor(String fontId)
    {
        return fontId == null || fontId.trim().isEmpty() ? UIKeys.FONT_DEFAULT : IKey.constant(fontId);
    }

    public static UIFontOverlayPanel open(UIContext context, String current, Consumer<String> callback)
    {
        UIFontOverlayPanel panel = new UIFontOverlayPanel(callback);

        panel.set(current == null ? "" : current);
        UIOverlay.addOverlay(context, panel, 0.62F, 0.66F);

        return panel;
    }

    public UIFontOverlayPanel(Consumer<String> callback)
    {
        super(UIKeys.FONT_PICK);

        this.callback = callback;
        this.resizable(460, 260);

        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.refreshFonts());
        UIIcon openFolder = new UIIcon(Icons.FOLDER, (b) -> UIUtils.openFolder(BBSModClient.getFonts().ensureFontsFolder()));

        refresh.tooltip(UIKeys.FONT_REFRESH, Direction.LEFT);
        openFolder.tooltip(UIKeys.FONT_OPEN_FOLDER, Direction.LEFT);
        this.icons.add(refresh, openFolder);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(0.45F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.45F, 3).y(TAB_BAR_HEIGHT + 8).w(0.55F, -9).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.fontList = new FontList(this::onSelectEntry, this::toggleFavorite);
        this.fontList.background();

        this.searchList = new UISearchList<>(this.fontList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.leftPane).xy(0, 0).w(1F).h(1F);

        this.emptyLabel = UI.label(UIKeys.OVERLAYS_FONTS_EMPTY_FAVORITES).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.searchList.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.searchList, this.emptyLabel);

        this.nameLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.nameLabel.relative(this.rightPane).xy(8, 6).w(1F, -36).h(14);

        this.typeLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.typeLabel.relative(this.rightPane).xy(8, 22).w(1F, -36).h(12);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleFavorite(this.selectedFontId));
        this.favoriteButton.relative(this.rightPane).x(1F, -24).y(6).wh(20, 20);

        this.previewCanvas = new FontPreviewCanvas();
        this.previewCanvas.relative(this.rightPane).xy(8, 40).w(1F, -16).h(1F, -74);

        this.sampleInput = new UITextbox(160, (text) -> this.previewCanvas.setSampleText(text));
        this.sampleInput.placeholder(UIKeys.OVERLAYS_FONTS_SAMPLE_PLACEHOLDER);
        this.sampleInput.setText(UIKeys.OVERLAYS_FONTS_SAMPLE_DEFAULT.get());
        this.sampleInput.relative(this.rightPane).x(8).y(1F, -28).w(1F, -16).h(20);
        this.previewCanvas.setSampleText(this.sampleInput.getText());

        this.rightPane.add(this.nameLabel, this.typeLabel, this.favoriteButton, this.previewCanvas, this.sampleInput);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.loadCatalog();
        this.switchTab(Tab.FONTS);
        this.updatePreview();
    }

    public UIFontOverlayPanel set(String fontId)
    {
        this.selectedFontId = fontId == null ? "" : fontId.trim();
        this.switchTab(Tab.FONTS);
        this.fontList.setCurrentScroll(this.selectedFontId);
        this.updatePreview();

        return this;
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

        strip.addTab(this.createTabButton(Tab.FONTS, Icons.FONT, UIKeys.OVERLAYS_FONTS_TAB_ALL));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_FONTS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean selected = UIFontOverlayPanel.this.activeTab == tab;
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

    private void loadCatalog()
    {
        this.availableFonts = new ArrayList<>(BBSModClient.getFonts().getAvailableFonts());
    }

    private void refreshFonts()
    {
        this.loadCatalog();
        this.populateList();
        this.updatePreview();
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;
        this.populateList();
    }

    private void populateList()
    {
        List<String> items = new ArrayList<>();

        if (this.activeTab == Tab.FAVORITES)
        {
            items.addAll(KeyFavorites.getSorted(BBSSettings.favoriteFonts));
        }
        else
        {
            items.add("");
            items.addAll(this.availableFonts);
        }

        this.fontList.clear();
        this.fontList.add(items);

        String query = this.searchList.search.getText();

        this.fontList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        if (items.contains(this.selectedFontId))
        {
            this.fontList.setCurrentScroll(this.selectedFontId);
        }

        this.emptyLabel.setVisible(items.isEmpty());
    }

    private void onSelectEntry(List<String> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        this.selectedFontId = list.get(0);
        this.updatePreview();

        if (this.callback != null)
        {
            this.callback.accept(this.selectedFontId);
        }
    }

    private void toggleFavorite(String fontId)
    {
        if (fontId == null || fontId.isEmpty())
        {
            return;
        }

        KeyFavorites.toggle(BBSSettings.favoriteFonts, fontId);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.populateList();
        }
    }

    private void updatePreview()
    {
        this.nameLabel.label = labelFor(this.selectedFontId);

        if (this.selectedFontId.isEmpty())
        {
            this.typeLabel.label = UIKeys.OVERLAYS_FONTS_TYPE_DEFAULT;
        }
        else if (this.selectedFontId.contains(":"))
        {
            this.typeLabel.label = UIKeys.OVERLAYS_FONTS_TYPE_BUILTIN;
        }
        else
        {
            this.typeLabel.label = UIKeys.OVERLAYS_FONTS_TYPE_CUSTOM;
        }

        this.previewCanvas.setFontId(this.selectedFontId);
        this.updateFavoriteButton();
    }

    private void updateFavoriteButton()
    {
        boolean canFav = this.selectedFontId != null && !this.selectedFontId.isEmpty();

        this.favoriteButton.setEnabled(canFav);

        if (!canFav)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteFonts, this.selectedFontId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    private static final class FontList extends UIStringList
    {
        private final Consumer<String> onToggleFavorite;

        private FontList(Consumer<List<String>> callback, Consumer<String> onToggleFavorite)
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.scroll.scrollSpeed *= 2;
        }

        @Override
        protected String elementToString(UIContext context, int i, String element)
        {
            return element == null || element.isEmpty() ? UIKeys.FONT_DEFAULT.get() : element;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsideStarZone(context.mouseX))
            {
                String clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null && !clicked.isEmpty() && this.onToggleFavorite != null)
                {
                    this.onToggleFavorite.accept(clicked);

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            String label = this.elementToString(context, i, element);
            boolean canFav = element != null && !element.isEmpty();
            int maxW = Math.max(0, this.area.w - (canFav ? STAR_ZONE_WIDTH : 0) - 10);
            String trimmed = context.batcher.getFont().limitToWidth(label, maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            if (!canFav)
            {
                return;
            }

            boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteFonts, element);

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

    private static final class FontPreviewCanvas extends UIElement
    {
        private String fontId = "";
        private String sampleText = "";
        private FontRenderer cachedFont;

        private void setFontId(String fontId)
        {
            this.fontId = fontId == null ? "" : fontId;
            this.cachedFont = BBSModClient.getFonts().getFontRenderer(this.fontId);
        }

        private void setSampleText(String text)
        {
            this.sampleText = text == null ? "" : text;
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0xff0d1118);

            FontRenderer font = this.cachedFont != null ? this.cachedFont : context.batcher.getFont();
            String sample = this.sampleText.isEmpty() ? UIKeys.OVERLAYS_FONTS_SAMPLE_DEFAULT.get() : this.sampleText;

            context.batcher.clip(this.area, context);

            int y = this.area.y + 10;

            y = this.drawScaledSample(context, font, sample, this.area.x + 10, y, 2F, Colors.WHITE);
            y = this.drawScaledSample(context, font, sample, this.area.x + 10, y + 8, 1.35F, 0xffe2e8f0);
            y = this.drawScaledSample(context, font, sample, this.area.x + 10, y + 8, 1F, 0xffcbd5e1);
            this.drawScaledSample(context, font, GLYPH_SHOWCASE, this.area.x + 10, y + 10, 1F, 0xff94a3b8);

            context.batcher.unclip(context);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
        }

        private int drawScaledSample(UIContext context, FontRenderer font, String text, int x, int y, float scale, int color)
        {
            if (y > this.area.ey() - 6)
            {
                return y;
            }

            int availW = Math.max(20, Math.round((this.area.w - 20) / scale));
            List<String> lines = font.wrap(text, availW);
            GuiGraphicsExtractor graphics = context.batcher.getContext();
            int lineHeight = font.getHeight() + 2;
            int maxLines = scale >= 1.8F ? 2 : 3;

            GuiMatrices.push(graphics);
            GuiMatrices.translate(graphics, x, y);
            GuiMatrices.scale(graphics, scale, scale);

            int drawn = 0;

            for (String line : lines)
            {
                if (drawn >= maxLines)
                {
                    break;
                }

                context.batcher.textShadow(font, line, 0, drawn * lineHeight, color);
                drawn += 1;
            }

            GuiMatrices.pop(graphics);

            return y + Math.round(Math.max(1, drawn) * lineHeight * scale);
        }
    }
}
