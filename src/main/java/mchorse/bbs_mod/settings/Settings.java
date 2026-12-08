package mchorse.bbs_mod.settings;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.storage.PreferenceStore;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Settings extends BaseValue
{
    public final Icon icon;
    public final File file;

    private PreferenceStore preferences;
    private volatile boolean saveFailed;

    public final Map<String, ValueGroup> categories = new LinkedHashMap<>();

    /* The icons of the categories that have their own in the settings panel; the others show the icon of the settings */
    private final Map<String, Icon> categoryIcons = new HashMap<>();

    public Settings(Icon icon, String id, File file)
    {
        super(id);

        this.icon = icon;
        this.file = file;
    }

    @Override
    public void postNotify(BaseValue value, int flag)
    {
        this.saveLater();
    }

    /** Sets the icon a category shows in the settings panel, in place of the icon of these settings. */
    public void setCategoryIcon(String category, Icon icon)
    {
        if (icon == null)
        {
            this.categoryIcons.remove(category);
        }
        else
        {
            this.categoryIcons.put(category, icon);
        }
    }

    /** @return the icon of a category, or {@code null} when it shows the icon of these settings */
    public Icon getCategoryIcon(String category)
    {
        return this.categoryIcons.get(category);
    }

    /**
     * Get a value from category by their ids
     */
    public BaseValue get(String category, String value)
    {
        ValueGroup cat = this.categories.get(category);

        if (cat != null)
        {
            return cat.get(value);
        }

        return null;
    }

    /**
     * Save later in a separate thread
     */
    public void saveLater()
    {
        SettingsThread.add(this);
    }

    /**
     * Save config to default location
     */
    public void save()
    {
        this.save(this.file);
    }

    public void preferences(PreferenceStore preferences)
    {
        this.preferences = preferences;
    }

    public boolean loadPreferences() throws IOException
    {
        if (this.preferences == null)
        {
            return false;
        }

        this.fromData(DataToString.fromString(this.preferences.load(this.toJson())));

        return true;
    }

    public boolean hasPreferences()
    {
        return this.preferences != null;
    }

    public boolean hasSaveFailed()
    {
        return this.saveFailed;
    }

    public boolean isLocal(BaseValue value)
    {
        List<String> path = value.getPathSegments();

        return this.preferences != null && path.size() >= 3 && this.preferences.isLocal(path.get(1), path.get(2));
    }

    public void setLocal(BaseValue value, boolean local)
    {
        SettingsThread.flush();
        List<String> path = value.getPathSegments();

        try
        {
            String data = this.preferences.setLocal(path.get(1), path.get(2), local, this.toJson());

            if (!local)
            {
                BaseType inherited = DataToString.fromString(data).asMap().getMap(path.get(1)).get(path.get(2));
                value.preNotify();
                value.fromData(inherited);
                value.postNotify();
            }

            this.saveFailed = false;
        }
        catch (IOException exception)
        {
            this.saveFailed = true;
            exception.printStackTrace();
        }
    }

    /**
     * Save config to given file
     */
    public boolean save(File file)
    {
        return this.saveJson(file, this.toJson());
    }

    public synchronized boolean saveJson(File file, String json)
    {
        try
        {
            if (this.preferences != null && this.file.equals(file))
            {
                this.preferences.save(json);
                this.saveFailed = false;
                return true;
            }

            if (file != null)
            {
                if (!file.getParentFile().isDirectory())
                {
                    file.getParentFile().mkdirs();
                }

                IOUtils.writeText(file, json);
            }

            this.saveFailed = false;
            return true;
        }
        catch (IOException e)
        {
            this.saveFailed = true;
            e.printStackTrace();
        }

        return false;
    }

    /**
     * Convert this config into JSON string
     */
    public String toJson()
    {
        return DataToString.toString(this.toData(), true);
    }

    @Override
    public BaseType toData()
    {
        MapType root = new MapType();

        for (Map.Entry<String, ValueGroup> entry : this.categories.entrySet())
        {
            root.put(entry.getKey(), entry.getValue().toData());
        }

        return root;
    }

    @Override
    public void fromData(BaseType data)
    {
        if (!data.isMap())
        {
            return;
        }

        MapType map = data.asMap();

        for (Map.Entry<String, ValueGroup> entry : this.categories.entrySet())
        {
            entry.getValue().fromData(map.getMap(entry.getKey()));
        }
    }
}
