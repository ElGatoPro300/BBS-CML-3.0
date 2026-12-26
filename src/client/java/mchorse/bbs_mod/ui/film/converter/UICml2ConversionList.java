package mchorse.bbs_mod.ui.film.converter;

import mchorse.bbs_mod.film.converter.domain.FilmDetector;
import mchorse.bbs_mod.film.converter.domain.presets.PresetType;
import mchorse.bbs_mod.film.converter.io.PresetScanner;
import mchorse.bbs_mod.film.converter.io.WorldFilmScanner;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The films and presets a scan found, each with a tick of its own. Films start ticked, except the ones of
 * a version of BBS FS newer than the converter knows; a preset that cannot be told apart from one of version 3 starts unticked.
 */
public class UICml2ConversionList extends UIElement
{
    private final UIScrollView scroll = UI.scrollView(2, 4);
    private final Map<UIToggle, WorldFilmScanner.FilmEntry> films = new LinkedHashMap<>();
    private final Map<UIToggle, PresetScanner.PresetEntry> presets = new LinkedHashMap<>();

    private static IKey label(WorldFilmScanner.FilmEntry film)
    {
        if (film.newerVersion())
        {
            IKey newer = film.kind() == FilmDetector.Kind.BBS2 ? UIKeys.CML2_MIGRATION_BBS2_NEWER : UIKeys.CML2_MIGRATION_FS_NEWER;

            return newer.format(film.filmId());
        }

        return label(film.filmId(), film.kind());
    }

    private static IKey label(String name, FilmDetector.Kind kind)
    {
        if (kind == FilmDetector.Kind.FS)
        {
            return UIKeys.CML2_MIGRATION_FS.format(name);
        }

        if (kind == FilmDetector.Kind.BBS2)
        {
            return UIKeys.CML2_MIGRATION_BBS2.format(name);
        }

        return kind == FilmDetector.Kind.AMBIGUOUS ? UIKeys.CML2_MIGRATION_UNVERSIONED.format(name) : IKey.constant(name);
    }

    public UICml2ConversionList()
    {
        this.scroll.full(this);
        this.add(this.scroll);
    }

    public void fill(WorldFilmScanner.ScanResult scan, List<PresetScanner.PresetEntry> foundPresets)
    {
        this.scroll.removeAll();
        this.films.clear();
        this.presets.clear();

        List<WorldFilmScanner.FilmEntry> entries = new ArrayList<>(scan.legacyFilms());

        entries.addAll(scan.ambiguousFilms());
        entries.addAll(scan.fsFilms());
        entries.addAll(scan.bbs2Films());

        Map<String, List<WorldFilmScanner.FilmEntry>> worlds = new LinkedHashMap<>();

        for (WorldFilmScanner.FilmEntry entry : entries)
        {
            worlds.computeIfAbsent(entry.scopeName(), (key) -> new ArrayList<>()).add(entry);
        }

        for (Map.Entry<String, List<WorldFilmScanner.FilmEntry>> world : worlds.entrySet())
        {
            this.header(UIKeys.CML2_MIGRATION_FILMS_IN.format(world.getKey()));

            for (WorldFilmScanner.FilmEntry entry : world.getValue())
            {
                this.films.put(this.row(label(entry), !entry.newerVersion()), entry);
            }
        }

        PresetType type = null;

        for (PresetScanner.PresetEntry entry : foundPresets)
        {
            if (entry.type() != type)
            {
                type = entry.type();
                this.header(UIKeys.CML2_MIGRATION_PRESET_TYPE.get(type.id));
            }

            this.presets.put(this.row(label(entry.name(), entry.kind()), entry.kind() == FilmDetector.Kind.LEGACY), entry);
        }

        this.resize();
    }

    private void header(IKey title)
    {
        this.scroll.add(UI.label(title, 14).color(Colors.LIGHTEST_GRAY));
    }

    private UIToggle row(IKey label, boolean ticked)
    {
        UIToggle toggle = new UIToggle(label, ticked, null);

        this.scroll.add(toggle);

        return toggle;
    }

    public void tickAll(boolean ticked)
    {
        this.films.keySet().forEach((toggle) -> toggle.setValue(ticked));
        this.presets.keySet().forEach((toggle) -> toggle.setValue(ticked));
    }

    public List<WorldFilmScanner.FilmEntry> getFilms()
    {
        return this.films.entrySet().stream().filter((entry) -> entry.getKey().getValue()).map(Map.Entry::getValue).toList();
    }

    public List<PresetScanner.PresetEntry> getPresets()
    {
        return this.presets.entrySet().stream().filter((entry) -> entry.getKey().getValue()).map(Map.Entry::getValue).toList();
    }

    public boolean hasTicked()
    {
        return this.films.keySet().stream().anyMatch(UIToggle::getValue) || this.presets.keySet().stream().anyMatch(UIToggle::getValue);
    }
}
