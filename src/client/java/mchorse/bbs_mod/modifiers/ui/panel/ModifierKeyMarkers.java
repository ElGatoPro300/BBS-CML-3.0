package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Marks the sections of a modifier inspector that hold keyed parameters: the header takes the accent color and shows
 * how many of its controls have keys on their tracks (or a field expression). Only in a timeline (there is a sink); the
 * form editor has no tracks and shows plain sections.
 * <p>
 * The panel registers each control with the parameters it writes; a control counts once however many channels it has
 * (a color is four). The count is refreshed a few times a second while the panel is drawn, so a key added, moved or
 * removed anywhere (the dope sheet, undo) shows without each editor telling the panel.
 */
public final class ModifierKeyMarkers
{
    private static final long REFRESH_MS = 250L;
    /* Frames after a new selection in which its row is kept in view while the panel lays out again */
    private static final int REVEAL_FRAMES = 45;

    private final Map<UIElement, Supplier<List<String>>> controls = new LinkedHashMap<>();
    private final Set<UISection> marked = new HashSet<>();
    private long lastRefresh;
    private ModifierAnimatableSink sink;
    private UIElement revealed;
    private int revealFrames;

    /** @param params the parameters the control writes, asked again at each refresh (they may follow a focused limb) */
    public void register(UIElement control, Supplier<List<String>> params)
    {
        if (control != null && params != null)
        {
            this.controls.put(control, params);
        }
    }

    /** Refreshes the markers when they are due; {@code panel} bounds the search for the section of a control. */
    public void update(UIElement panel, ModifierAnimatableSink sink)
    {
        long now = System.currentTimeMillis();

        if (now - this.lastRefresh < REFRESH_MS)
        {
            return;
        }

        this.lastRefresh = now;
        this.sink = sink;
        this.attachUnderlays(panel);

        Map<UISection, Integer> counts = new HashMap<>();

        if (sink != null)
        {
            for (Map.Entry<UIElement, Supplier<List<String>>> entry : this.controls.entrySet())
            {
                UISection section = sectionOf(entry.getKey(), panel);

                if (section != null && hasKeys(sink, entry.getValue().get()))
                {
                    counts.merge(section, 1, Integer::sum);
                }
            }
        }

        for (UISection section : this.marked)
        {
            if (!counts.containsKey(section))
            {
                section.clearAccent();
            }
        }

        this.marked.clear();

        int accent = BBSSettings.primaryColor.get();

        for (Map.Entry<UISection, Integer> entry : counts.entrySet())
        {
            UISection section = entry.getKey();

            if (section.hasAccent())
            {
                section.badge(entry.getValue());
            }
            else
            {
                section.accent(accent, entry.getValue());
            }

            this.marked.add(section);
        }
    }

    /**
     * Makes the sections paint a wash behind the row of every control whose track holds the key selected in the timeline, so a key
     * of a child track says which row of the inspector it is. It goes under the controls, over the fill of the section, and the
     * clip of the scrolled view cuts it like the rest.
     */
    /**
     * Scrolls the inspector so the row of the key that has just been selected is in view. Rows that show up or go away above it
     * while the panel lays out (a mode that brings new trackpads) move it, so it is looked at for some frames, not once.
     */
    public void reveal(UIScrollView view)
    {
        if (this.sink == null || view == null)
        {
            return;
        }

        UIElement selected = null;

        for (Map.Entry<UIElement, Supplier<List<String>>> entry : this.controls.entrySet())
        {
            UIElement control = entry.getKey();

            if (control.isVisible() && control.area.w > 0 && isSelected(this.sink, entry.getValue().get()))
            {
                selected = control;

                break;
            }
        }

        if (selected != this.revealed)
        {
            this.revealed = selected;
            this.revealFrames = selected == null ? 0 : REVEAL_FRAMES;
        }

        if (selected == null || this.revealFrames <= 0)
        {
            return;
        }

        this.revealFrames -= 1;

        int top = selected.area.y - 2;
        int bottom = selected.area.ey() + 2;

        if (bottom - top >= view.area.h || (top >= view.area.y && bottom <= view.area.ey()))
        {
            return;
        }

        /* The scroll is measured from the top of the content, which the areas are already moved by */
        int offset = (int) view.scroll.getScroll() - view.area.y;

        view.scroll.scrollIntoView(top + offset, 0, 0);
        view.scroll.scrollIntoView(bottom + offset, 0, 0);
    }

    private void attachUnderlays(UIElement panel)
    {
        Set<UISection> sections = new HashSet<>();

        for (UIElement control : this.controls.keySet())
        {
            UISection section = sectionOf(control, panel);

            if (section != null)
            {
                sections.add(section);
            }
        }

        for (UISection section : sections)
        {
            section.underlay((context) -> this.paintSelected(context, section, panel));
        }
    }

    private void paintSelected(UIContext context, UISection section, UIElement panel)
    {
        if (this.sink == null)
        {
            return;
        }

        int selectedWash = Colors.setA(BBSSettings.primaryColor.get(), 0.28F);
        int hoverWash = Colors.setA(BBSSettings.primaryColor.get(), 0.14F);

        for (Map.Entry<UIElement, Supplier<List<String>>> entry : this.controls.entrySet())
        {
            UIElement control = entry.getKey();

            if (!control.isVisible() || control.area.w <= 0 || sectionOf(control, panel) != section)
            {
                continue;
            }

            /* The key picked in the timeline is marked stronger than the track the mouse is over */
            boolean selected = isSelected(this.sink, entry.getValue().get());

            if (!selected && !isHovered(this.sink, entry.getValue().get()))
            {
                continue;
            }

            /* A control in a row with its label: the whole row; a control on its own: itself */
            UIElement row = control.getParent();
            Area area = row != null && !(row instanceof UISection) && row.area.h <= control.area.h + 8 ? row.area : control.area;

            context.batcher.box(area.x - 2, control.area.y - 2, area.ex() + 2, control.area.ey() + 2, selected ? selectedWash : hoverWash);
        }
    }

    private static boolean isHovered(ModifierAnimatableSink sink, List<String> params)
    {
        if (params == null)
        {
            return false;
        }

        for (String param : params)
        {
            if (param != null && !param.isEmpty() && sink.isHovered(param))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean isSelected(ModifierAnimatableSink sink, List<String> params)
    {
        if (params == null)
        {
            return false;
        }

        for (String param : params)
        {
            if (param != null && !param.isEmpty() && sink.isSelected(param))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean hasKeys(ModifierAnimatableSink sink, List<String> params)
    {
        if (params == null)
        {
            return false;
        }

        for (String param : params)
        {
            if (param != null && !param.isEmpty() && sink.hasKeys(param))
            {
                return true;
            }
        }

        return false;
    }

    /** The nearest section above a mounted control, below the panel; {@code null} when it is not mounted there. */
    private static UISection sectionOf(UIElement control, UIElement panel)
    {
        for (UIElement node = control.getParent(); node != null && node != panel; node = node.getParent())
        {
            if (node instanceof UISection section)
            {
                return section;
            }
        }

        return null;
    }
}
