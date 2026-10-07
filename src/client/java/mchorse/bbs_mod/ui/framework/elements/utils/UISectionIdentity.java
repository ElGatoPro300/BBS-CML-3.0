package mchorse.bbs_mod.ui.framework.elements.utils;

import mchorse.bbs_mod.l10n.keys.CompoundKey;
import mchorse.bbs_mod.l10n.keys.FormatKey;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.l10n.keys.LangKey;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.UISection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Stable section paths omit layout wrappers and translated display text. */
public final class UISectionIdentity
{
    private UISectionIdentity()
    {}

    public static String resolve(UISection section)
    {
        List<String> path = new ArrayList<>();
        UIElement element = section;

        while (element != null)
        {
            if (element instanceof UISection group)
            {
                String id = group.getStateId();
                path.add("section:" + encode(id == null ? key(group.title.label) : id) + ":" + ordinal(group));
            }
            else if (!transparent(element))
            {
                path.add("owner:" + type(element).getName());
            }

            element = element.getParent();
        }

        Collections.reverse(path);

        return String.join("/", path);
    }

    private static String key(IKey key)
    {
        if (key instanceof LangKey lang)
        {
            return "lang:" + lang.key;
        }
        if (key instanceof FormatKey format)
        {
            /* Arguments may describe the current selection; the section keeps one preference. */
            return key(format.lang);
        }
        if (key instanceof CompoundKey compound)
        {
            List<String> parts = new ArrayList<>();

            for (IKey part : compound.keys)
            {
                parts.add(encode(key(part)));
            }

            return "compound:" + String.join("+", parts);
        }

        /* Constant titles are identifiers or user data rather than localized UI labels. */
        return "data:" + key.get();
    }

    private static int ordinal(UISection section)
    {
        UIElement parent = section.getParent();

        while (parent != null && transparent(parent))
        {
            parent = parent.getParent();
        }

        if (parent == null)
        {
            return 0;
        }

        List<UISection> peers = new ArrayList<>();
        collect(parent, peers);
        String id = section.getStateId() == null ? key(section.title.label) : section.getStateId();
        int index = 0;

        for (UISection peer : peers)
        {
            if (peer == section)
            {
                return index;
            }
            String other = peer.getStateId() == null ? key(peer.title.label) : peer.getStateId();

            if (id.equals(other))
            {
                index++;
            }
        }

        return index;
    }

    private static void collect(UIElement parent, List<UISection> sections)
    {
        for (IUIElement child : parent.getChildren())
        {
            if (child instanceof UISection section)
            {
                sections.add(section);
            }
            else if (child instanceof UIElement element && transparent(element))
            {
                collect(element, sections);
            }
        }
    }

    private static boolean transparent(UIElement element)
    {
        return !(element instanceof UISection) && (element instanceof UIScrollView
            || type(element).getPackageName().startsWith("mchorse.bbs_mod.ui.framework."));
    }

    private static Class<?> type(UIElement element)
    {
        Class<?> type = element.getClass();

        while (type.isAnonymousClass() || type.isSynthetic())
        {
            type = type.getSuperclass();
        }

        return type;
    }

    private static String encode(String value)
    {
        return value.replace("%", "%25").replace("/", "%2F").replace(":", "%3A").replace("+", "%2B");
    }
}
