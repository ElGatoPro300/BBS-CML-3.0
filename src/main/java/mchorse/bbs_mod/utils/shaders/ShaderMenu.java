package mchorse.bbs_mod.utils.shaders;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Engine-agnostic snapshot of an Iris shader pack's options menu hierarchy and
 * curvable option classification. Pure Java domain model with zero Iris or Minecraft imports.
 */
public final class ShaderMenu
{
    public static final String MAIN_SCREEN = "main";

    public enum CellKind
    {
        LINK,
        OPTION,
        PROFILE,
        EMPTY
    }

    public static final class Cell
    {
        public final CellKind kind;
        public final String targetScreenId;
        public final String optionId;
        public final boolean slider;
        public final boolean toggle;
        public final boolean curvable;
        public final String currentValue;
        public final String profileName;
        public final int profileCount;

        public static Cell link(String targetScreenId)
        {
            return new Cell(CellKind.LINK, targetScreenId, "", false, false, false, "", "", 0);
        }

        public static Cell profile(String profileName, int profileCount)
        {
            return new Cell(CellKind.PROFILE, "", "", false, false, false, "", profileName, profileCount);
        }

        public static Cell option(String optionId, boolean slider, boolean toggle, boolean curvable, String currentValue)
        {
            return new Cell(CellKind.OPTION, "", optionId, slider, toggle, curvable, currentValue, "", 0);
        }

        public static Cell empty()
        {
            return new Cell(CellKind.EMPTY, "", "", false, false, false, "", "", 0);
        }

        private Cell(
            CellKind kind,
            String targetScreenId,
            String optionId,
            boolean slider,
            boolean toggle,
            boolean curvable,
            String currentValue,
            String profileName,
            int profileCount
        )
        {
            this.kind = kind;
            this.targetScreenId = targetScreenId == null ? "" : targetScreenId;
            this.optionId = optionId == null ? "" : optionId;
            this.slider = slider;
            this.toggle = toggle;
            this.curvable = curvable;
            this.currentValue = currentValue == null ? "" : currentValue;
            this.profileName = profileName == null ? "" : profileName;
            this.profileCount = profileCount;
        }
    }

    public static final class Screen
    {
        public final String id;
        public final int columns;
        public final List<Cell> cells;

