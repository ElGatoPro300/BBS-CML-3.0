package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.CaptureConditions;
import mchorse.bbs_mod.film.capture.MobCaptureAreaScanner;
import mchorse.bbs_mod.film.capture.MobCaptureRecorder;
import mchorse.bbs_mod.film.capture.MobCaptureSetup;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Entities tab of the capture of entities: the title of the list with its refresh icon, how many
 * entities are in range, and the list itself, with a column to add each entity to the film and one to
 * give it the vanilla mob playback. The ones that the film already plays with a replay have a mark.
 */
final class MobCaptureEntitiesTab extends UIElement
{
    private static final int ROW_HEIGHT = 20;
    private static final int ICON_COLUMN = 20;
    private static final int TOGGLE_WIDTH = 28;
    private static final int COLUMN_MAX_WIDTH = 52;
    private static final int GUTTER = 12;
    private static final int HOVER = 0x66000000;

    private final MobCaptureSetup setup;
    private final Set<String> opened;
    private final Runnable changed;

    private final UILabel count = UI.label(IKey.EMPTY).color(Colors.LIGHTER_GRAY);
    private final UIScrollView scroll = UI.scrollView(4, 4);

    private Map<String, MobCaptureAreaScanner.TypeBucket> buckets = Map.of();
    /** The entities that have a replay in the film. */
    private Set<UUID> inFilm = Set.of();
    private CaptureConditions scanArea;
    private int addWidth = TOGGLE_WIDTH;
    private int vanillaWidth = TOGGLE_WIDTH;
    private int columnHeight = 14;

    MobCaptureEntitiesTab(MobCaptureSetup setup, Set<String> opened, Runnable changed)
    {
        this.setup = setup;
        this.opened = opened;
        this.changed = changed;

        UILabel title = sectionLabel(UIKeys.FILM_MOB_CAPTURE_SECTION_ENTITIES);
        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.changed.run());

        title.w(1F);
        refresh.tooltip(UIKeys.FILM_MOB_CAPTURE_REFRESH);

        UIElement header = UI.row(4, 0, 16, title, refresh);

        header.relative(this).x(0).y(0).w(1F).h(16);
        this.count.relative(this).x(0).y(18).w(1F).h(14);
        this.scroll.relative(this).x(0).y(34).w(1F).h(1F, -34);

