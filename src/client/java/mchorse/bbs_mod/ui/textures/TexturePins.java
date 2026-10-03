package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.resources.Link;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pinned favorite folders and texture links.
 */
public class TexturePins
{
    private static final List<Link> PINS = new ArrayList<>();
    private static boolean loaded = false;

    public static boolean canPin(Link link)
    {
        return link != null && !link.source.isEmpty();
    }

    public static List<Link> getPins()
    {
        load();
        return Collections.unmodifiableList(PINS);
    }

    public static boolean isPinned(Link link)
    {
        if (link == null)
        {
            return false;
        }

        load();

        Link normalized = TextureEntry.folderLink(link);

        return PINS.contains(normalized) || PINS.contains(link);
    }

    public static void pin(Link link)
    {
        if (link == null)
        {
            return;
        }

        Link normalized = TextureEntry.folderLink(link);

        if (!canPin(normalized) || isPinned(normalized))
        {
            return;
        }

        PINS.add(normalized);
        save();
    }

    public static void unpin(Link link)
    {
        load();

        if (link == null)
        {
            return;
        }

        Link normalized = TextureEntry.folderLink(link);

        if (PINS.remove(normalized) || PINS.remove(link))
        {
            save();
        }
    }

    public static void toggle(Link link)
    {
        if (isPinned(link))
        {
            unpin(link);
        }
        else
        {
            pin(link);
        }
    }

    private static File getPinsFile()
    {
        return BBSMod.getSettingsPath("textures/pins.json");
    }

    private static void load()
    {
        if (loaded)
        {
            return;
        }

        loaded = true;
        PINS.clear();

        File file = getPinsFile();

        if (file.exists())
        {
            try
            {
                BaseType base = DataToString.read(file);

                if (base != null && base.isList())
                {
                    ListType list = base.asList();

                    for (int i = 0; i < list.size(); i++)
                    {
                        String str = list.getString(i);

                        if (str != null && !str.isEmpty())
                        {
                            PINS.add(Link.create(str));
                        }
                    }
                }
            }
            catch (Exception ignored)
            {}
        }
        else
        {
            PINS.add(Link.assets("textures/"));
            PINS.add(Link.assets("models/"));
            PINS.add(new Link("minecraft", "textures/"));
            save();
        }
    }

    private static void save()
    {
        File file = getPinsFile();

        try
        {
            if (file.getParentFile() != null)
            {
                file.getParentFile().mkdirs();
            }

            ListType list = new ListType();

            for (Link link : PINS)
            {
                list.addString(link.toString());
            }

            DataToString.writeSilently(file, list, true);
        }
        catch (Exception ignored)
        {}
    }
}
