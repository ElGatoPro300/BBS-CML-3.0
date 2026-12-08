package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Category folder CRUD and assign/move helpers for the replay list.
 */
public class ReplayCategoryController
{
    private final ReplayListActionsHost host;

    public static int defaultColor(String rawCategory)
    {
        String cat = Replay.normalizeCategory(rawCategory);

        if (cat.isEmpty())
        {
            return BBSSettings.primaryColor(Colors.A100);
        }

        float hue = Math.abs(cat.hashCode() % 360) / 360F;

        return Colors.HSVtoRGB(hue, 0.62F, 0.92F).getARGBColor() | Colors.A100;
    }

    public ReplayCategoryController(ReplayListActionsHost host)
    {
        this.host = host;
    }

    public int getColor(Film film, String rawCategory)
    {
        String cat = Replay.normalizeCategory(rawCategory);

        if (film != null && !cat.isEmpty())
        {
            Integer custom = film.replayCategoryColors.getColor(cat);

            if (custom != null)
            {
                return custom | Colors.A100;
            }
        }

        return defaultColor(cat);
    }

    public boolean hasCustomColor(Film film, String rawCategory)
    {
        String cat = Replay.normalizeCategory(rawCategory);

        return film != null && !cat.isEmpty() && film.replayCategoryColors.getColor(cat) != null;
    }

    /**
     * Remove a category from the film and move all replays in it to root.
     */
    public void removeCategory(String normalizedName)
    {
        Film film = this.host.getFilm();

        if (film == null || normalizedName.isEmpty())
        {
            return;
        }

        Set<String> names = new HashSet<>(film.replayCategoryNames.get());

        names.remove(normalizedName);
        film.replayCategoryNames.set(names);
        film.replayCategoryColors.removeColor(normalizedName);

        for (Replay r : film.replays.getList())
        {
            if (normalizedName.equals(Replay.normalizeCategory(r.category.get())))
            {
                r.category.set("");
            }
        }

        this.host.collapsedCategories().remove(normalizedName);
        this.host.refreshReplayList();
        this.host.updateFilmEditor();
    }

    /**
     * All category folder names: explicit empty folders plus names used by replays.
     */
    public TreeSet<String> collectCategoryNames(Film film)
    {
        TreeSet<String> categories = new TreeSet<>((a, b) -> NaturalOrderComparator.compare(true, a, b));

        for (String s : film.replayCategoryNames.get())
        {
            String c = Replay.normalizeCategory(s);

            if (!c.isEmpty())
            {
                categories.add(c);
            }
        }

        for (Replay r : film.replays.getList())
        {
            String c = Replay.normalizeCategory(r.category.get());

            if (!c.isEmpty())
            {
                categories.add(c);
            }
        }

        return categories;
    }

    public boolean hasCategoryNames()
    {
        Film film = this.host.getFilm();

        return film != null && !this.collectCategoryNames(film).isEmpty();
    }

    /**
     * Update {@link Replay#category} and uncollapse the folder; does not refresh the list
     * (for use before index-based ops).
     */
    public void assignCategoryValue(Replay replay, String rawCategory)
    {
        String cat = Replay.normalizeCategory(rawCategory);

        replay.category.set(cat);

        if (!cat.isEmpty())
        {
            this.host.collapsedCategories().remove(cat);
        }
    }

    public void openAddCategoryOverlay()
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        UITextbox box = new UITextbox(1000, (s) -> {});
        box.setText("");
        box.placeholder(UIKeys.SCENE_REPLAYS_ADD_CATEGORY_PLACEHOLDER);

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(UIKeys.SCENE_REPLAYS_ADD_CATEGORY_TITLE, UIKeys.SCENE_REPLAYS_ADD_CATEGORY_DESCRIPTION, (ok) ->
        {
            if (!ok)
            {
                return;
            }

            String cat = Replay.normalizeCategory(box.getText());

            if (cat.isEmpty())
            {
                return;
            }

            Set<String> names = new HashSet<>(film.replayCategoryNames.get());

            names.add(cat);
            film.replayCategoryNames.set(names);
            this.host.collapsedCategories().remove(cat);
            this.host.refreshReplayList();
            this.host.updateFilmEditor();
        });

        box.relative(panel.confirm).y(-1F, -5).w(1F).h(20);
        panel.confirm.w(1F, -10);
        panel.content.add(box);

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    /**
     * Second context menu: pick target category (replaces main replay context menu).
     */
    public void openMoveToCategoryContextMenu()
    {
        Film film = this.host.getFilm();

        if (film == null)
        {
            return;
        }

        List<Replay> selected = new ArrayList<>(this.host.getSelectedReplays());

        if (selected.isEmpty())
        {
            return;
        }

        UIContext context = this.host.getContext();

        if (context == null)
        {
            return;
        }

        context.replaceContextMenu((add) ->
        {
            add.action(Icons.ARROW_DOWN, UIKeys.SCENE_REPLAYS_CATEGORY_NONE, () -> this.applyCategory(selected, ""));

            for (String c : this.collectCategoryNames(film))
            {
                final String cat = c;

                add.action(Icons.FOLDER, IKey.raw(cat), () -> this.applyCategory(selected, cat));
            }
        });
    }

    public void applyCategory(List<Replay> selected, String rawCategory)
    {
        String cat = Replay.normalizeCategory(rawCategory);

        for (Replay r : selected)
        {
            r.category.set(cat);
        }

        if (!cat.isEmpty())
        {
            this.host.collapsedCategories().remove(cat);
        }

        this.host.refreshReplayList();
        this.host.restoreReplaySelection(selected);
        this.host.updateFilmEditor();
    }

    /** Drag a replay row onto a category header to assign that category. */
    public void dropOntoCategory(ReplayListEntry folderEntry, ReplayListEntry draggedEntry)
    {
        if (!folderEntry.isFolder() || !draggedEntry.isReplay())
        {
            return;
        }

        /* Dropping on a folder is a move to the top level of the list, so the replay leaves its group */
        draggedEntry.replay.group.set("");
        this.applyCategory(List.of(draggedEntry.replay), folderEntry.folderName);
    }

    public void openColorOverlay(String normalizedName)
    {
        Film film = this.host.getFilm();

        if (film == null || normalizedName == null || normalizedName.isEmpty())
        {
            return;
        }

        int initial = this.getColor(film, normalizedName);
        int[] chosen = { initial };
        UIColor colorField = new UIColor((c) -> chosen[0] = c);

        colorField.setColor(initial);

        UIConfirmOverlayPanel panel = new UIConfirmOverlayPanel(
            UIKeys.SCENE_REPLAYS_CATEGORY_COLOR_TITLE,
            UIKeys.SCENE_REPLAYS_CATEGORY_COLOR_DESCRIPTION,
            (ok) ->
            {
                if (colorField.picker.hasParent())
                {
                    colorField.picker.removeFromParent();
                }

                if (ok)
                {
                    film.replayCategoryColors.setColor(normalizedName, chosen[0]);
                }
            }
        );

        colorField.relative(panel.confirm).y(-1F, -5).w(1F).h(20);
        panel.confirm.w(1F, -10);
        panel.content.add(colorField);

        UIOverlay.addOverlay(this.host.getContext(), panel);
    }

    public void resetColor(String normalizedName)
    {
        Film film = this.host.getFilm();

        if (film == null || normalizedName == null || normalizedName.isEmpty())
        {
            return;
        }

        film.replayCategoryColors.removeColor(normalizedName);
    }
}
