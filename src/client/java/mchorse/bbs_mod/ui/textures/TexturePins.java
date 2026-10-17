package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Favorites use the settings Value system; the legacy file is read once and retained. */
public final class TexturePins
{
    private TexturePins()
    {}

    public static boolean canPin(Link link)
    {
        return link != null && !link.source.isEmpty();
    }

    public static List<Link> getPins()
    {
        List<Link> pins = new ArrayList<>();

        for (ValueLink value : BBSSettings.texturePins.getList())
        {
            if (value.get() != null)
            {
                pins.add(value.get());
            }
        }

        return List.copyOf(pins);
    }

    public static boolean isPinned(Link link)
    {
        return canPin(link) && getPins().contains(normalize(link));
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

    public static void pin(Link link)
    {
        if (!canPin(link))
        {
            return;
        }

        List<Link> pins = new ArrayList<>(getPins());
        Link normalized = normalize(link);

        if (!pins.contains(normalized))
        {
            pins.add(normalized);
            store(pins);
        }
    }

    public static void unpin(Link link)
    {
        if (!canPin(link))
        {
            return;
        }

        List<Link> pins = new ArrayList<>(getPins());

        if (pins.remove(normalize(link)))
        {
            store(pins);
        }
    }

    public static void store(List<Link> pins)
    {
        BBSSettings.texturePins.preNotify();
        BBSSettings.texturePins.getAllTyped().clear();

        for (Link link : pins.stream().distinct().toList())
        {
            BBSSettings.texturePins.add(new ValueLink("", link));
        }

        BBSSettings.texturePins.sync();
        BBSSettings.texturePins.postNotify();
        BBSSettings.texturePinsMigrated.set(true);
    }

    private static Link normalize(Link link)
    {
        return TextureFiles.isTexture(link) ? link : TextureEntry.folderLink(link);
    }

    public static void migrate()
    {
        if (BBSSettings.texturePinsMigrated.get())
        {
            return;
        }

        File file = BBSMod.getSettingsPath("textures/pins.json");
        List<Link> pins = new ArrayList<>();

        if (file.exists())
        {
            try
            {
                BaseType data = DataToString.read(file);

                if (data == null || !data.isList())
                {
                    return;
                }

                for (BaseType value : data.asList())
                {
                    if (value.isString() && !value.asString().isBlank())
                    {
                        pins.add(Link.create(value.asString()));
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                return;
            }
        }
        else
        {
            pins.add(Link.assets("textures/"));
            pins.add(Link.assets("models/"));
            pins.add(new Link("minecraft", "textures/"));
        }

        store(pins);
        BBSSettings.texturePinsMigrated.set(true);
    }
}
