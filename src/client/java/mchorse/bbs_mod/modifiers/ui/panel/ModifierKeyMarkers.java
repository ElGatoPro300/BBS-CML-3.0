package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.ui.timeline.ModifierAnimatableSink;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;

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

    private final Map<UIElement, Supplier<List<String>>> controls = new LinkedHashMap<>();
    private final Set<UISection> marked = new HashSet<>();
    private long lastRefresh;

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