        public Screen(String id, int columns, List<Cell> cells)
        {
            this.id = id == null ? MAIN_SCREEN : id;
            this.columns = Math.max(1, columns);
            this.cells = cells == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(cells));
        }
    }

    public static final class SearchResult
    {
        public final String optionId;
        public final String label;
        public final String screenId;
        public final String currentValue;
        public final boolean curvable;

        public SearchResult(String optionId, String label, String screenId, String currentValue, boolean curvable)
        {
            this.optionId = optionId;
            this.label = label;
            this.screenId = screenId;
            this.currentValue = currentValue;
            this.curvable = curvable;
        }
    }

    public final String packName;
    public final Screen mainScreen;
    public final Map<String, Screen> subScreens;
    public final Set<String> curvableInMenu;
    public final Set<String> curvableNotInMenu;

    private final Map<String, Integer> curvableCountCache = new HashMap<>();
    private Map<String, List<String>> optionPathCache;

    public ShaderMenu(
        String packName,
        Screen mainScreen,
        Map<String, Screen> subScreens,
        Set<String> curvableInMenu,
        Set<String> curvableNotInMenu
    )
    {
        this.packName = packName == null ? "" : packName;
        this.mainScreen = mainScreen;
        this.subScreens = subScreens == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(subScreens));
        this.curvableInMenu = curvableInMenu == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(curvableInMenu));
        this.curvableNotInMenu = curvableNotInMenu == null ? Set.of() : Collections.unmodifiableSet(new HashSet<>(curvableNotInMenu));
    }

    public Screen getScreen(String id)
    {
        if (id == null || id.isEmpty() || MAIN_SCREEN.equals(id))
        {
            return this.mainScreen;
        }

        Screen sub = this.subScreens.get(id);

        return sub != null ? sub : this.mainScreen;
    }

    public int totalCurvableCount()
    {
        return this.curvableInMenu.size() + this.curvableNotInMenu.size();
    }

    /**
     * Returns the shortest menu screen path (excluding {@link #MAIN_SCREEN}) leading to the given
     * shader option, or an empty list if the option is on the main screen or not present in menus.
     */
    public List<String> findOptionPath(String optionId)
    {
        if (optionId == null || optionId.isEmpty())
        {
            return List.of();
        }

        if (this.optionPathCache == null)
        {
            this.optionPathCache = this.buildOptionPaths();
        }

        List<String> path = this.optionPathCache.get(optionId);

        return path != null ? path : List.of();
    }

    private Map<String, List<String>> buildOptionPaths()
    {
        Map<String, List<String>> paths = new HashMap<>();
        Set<String> visitedScreens = new HashSet<>();
        Deque<ScreenPathEntry> queue = new ArrayDeque<>();

        visitedScreens.add(MAIN_SCREEN);
        queue.add(new ScreenPathEntry(MAIN_SCREEN, List.of()));

        while (!queue.isEmpty())
        {
            ScreenPathEntry entry = queue.poll();
            Screen screen = this.getScreen(entry.screenId);

            if (screen == null)
            {
                continue;
            }

            for (Cell cell : screen.cells)
            {
                if (cell.kind == CellKind.OPTION && !cell.optionId.isEmpty())
                {
                    paths.putIfAbsent(cell.optionId, entry.path);
                }
                else if (cell.kind == CellKind.LINK && !cell.targetScreenId.isEmpty() && visitedScreens.add(cell.targetScreenId))
                {
                    List<String> childPath = new ArrayList<>(entry.path.size() + 1);

                    childPath.addAll(entry.path);
                    childPath.add(cell.targetScreenId);
                    queue.add(new ScreenPathEntry(cell.targetScreenId, Collections.unmodifiableList(childPath)));
                }
            }
        }

        return paths;
    }

    private static final class ScreenPathEntry
    {
        final String screenId;
        final List<String> path;

        ScreenPathEntry(String screenId, List<String> path)
        {
            this.screenId = screenId;
            this.path = path;
        }
    }

    public int countCurvableInScreen(String screenId)
    {
        String key = screenId == null ? MAIN_SCREEN : screenId;
        Integer cached = this.curvableCountCache.get(key);

        if (cached != null)
        {
            return cached;
        }

        Set<String> visitedScreens = new HashSet<>();
        Set<String> foundOptions = new HashSet<>();

        this.collectCurvable(key, visitedScreens, foundOptions);

        int count = foundOptions.size();

        this.curvableCountCache.put(key, count);

        return count;
    }

    public List<SearchResult> searchOptions(String query, Map<String, String> rawLang, boolean onlyCurvable)
    {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<SearchResult> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<String> visitedScreens = new HashSet<>();

        this.collectSearch(MAIN_SCREEN, needle, rawLang, onlyCurvable, visitedScreens, seen, results);

        for (String extraId : this.curvableNotInMenu)
        {
            if (seen.contains(extraId))
            {
                continue;
            }

            String label = translateOption(extraId, rawLang);

            if (needle.isEmpty()
                || extraId.toLowerCase(Locale.ROOT).contains(needle)
                || label.toLowerCase(Locale.ROOT).contains(needle))
            {
                seen.add(extraId);
                results.add(new SearchResult(extraId, label, "", "", true));
            }
        }

        results.sort((a, b) ->
        {
            if (a.curvable != b.curvable)
            {
                return a.curvable ? -1 : 1;
            }

            return a.label.compareToIgnoreCase(b.label);
        });

        return results;
    }

    public static String translateOption(String optionId, Map<String, String> rawLang)
    {
        if (optionId == null)
        {
            return "";
        }

        if (rawLang != null)
        {
            String translated = rawLang.get("option." + optionId);

            if (translated != null && !translated.isEmpty())
            {
                return stripFormatting(translated);
            }
        }

        return optionId;
    }

    public static String translateScreen(String screenId, Map<String, String> rawLang)
    {
        if (screenId == null || screenId.isEmpty() || MAIN_SCREEN.equals(screenId))
        {
            return "";
        }

        if (rawLang != null)
        {
            String translated = rawLang.get("screen." + screenId);

            if (translated != null && !translated.isEmpty())
            {
                return stripFormatting(translated);
            }
        }

        return screenId;
    }

    public static String formatOptionValue(String optionId, String value, Map<String, String> rawLang)
    {
        if (value == null || value.isEmpty())
        {
            return "";
        }

        String display = value;

        if (rawLang != null && optionId != null && !optionId.isEmpty())
        {
            String mapped = rawLang.get("value." + optionId + "." + value);

            if (mapped != null && !mapped.isEmpty())
            {
                display = mapped;
            }
            else
            {
                String prefix = rawLang.getOrDefault("prefix." + optionId, "");
                String suffix = rawLang.getOrDefault("suffix." + optionId, "");

                display = prefix + value + suffix;
            }
        }

        return stripFormatting(display);
    }

    public static String stripFormatting(String text)
    {
        if (text == null || text.indexOf('\u00A7') < 0)
        {
            return text == null ? "" : text;
        }

        StringBuilder sb = new StringBuilder(text.length());

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (c == '\u00A7' && i + 1 < text.length())
            {
                i += 1;
                continue;
            }

            sb.append(c);
        }

        return sb.toString();
    }

    private void collectCurvable(String screenId, Set<String> visitedScreens, Set<String> foundOptions)
    {
        if (!visitedScreens.add(screenId))
        {
            return;
        }

        Screen screen = this.getScreen(screenId);

        if (screen == null)
        {
            return;
        }

        for (Cell cell : screen.cells)
        {
            if (cell.kind == CellKind.OPTION && cell.curvable && !cell.optionId.isEmpty())
            {
                foundOptions.add(cell.optionId);
            }
            else if (cell.kind == CellKind.LINK && !cell.targetScreenId.isEmpty())
            {
                this.collectCurvable(cell.targetScreenId, visitedScreens, foundOptions);
            }
        }
    }

    private void collectSearch(
        String screenId,
        String needle,
        Map<String, String> rawLang,
        boolean onlyCurvable,
        Set<String> visitedScreens,
        Set<String> seen,
        List<SearchResult> results
    )
    {
        if (!visitedScreens.add(screenId))
        {
            return;
        }

        Screen screen = this.getScreen(screenId);

        if (screen == null)
        {
            return;
        }

        for (Cell cell : screen.cells)
        {
            if (cell.kind == CellKind.OPTION && !cell.optionId.isEmpty())
            {
                if (onlyCurvable && !cell.curvable)
                {
                    continue;
                }

                if (seen.contains(cell.optionId))
                {
                    continue;
                }

                String label = translateOption(cell.optionId, rawLang);
                String screenLabel = translateScreen(screenId, rawLang);

                if (needle.isEmpty()
                    || cell.optionId.toLowerCase(Locale.ROOT).contains(needle)
                    || label.toLowerCase(Locale.ROOT).contains(needle)
                    || screenLabel.toLowerCase(Locale.ROOT).contains(needle))
                {
                    seen.add(cell.optionId);
                    results.add(new SearchResult(cell.optionId, label, screenId, cell.currentValue, cell.curvable));
                }
            }
            else if (cell.kind == CellKind.LINK && !cell.targetScreenId.isEmpty())
            {
                this.collectSearch(cell.targetScreenId, needle, rawLang, onlyCurvable, visitedScreens, seen, results);
            }
        }
    }
}
