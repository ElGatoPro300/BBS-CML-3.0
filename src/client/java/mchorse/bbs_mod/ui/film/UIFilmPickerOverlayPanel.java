package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.ContentType;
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
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIDataUtils;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/**
 * CML 3.0 visual film picker for the render queue: searchable 2-column grid with
 * folder filter chips, current-film badge, batch add-all, and click-to-toggle add/remove.
 */
public class UIFilmPickerOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int GAP = 6;
    private static final int TOP_H = 22;
    private static final int CHIP_H = 20;
    private static final int CARD_H = 36;
    private static final int ADDED_COLOR = 0xff3fd477;
    private static final int REMOVE_COLOR = 0xffe85d5d;

    private final Set<String> queued = new HashSet<>();
    private final String currentFilmId;
    private final Consumer<String> onAdd;
    private final Consumer<String> onRemove;
    private final boolean closeOnPick;

    private final UITextbox search;
    private final UIElement statsBadge;
    private final UIElement folderBar;
    private final UIScrollView gridScroll;
    private final UILabel emptyLabel;

    private final List<String> allFilms = new ArrayList<>();
    private final List<String> visibleFilms = new ArrayList<>();
    private String selectedFolder;

    public UIFilmPickerOverlayPanel(Consumer<String> callback)
    {
        this(List.of(), null, callback, null, true);
    }

    public UIFilmPickerOverlayPanel(
        Collection<String> queued,
        String currentFilmId,
        Consumer<String> onAdd,
        Consumer<String> onRemove
    )
    {
        this(queued, currentFilmId, onAdd, onRemove, false);
    }

    private UIFilmPickerOverlayPanel(
        Collection<String> queued,
        String currentFilmId,
        Consumer<String> onAdd,
        Consumer<String> onRemove,
        boolean closeOnPick
    )
    {
        super(UIKeys.RENDER_QUEUE_PICK_TITLE);

        this.resizable(460, 320);

        if (queued != null)
        {
            this.queued.addAll(queued);
        }

        this.currentFilmId = currentFilmId == null ? "" : currentFilmId;
        this.onAdd = onAdd;
        this.onRemove = onRemove;
        this.closeOnPick = closeOnPick;

        if (!closeOnPick)
        {
            UIIcon addAllIcon = new UIIcon(Icons.ADD, (b) -> this.addAllVisible());
            addAllIcon.tooltip(UIKeys.RENDER_QUEUE_ADD_ALL_VISIBLE, Direction.BOTTOM);
            this.icons.addBefore(this.close, addAllIcon);
            this.icons.resize();
        }

        /* Top bar: search input + queued count pill */
        UIElement topBar = new UIElement();
        topBar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(TOP_H);

        this.search = new UITextbox(100, (t) -> this.rebuildGrid());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(topBar).xy(0, 1).w(1F, -124).h(20);

        this.statsBadge = new StatsBadge();
        this.statsBadge.relative(topBar).x(1F, -118).y(0).wh(118, TOP_H);

        topBar.add(this.search, this.statsBadge);

        /* Optional folder filter bar (shown when projects live in subfolders) */
        this.folderBar = new UIElement();
        this.folderBar.relative(this.content).xy(PADDING, PADDING + TOP_H + GAP).w(1F, -PADDING * 2).h(CHIP_H);
        this.folderBar.setVisible(false);

        this.gridScroll = new UIScrollView();
        this.gridScroll.column(GAP).vertical().stretch().scroll().padding(6);
        this.gridScroll.scroll.scrollSpeed = CARD_H * 2;

        this.emptyLabel = UI.label(UIKeys.RENDER_QUEUE_PICK_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.gridScroll).xy(10, 0).w(1F, -20).h(1F);

        this.content.add(topBar, this.folderBar, this.gridScroll, this.emptyLabel);
        this.applyGridBounds(false);

        UIDataUtils.requestNames(ContentType.FILMS, this::fillFilmNames);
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
        this.renderField(context, this.search.area, this.search.isFocused());
    }

    private void fillFilmNames(Collection<String> names)
    {
        this.allFilms.clear();

        if (names != null)
        {
            for (String name : names)
            {
                if (name != null && !name.isEmpty())
                {
                    this.allFilms.add(name);
                }
            }
        }

        this.allFilms.sort(String::compareToIgnoreCase);
        this.rebuildFolderChips();
        this.rebuildGrid();
    }

    private void rebuildFolderChips()
    {
        this.folderBar.removeAll();

        Set<String> folders = new LinkedHashSet<>();

        for (String film : this.allFilms)
        {
            String folder = folderOf(film);

            if (!folder.isEmpty())
            {
                folders.add(folder);
            }
        }

        boolean showFolders = !folders.isEmpty();

        this.folderBar.setVisible(showFolders);

        if (showFolders)
        {
            this.folderBar.row(4).height(CHIP_H);
            this.folderBar.add(this.createFolderChip(null, UIKeys.RENDER_QUEUE_FILTER_ALL));

            int added = 0;

            for (String folder : folders)
            {
                if (added >= 5)
                {
                    break;
                }

                this.folderBar.add(this.createFolderChip(folder, IKey.constant(folder)));
                added += 1;
            }
        }

        this.applyGridBounds(showFolders);
    }

    private void applyGridBounds(boolean hasFolders)
    {
        int gridTop = PADDING + TOP_H + GAP + (hasFolders ? (CHIP_H + GAP) : 0);

        this.gridScroll.relative(this.content).xy(PADDING, gridTop).w(1F, -PADDING * 2).h(1F, -(gridTop + PADDING));
        this.resize();
    }

    private UIButton createFolderChip(String folder, IKey label)
    {
        UIButton chip = new UIButton(label, (b) ->
        {
            this.selectedFolder = folder;
            this.rebuildGrid();
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = (folder == null && UIFilmPickerOverlayPanel.this.selectedFolder == null)
                    || (folder != null && folder.equals(UIFilmPickerOverlayPanel.this.selectedFolder));
                boolean hover = this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = active ? Colors.setA(primary, 0.30F) : (hover ? 0x28ffffff : 0x18000000);
                int border = active ? Colors.setA(primary, 0.85F) : 0x26ffffff;

                this.area.render(context.batcher, bg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

                if (active)
                {
                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), primary);
                }

                FontRenderer font = context.batcher.getFont();
                String text = font.limitToWidth(this.label.get(), Math.max(12, this.area.w - 8));

                context.batcher.textShadow(text, this.area.mx() - font.getWidth(text) / 2, this.area.my() - font.getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        chip.h(CHIP_H);

        return chip;
    }

    private void rebuildGrid()
    {
        this.gridScroll.removeAll();
        this.gridScroll.scroll.setScroll(0D);
        this.visibleFilms.clear();

        String rawQuery = this.search.getText();
        String needle = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        List<UIElement> pending = new ArrayList<>(2);

        for (String film : this.allFilms)
        {
            if (this.selectedFolder != null && !this.selectedFolder.equals(folderOf(film)))
            {
                continue;
            }

            if (!needle.isEmpty() && !film.toLowerCase(Locale.ROOT).contains(needle))
            {
                continue;
            }

            this.visibleFilms.add(film);
            pending.add(new FilmCard(film));

            if (pending.size() == 2)
            {
                this.addGridRow(pending);
                pending = new ArrayList<>(2);
            }
        }

        if (!pending.isEmpty())
        {
            this.addGridRow(pending);
        }

        this.emptyLabel.setVisible(this.visibleFilms.isEmpty());
        this.gridScroll.resize();
    }

    private void addGridRow(List<UIElement> items)
    {
        UIElement row = new UIElement();

        row.row(GAP).height(CARD_H);

        for (UIElement item : items)
        {
            row.add(item);
        }

        while (items.size() < 2)
        {
            UIElement spacer = new UIElement();

            spacer.h(CARD_H);
            row.add(spacer);
            items.add(spacer);
        }

        this.gridScroll.add(row);
    }

    private void addAllVisible()
    {
        boolean changed = false;

        for (String film : this.visibleFilms)
        {
            if (this.queued.add(film))
            {
                changed = true;

                if (this.onAdd != null)
                {
                    this.onAdd.accept(film);
                }
            }
        }

        if (changed)
        {
            UIUtils.playClick();
        }
    }

    private void toggleFilm(String film)
    {
        if (this.closeOnPick)
        {
            UIUtils.playClick();

            if (this.onAdd != null)
            {
                this.onAdd.accept(film);
            }

            this.close();

            return;
        }

        if (this.queued.contains(film))
        {
            if (this.onRemove == null)
            {
                return;
            }

            this.queued.remove(film);
            UIUtils.playClick();
            this.onRemove.accept(film);

            return;
        }

        this.queued.add(film);
        UIUtils.playClick();

        if (this.onAdd != null)
        {
            this.onAdd.accept(film);
        }
    }

    static String baseNameOf(String path)
    {
        if (path == null)
        {
            return "";
        }

        int slash = path.lastIndexOf('/');

        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    static String folderOf(String path)
    {
        if (path == null)
        {
            return "";
        }

        int slash = path.lastIndexOf('/');

        return slash > 0 ? path.substring(0, slash) : "";
    }

    private final class StatsBadge extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String text = UIKeys.RENDER_QUEUE_COUNT.format(UIFilmPickerOverlayPanel.this.queued.size()).get();
            int pillW = font.getWidth(text) + 12;
            int x = this.area.ex() - pillW;
            int y = this.area.my() - 7;

            context.batcher.box(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.22F));
            context.batcher.outline(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.65F));
            context.batcher.textShadow(text, x + 6, y + (14 - font.getHeight()) / 2, Colors.WHITE);
        }
    }

    private final class FilmCard extends UIElement
    {
        private final String filmId;
        private final String title;
        private final String folder;
        private final boolean isCurrent;

        private FilmCard(String filmId)
        {
            this.filmId = filmId;
            this.title = baseNameOf(filmId);
            this.folder = folderOf(filmId);
            this.isCurrent = filmId.equals(UIFilmPickerOverlayPanel.this.currentFilmId);
            this.h(CARD_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIFilmPickerOverlayPanel.this.toggleFilm(this.filmId);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean added = UIFilmPickerOverlayPanel.this.queued.contains(this.filmId);
            boolean hover = this.area.isInside(context);
            boolean hoverRemove = added && hover && UIFilmPickerOverlayPanel.this.onRemove != null;
            int primary = Colors.A100 | BBSSettings.primaryColor.get();
            int accent = hoverRemove ? REMOVE_COLOR : (added ? ADDED_COLOR : primary);
            int bg = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.24F)
                : (added ? Colors.setA(ADDED_COLOR, 0.18F) : (hover ? Colors.setA(primary, 0.24F) : 0x22000000));
            int border = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.90F)
                : (added ? Colors.setA(ADDED_COLOR, 0.85F) : (hover ? Colors.setA(primary, 0.85F) : 0x30ffffff));

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), added || hover ? accent : 0x44ffffff);

            FontRenderer font = context.batcher.getFont();
            Icon leadIcon = hoverRemove ? Icons.REMOVE : (added ? Icons.CHECKMARK : Icons.FILM);

            context.batcher.icon(leadIcon, added || hover ? accent : Colors.LIGHTER_GRAY, this.area.x + 8, this.area.my() - 8);

            int rightReserve = 8;

            if (this.isCurrent)
            {
                String tag = UIKeys.RENDER_QUEUE_CURRENT_BADGE.get();
                int tagW = font.getWidth(tag) + 8;
                int tagX = this.area.ex() - tagW - 6;

                context.batcher.box(tagX, this.area.my() - 6, tagX + tagW, this.area.my() + 7, Colors.setA(primary, 0.28F));
                context.batcher.textShadow(tag, tagX + 4, this.area.my() - font.getHeight() / 2, Colors.WHITE);
                rightReserve = tagW + 12;
            }

            int textX = this.area.x + 28;
            int maxW = Math.max(20, this.area.w - 28 - rightReserve);

            if (this.folder.isEmpty())
            {
                context.batcher.textShadow(
                    font.limitToWidth(this.title, maxW),
                    textX,
                    this.area.my() - font.getHeight() / 2,
                    hoverRemove ? 0xffffa6a6 : (added ? 0xff9dffb5 : Colors.WHITE)
                );
            }
            else
            {
                context.batcher.textShadow(
                    font.limitToWidth(this.title, maxW),
                    textX,
                    this.area.y + 6,
                    hoverRemove ? 0xffffa6a6 : (added ? 0xff9dffb5 : Colors.WHITE)
                );
                context.batcher.text(
                    font.limitToWidth(this.folder, maxW),
                    textX,
                    this.area.y + 19,
                    Colors.LIGHTEST_GRAY
                );
            }
        }
    }
}
