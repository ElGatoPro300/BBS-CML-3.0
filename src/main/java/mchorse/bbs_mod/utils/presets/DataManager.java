package mchorse.bbs_mod.utils.presets;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.InputStream;

public abstract class DataManager
{
    private MapType data = new MapType();

    public void clear()
    {
        this.data = new MapType();
    }

    public MapType getData(String group)
    {
        MapType newData;

        if (data.has(group))
        {
            return data.getMap(group);
        }

        newData = new MapType();

        try (InputStream stream = BBSMod.getProvider().getAsset(getFile(group)))
        {
            newData = DataToString.mapFromString(IOUtils.readText(stream));
        }
        catch (FileNotFoundException e)
        {}
        catch (Exception e)
        {
            e.printStackTrace();
        }

        data.put(group, newData);

        return newData;
    }

    public boolean hasData(String group, String key)
    {
        if (group == null || group.isEmpty() || key == null || key.isEmpty())
        {
            return false;
        }

        return this.getData(group).has(key);
    }

    public void saveData(String group, String key, MapType pose)
    {
        if (group == null || group.isEmpty() || key == null || key.isEmpty())
        {
            System.err.println("Can't save empty pose group!");

            return;
        }

        MapType groupData = this.getData(group);

        groupData.put(key, pose);
        this.writeData(group, groupData);
    }

    public boolean deleteData(String group, String key)
    {
        if (group == null || group.isEmpty() || key == null || key.isEmpty())
        {
            return false;
        }

        MapType groupData = this.getData(group);

        if (!groupData.has(key))
        {
            return false;
        }

        groupData.remove(key);
        this.writeData(group, groupData);

        return true;
    }

    public boolean renameData(String group, String oldKey, String newKey)
    {
        if (group == null || group.isEmpty() || oldKey == null || oldKey.isEmpty() || newKey == null || newKey.isEmpty())
        {
            return false;
        }

        if (oldKey.equals(newKey))
        {
            return true;
        }

        MapType groupData = this.getData(group);

        if (!groupData.has(oldKey) || groupData.has(newKey))
        {
            return false;
        }

        MapType entry = groupData.getMap(oldKey);

        groupData.remove(oldKey);
        groupData.put(newKey, entry);
        this.writeData(group, groupData);

        return true;
    }

    public void flushData(String group)
    {
        if (group == null || group.isEmpty())
        {
            return;
        }

        this.writeData(group, this.getData(group));
    }

    public File getFilePath(String group)
    {
        if (group == null || group.isEmpty())
        {
            return null;
        }

        return BBSMod.getProvider().getFile(this.getFile(group));
    }

    private void writeData(String group, MapType groupData)
    {
        File file = this.getFilePath(group);

        if (file != null)
        {
            file.getParentFile().mkdirs();

            DataToString.writeSilently(file, groupData, true);
        }
    }

    protected abstract Link getFile(String group);
}