        this.add(header, this.count, this.scroll);
    }

    /**
     * Shows what a new scan found.
     *
     * @param inFilm the entities that have a replay in the film
     */
    void show(Map<String, MobCaptureAreaScanner.TypeBucket> buckets, CaptureConditions area, Set<UUID> inFilm)
    {
        this.inFilm = inFilm;
        this.show(buckets, area);
    }

    /** Shows what the scan found, with the rows of the types that are open. */
    private void show(Map<String, MobCaptureAreaScanner.TypeBucket> buckets, CaptureConditions area)
    {
        this.buckets = buckets;
        this.scanArea = area;

        this.scroll.removeAll();
        this.measureColumns();

        int total = 0;

        for (MobCaptureAreaScanner.TypeBucket bucket : buckets.values())
        {
            total += bucket.entities.size();
        }

        if (buckets.isEmpty())
        {
            this.count.label = UIKeys.FILM_MOB_CAPTURE_EMPTY;
        }
        else
        {
            this.count.label = UIKeys.FILM_MOB_CAPTURE_SUMMARY.format(String.valueOf(total), String.valueOf(buckets.size()));

            this.scroll.add(this.columnHeaders());
            this.scroll.add(this.selectAllRow());

            for (MobCaptureAreaScanner.TypeBucket bucket : buckets.values())
            {
                this.scroll.add(this.typeRow(bucket));

                if (this.opened.contains(bucket.typeId))
                {
                    for (int i = 0; i < bucket.entities.size(); i++)
                    {
                        this.scroll.add(this.entityRow(bucket.entities.get(i), i));
                    }
                }
            }
        }

        this.resize();
    }

    /** How many of the entities found are picked: the ones that are away now are not captured. */
    int countPicked()
    {
        int picked = 0;

        for (MobCaptureAreaScanner.TypeBucket bucket : this.buckets.values())
        {
            for (Entity entity : bucket.entities)
            {
                picked += this.setup.selectedEntities.contains(entity.getUuid()) ? 1 : 0;
            }
        }

        return picked;
    }

    private void measureColumns()
    {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        String add = UIKeys.FILM_MOB_CAPTURE_COLUMN_ADD.get();
        String vanilla = UIKeys.FILM_MOB_CAPTURE_COLUMN_VA.get();

        this.addWidth = columnWidth(font, add);
        this.vanillaWidth = columnWidth(font, vanilla);
        this.columnHeight = Math.max(headerHeight(font, add, this.addWidth), headerHeight(font, vanilla, this.vanillaWidth));
    }

    private static int columnWidth(TextRenderer font, String text)
    {
        return Math.min(COLUMN_MAX_WIDTH, Math.max(TOGGLE_WIDTH, font.getWidth(text) + 4));
    }

    private static int headerHeight(TextRenderer font, String text, int width)
    {
        return Math.max(14, FontRenderer.wrap(font, text, Math.max(1, width - 2)).size() * font.fontHeight + 2);
    }

    /** The names of the two columns, over their toggles. */
    private UIElement columnHeaders()
    {
        UIElement spacer = new UIElement();
        UIElement name = new UIElement();
        UIElement add = this.wrappedHeader(UIKeys.FILM_MOB_CAPTURE_COLUMN_ADD, this.addWidth, null);
        UIElement vanilla = this.wrappedHeader(UIKeys.FILM_MOB_CAPTURE_COLUMN_VA, this.vanillaWidth, UIKeys.FILM_REPLAY_VANILLA_MOB_PLAYBACK_TOOLTIP);

        spacer.w(ICON_COLUMN).h(this.columnHeight);
        name.w(1F).h(this.columnHeight);

        UIElement row = UI.row(4, 0, this.columnHeight, spacer, name, add, vanilla, new UIElement().w(GUTTER).h(this.columnHeight));

        row.w(1F).h(this.columnHeight);

        return row;
    }

    private UIElement wrappedHeader(IKey key, int width, IKey tooltip)
    {
        UIElement header = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                FontRenderer font = context.batcher.getFont();
                List<String> lines = FontRenderer.wrap(font.getRenderer(), key.get(), Math.max(1, this.area.w - 2));
                int lineHeight = font.getHeight();
                int y = this.area.my() - lines.size() * lineHeight / 2;

                for (String line : lines)
                {
                    context.batcher.text(line, this.area.mx() - font.getWidth(line) / 2, y, Colors.LIGHTER_GRAY, true);
                    y += lineHeight;
                }

                super.render(context);
            }
        };

        header.w(width).h(this.columnHeight);

        if (tooltip != null)
        {
            header.tooltip(tooltip);
        }

        return header;
    }

    private UIElement selectAllRow()
    {
        List<Entity> all = new ArrayList<>();

        for (MobCaptureAreaScanner.TypeBucket bucket : this.buckets.values())
        {
            all.addAll(bucket.entities);
        }

        UILabel label = UI.label(UIKeys.FILM_MOB_CAPTURE_SELECT_ALL);
        UIToggle add = this.addToggle(all);
        UIToggle vanilla = this.vanillaToggle(all);

        return this.row(new UIElement().w(ICON_COLUMN), label.w(1F), add, vanilla);
    }

    private UIElement typeRow(MobCaptureAreaScanner.TypeBucket bucket)
    {
        boolean open = this.opened.contains(bucket.typeId);
        UIIcon arrow = new UIIcon(open ? Icons.ARROW_DOWN : Icons.ARROW_RIGHT, (b) ->
        {
            if (!this.opened.remove(bucket.typeId))
            {
                this.opened.add(bucket.typeId);
            }

            this.show(this.buckets, this.scanArea);
        });
        UILabel name = UI.label(IKey.constant(bucket.label + " (" + bucket.entities.size() + ")"));

        int marked = (int) bucket.entities.stream().filter((entity) -> this.inFilm.contains(entity.getUuid())).count();
        IKey tooltip = marked == 0 ? null : UIKeys.FILM_MOB_CAPTURE_TYPE_IN_FILM_TOOLTIP.format(String.valueOf(marked));

        return this.row(arrow, name.w(1F), this.filmMark(tooltip), this.addToggle(bucket.entities), this.vanillaToggle(bucket.entities));
    }

    private UIElement entityRow(Entity entity, int index)
    {
        String distance = UIKeys.FILM_MOB_CAPTURE_DISTANCE.format(String.valueOf(this.scanArea.distanceBlocks(entity.getX(), entity.getY(), entity.getZ()))).get();
        String name = entity.hasCustomName() ? entity.getCustomName().getString() : "#" + (index + 1);
        UILabel label = UI.label(IKey.constant(name + " (" + entity.getBlockX() + ", " + entity.getBlockY() + ", " + entity.getBlockZ() + ") \u00B7 " + distance));

        IKey tooltip = this.inFilm.contains(entity.getUuid()) ? UIKeys.FILM_MOB_CAPTURE_IN_FILM_TOOLTIP : null;

        return this.row(new UIElement().w(ICON_COLUMN), label.w(1F), this.filmMark(tooltip), this.addToggle(List.of(entity)), this.vanillaToggle(List.of(entity)));
    }

    /** @param tooltip what the mark says, {@code null} for an empty cell */
    private UIElement filmMark(IKey tooltip)
    {
        UIElement mark = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (tooltip != null)
                {
                    context.batcher.icon(Icons.FILM, Colors.LIGHTER_GRAY, this.area.mx(), this.area.my(), 0.5F, 0.5F);
                }

                super.render(context);
            }
        };

        if (tooltip != null)
        {
            mark.tooltip(tooltip);
        }

        mark.w(ICON_COLUMN);

        return mark;
    }

    /** One line of the list: its cells, with a highlight under the mouse and room for the scroll bar. */
    private UIElement row(UIElement... cells)
    {
        UIElement row = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                if (this.area.isInside(context))
                {
                    context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), HOVER);
                }

                super.render(context);
            }
        };

        row.row(4).padding(0).height(ROW_HEIGHT);

        for (UIElement cell : cells)
        {
            cell.h(ROW_HEIGHT);

            if (cell instanceof UILabel label)
            {
                label.labelAnchor(0F, 0.5F);
            }
        }

        row.add(cells);
        row.add(new UIElement().w(GUTTER).h(ROW_HEIGHT));
        row.w(1F).h(ROW_HEIGHT);

        return row;
    }

    /** The mark that puts the entities in the film: on when every one of them is picked. */
    private UIToggle addToggle(List<Entity> entities)
    {
        boolean all = !entities.isEmpty();

        for (Entity entity : entities)
        {
            all &= this.setup.selectedEntities.contains(entity.getUuid());
        }

        UIToggle toggle = new UIToggle(IKey.EMPTY, all, (b) ->
        {
            for (Entity entity : entities)
            {
                if (b.getValue())
                {
                    this.setup.selectedEntities.add(entity.getUuid());
                }
                else
                {
                    this.setup.selectedEntities.remove(entity.getUuid());
                    this.setup.vanillaPlaybackEntities.remove(entity.getUuid());
                }
            }

            this.show(this.buckets, this.scanArea);
        });

        toggle.w(this.addWidth);

        return toggle;
    }

    /**
     * The mark of the vanilla mob playback: on when every picked entity that can have it has it,
     * and only enabled when there is one.
     */
    private UIToggle vanillaToggle(List<Entity> entities)
    {
        List<Entity> eligible = new ArrayList<>();

        for (Entity entity : entities)
        {
            if (this.setup.selectedEntities.contains(entity.getUuid()) && MobCaptureRecorder.allowsVanillaPlayback(entity, this.setup.playerModelForms))
            {
                eligible.add(entity);
            }
        }

        boolean all = !eligible.isEmpty();

        for (Entity entity : eligible)
        {
            all &= this.setup.vanillaPlaybackEntities.contains(entity.getUuid());
        }

        UIToggle toggle = new UIToggle(IKey.EMPTY, all, (b) ->
        {
            for (Entity entity : eligible)
            {
                if (b.getValue())
                {
                    this.setup.vanillaPlaybackEntities.add(entity.getUuid());
                }
                else
                {
                    this.setup.vanillaPlaybackEntities.remove(entity.getUuid());
                }
            }

            this.show(this.buckets, this.scanArea);
        });

        toggle.tooltip(UIKeys.FILM_REPLAY_VANILLA_MOB_PLAYBACK_TOOLTIP);
        toggle.setEnabled(!eligible.isEmpty());
        toggle.w(this.vanillaWidth);

        return toggle;
    }

    /** A bold title for a block of the window. */
    static UILabel sectionLabel(IKey title)
    {
        return new UILabel(title)
        {
            @Override
            public void render(UIContext context)
            {
                FontRenderer font = context.batcher.getFont();
                String text = "\u00A7l" + this.label.get();
                int x = this.area.x(this.anchorX, font.getWidth(text));
                int y = this.area.y(this.anchorY, font.getHeight());

                context.batcher.text(text, x, y, this.color, this.textShadow);
            }
        }.color(Colors.WHITE);
    }
}
