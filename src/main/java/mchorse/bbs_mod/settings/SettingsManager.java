package mchorse.bbs_mod.settings;

import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public class SettingsManager
{
    public final Map<String, Settings> modules = new LinkedHashMap<>();

    public void reload()
    {
        for (Settings settings : this.modules.values())
        {
            this.load(settings, settings.file);
        }
    }

    public boolean load(Settings settings, File file)
    {
        try
        {
            if (settings.loadPreferences())
            {
                return true;
            }
        }
        catch (IOException exception)
        {
            throw new IllegalStateException("bbs.storage.invalid_preferences: " + file, exception);
        }

        if (!file.exists())
        {
            settings.save(file);

            return false;
        }

        try
        {
            BaseType data = DataToString.read(file);

            if (data == null || !data.isMap())
            {
                throw new IOException("bbs.storage.invalid_preferences: " + file);
            }

            settings.fromData(data);

            return true;
        }
        catch (Exception e)
        {
            throw new IllegalStateException("bbs.storage.invalid_preferences: " + file, e);
        }
    }
}
