package mchorse.bbs_mod.text.style;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;

/** The saved styles, all in one file. Texts are linked to them by name. */
public final class TextStyleLibrary
{
    /** A value that is being dragged changes a style many times: it is written once it is still. */
    private static final long SAVE_DELAY_MS = 1000L;

    private final File file;
    private final Map<String, SavedTextStyle> styles = new ConcurrentSkipListMap<>();
    private volatile long changed;

    public TextStyleLibrary(File file)
    {
        this.file = file;

        if (!file.isFile())
        {
            return;
        }

        try
        {
            BaseType data = DataToString.read(file);

            if (data != null && data.isMap())
            {
                for (String name : data.asMap().keys())
                {
                    this.styles.put(name, SavedTextStyle.fromData(data.asMap().getMap(name)));
                }
            }
        }
        catch (IOException exception)
        {
            exception.printStackTrace();
        }
    }

    public List<String> getNames()
    {
        return new ArrayList<>(this.styles.keySet());
    }

    /** @return the style, or {@code null} when there is none with this name */
    public SavedTextStyle get(String name)
    {
        return name.isEmpty() ? null : this.styles.get(name);
    }

    public void put(String name, SavedTextStyle style)
    {
        this.styles.put(name, style);
        this.changed = System.currentTimeMillis();
    }

    /** The texts that were linked to it keep their look. */
    public void remove(String name)
    {
        this.styles.remove(name);
        this.changed = System.currentTimeMillis();
    }

    /** @param now whether to write what changed right away */
    public void save(boolean now)
    {
        if (this.changed == 0L || !now && System.currentTimeMillis() - this.changed < SAVE_DELAY_MS)
        {
            return;
        }

        MapType data = new MapType();

        this.styles.forEach((name, style) -> data.put(name, style.toData()));
        this.changed = 0L;
        DataToString.writeSilently(this.file, data, true);
    }
}
