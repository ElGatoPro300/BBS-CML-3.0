package mchorse.bbs_mod.settings.values.base;

import mchorse.bbs_mod.utils.DataPath;

import java.util.List;

public abstract class BaseValueGroup extends BaseValue
{
    public BaseValueGroup(String id)
    {
        super(id);
    }

    public abstract List<BaseValue> getAll();

    @Override
    public void reset()
    {
        for (BaseValue child : this.getAll())
        {
            child.reset();
        }
    }

    @Override
    public boolean isDefault()
    {
        for (BaseValue child : this.getAll())
        {
            if (!child.isDefault())
            {
                return false;
            }
        }

        return true;
    }

    public abstract BaseValue get(String key);

    public BaseValue getRecursively(DataPath path)
    {
        List<String> prefix = this.getPathSegments();
        int index = 0;
        if (!prefix.isEmpty() && path.size() >= prefix.size() && path.strings.subList(0, prefix.size()).equals(prefix))
        {
            index = prefix.size();
        }
        else if (path.size() > 0 && path.strings.getFirst().equals(this.getId())) index = 1;
        BaseValue current = this;
        while (current instanceof BaseValueGroup group && index < path.size())
        {
            current = group.get(path.strings.get(index++));
        }
        if (current == null || index != path.size())
        {
            throw new IllegalStateException("Property by path " + path + " can't be found!");
        }
        return current;
    }

    public abstract void copy(BaseValueGroup group);
}
