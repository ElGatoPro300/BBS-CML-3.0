package mchorse.bbs_mod.ui.dashboard.list;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.thumbnails.FilmThumbnailEntry;
import mchorse.bbs_mod.ui.film.thumbnails.FilmThumbnailView;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.DataPath;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.repos.IRepository;

import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * One project in a mosaic: an icon over a band carrying its name.
 *
 * <p>Shared by the home screen and the open window so the two cannot drift apart. The
 * tile owns nothing but its path and how it is drawn; whether it counts as selected,
 * and what selecting or opening it means, come from whoever built it.</p>
 */
public class UIAssetTile extends UIElement
{
    public static final int W = 96;
    /** Squarish, with a little more room under the icon for the name to sit in. */
    public static final int H = W + 12;

    private static final int PAD = 5;
    /** A tone below the pane behind it, so an entry reads as sunk into it. Shared with
     *  the list view's rows, which are the same entries drawn a different way. */
    public static final int BG = Colors.A100 | 0x0b0b0f;
    /** Whole multiples of the atlas's 16 are the only sizes that stay crisp. */
    private static final int ICON = 32;
    private static final int NAME_H = 15;
    private static final long DOUBLE_CLICK_MS = 400L;

    private final DataPath path;
    /** Resolved once: working it out walks a map by path string, and tiles are rebuilt
     *  whenever the listing or the filter changes. */
    private final Icon icon;
    private final Predicate<DataPath> selected;
    private final Consumer<DataPath> pick;
    private final Consumer<DataPath> open;

    private long lastClick;
    private String lockedFilmId;

    public UIAssetTile(DataPath path, Icon icon, Predicate<DataPath> selected,
        Consumer<DataPath> pick, Consumer<DataPath> open)
    {
        this(path, icon, H, selected, pick, open);
    }

    public UIAssetTile(DataPath path, Icon icon, int height, Predicate<DataPath> selected,
        Consumer<DataPath> pick, Consumer<DataPath> open)
    {
        this.path = path;
        this.icon = icon;
        this.selected = selected;
        this.pick = pick;
        this.open = open;

        this.wh(W, height);
    }

    /** The entry this tile stands for, for whoever needs to know what is under a cursor. */
    public DataPath getPath()
    {
        return this.path;
    }

    public UIAssetTile filmThumbnail(IRepository<? extends ValueGroup> repository, String id)
    {
        if (repository != null && !this.path.folder)
        {
            FilmThumbnailEntry entry = new FilmThumbnailEntry(repository, id);
            FilmThumbnailView image = new FilmThumbnailView(entry::get);
            image.relative(this).xy(PAD, PAD).w(1F, -PAD * 2).h(1F, -NAME_H - PAD * 2);
            this.add(image);
        }
        return this;
    }

    public UIAssetTile filmLock(String id)
    {
        this.lockedFilmId = id;

        return this;
    }

    /** Lay a surface's neutral tone down and wash it with the primary when colored. */
    public static void surface(UIContext context, int x1, int y1, int x2, int y2, int neutral)
    {
        int color = Colors.A100 | (neutral & Colors.RGB);
        int wash = BBSSettings.surfaceWash(Colors.A6);

        context.batcher.box(x1, y1, x2, y2, color);

        if (wash != 0)
        {
            context.batcher.box(x1, y1, x2, y2, wash);
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        /* Right clicks belong to whatever pane holds the mosaic, which is where the
         * listing's own menu lives; swallowing them here left the tiles without one */
        if (context.mouseButton != 0 || !this.area.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        long now = System.currentTimeMillis();
        /* Only ever a second click on a tile that was already picked, so a quick pair
         * across two different tiles is two selections rather than an open. Holding a
         * modifier is someone building a selection, and two of those in quick
         * succession on one tile must not open it */
        boolean picking = Window.isShiftPressed() || Window.isCtrlPressed();
        boolean second = !picking && this.isSelected() && now - this.lastClick < DOUBLE_CLICK_MS;

        this.lastClick = now;

        UIUtils.playClick();
        this.pick.accept(this.path);

        if (second)
        {
            this.open.accept(this.path);
        }

        return true;
    }

    private boolean isSelected()
    {
        return this.selected.test(this.path);
    }

    @Override
    public void render(UIContext context)
    {
        boolean lit = this.area.isInside(context) || this.isSelected();

        draw(context, this.area.x, this.area.y, this.area.ex(), this.area.ey(),
            this.icon, this.path.getLast(), this.isSelected(), lit);

        super.render(context);

        if (this.lockedFilmId != null)
        {
            AssetLockUi.renderFilmBadge(context, this.lockedFilmId, this.area.ex() - 10, this.area.y + 8);
        }
    }

    /**
     * Draw a tile into the given rectangle.
     *
     * <p>Separate from {@link #render} because a tile is not always drawn where it
     * lives: dragging one carries a copy of it under the cursor, and that copy has to
     * be the same tile rather than something that merely resembles one.</p>
     */
    public static void draw(UIContext context, int x, int y, int ex, int ey,
        Icon icon, String label, boolean selected, boolean lit)
    {
        /* Top of the band the name sits on */
        int bottom = ey - NAME_H;

        surface(context, x, y, ex, ey, BG);

        /* The name's band, a step above the tile body. Before the selection and hover
         * passes, so those wash over it the same as the rest of the tile. */
        surface(context, x, bottom, ex, ey, BBSSettings.neutralDarkest());
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BG));

        if (selected)
        {
            context.batcher.box(x, y, ex, ey, BBSSettings.primaryColor(Colors.A50));
        }

        if (lit)
        {
            context.batcher.outline(x, y, ex, ey, BBSSettings.primaryColor(Colors.A100));
        }

        renderIcon(context, icon, (x + ex) / 2, (y + bottom) / 2);

        FontRenderer font = context.batcher.getFont();
        String name = font.limitToWidth(label, ex - x - PAD * 2);

        context.batcher.text(name, x + PAD, bottom + (NAME_H - font.getHeight()) / 2,
            lit ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.8F));
    }

    /** Icons come out of the atlas at their own size, so scaling means drawing bigger. */
    private static void renderIcon(UIContext context, Icon icon, int cx, int cy)
    {
        Texture texture = icon == null ? null : BBSModClient.getTextures().getTexture(icon.texture);

        if (texture == null)
        {
            return;
        }

        context.batcher.texturedBox(texture, Colors.WHITE,
            cx - ICON / 2, cy - ICON / 2, ICON, ICON,
            icon.x, icon.y, icon.x + icon.w, icon.y + icon.h,
            icon.textureW, icon.textureH);
    }
}
