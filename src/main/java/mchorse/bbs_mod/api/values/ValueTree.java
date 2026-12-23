package mchorse.bbs_mod.api.values;

import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.List;

/** Reads any tree of values by path: what a film, a replay or a clip holds, without a list of its fields. */
@Experimental
public final class ValueTree
{
    /** @return the value at a path relative to the root, or null; an empty path is the root */
    public static BaseValue resolve(BaseValue root, List<String> path)
    {
        BaseValue current = root;

        for (String segment : path)
        {
            if (!(current instanceof BaseValueGroup group))
            {
                return null;
            }

            current = group.get(segment);
        }

        return current;
    }

    /** @return a copy of the data at a path, or null when there is no such value or it is empty */
    public static BaseType read(BaseValue root, List<String> path)
    {
        BaseValue value = resolve(root, path);

        return value == null ? null : copyData(value);
    }

    /** @return the node at a path, or null when there is no such value */
    public static ValueNode describe(BaseValue root, List<String> path)
    {
        BaseValue value = resolve(root, path);

        return value == null ? null : createNode(value, path);
    }

    /** @return the nodes right below a path, in order; empty when there is nothing below it */
    public static List<ValueNode> children(BaseValue root, List<String> path)
    {
        List<ValueNode> nodes = new ArrayList<>();

        if (!(resolve(root, path) instanceof BaseValueGroup group))
        {
            return nodes;
        }

        List<BaseValue> children = group.getAll();

        for (int i = 0; i < children.size(); i++)
        {
            BaseValue child = children.get(i);
            List<String> childPath = new ArrayList<>(path);

            /* The keyframes of a channel have no id of their own: they are found by index */
            childPath.add(group.get(child.getId()) == child ? child.getId() : String.valueOf(i));
            nodes.add(createNode(child, childPath));
        }

        return nodes;
    }

    private static ValueNode createNode(BaseValue value, List<String> path)
    {
        int children = value instanceof BaseValueGroup group ? group.getAll().size() : 0;
        ValueNode.Kind kind = getKind(value);
        BaseType data = kind == ValueNode.Kind.VALUE ? copyData(value) : null;

        return new ValueNode(List.copyOf(path), value.getClass().getSimpleName(), kind, getKeyframeType(value), children, data);
    }

    private static ValueNode.Kind getKind(BaseValue value)
    {
        if (value instanceof KeyframeChannel<?>)
        {
            return ValueNode.Kind.CHANNEL;
        }

        if (value instanceof BaseValueGroup group)
        {
            BaseType data = group.toData();

            return data != null && data.isList() ? ValueNode.Kind.LIST : ValueNode.Kind.GROUP;
        }

        return ValueNode.Kind.VALUE;
    }

    private static String getKeyframeType(BaseValue value)
    {
        IKeyframeFactory<?> factory = null;

        if (value instanceof KeyframeChannel<?> channel)
        {
            factory = channel.getFactory();
        }
        else if (value instanceof BaseKeyframeFactoryValue<?> property)
        {
            factory = property.getFactory();
        }

        String key = factory == null ? null : CollectionUtils.getKey(KeyframeFactories.FACTORIES, factory);

        return key == null ? "" : key;
    }

    private static BaseType copyData(BaseValue value)
    {
        BaseType data = value.toData();

        return data == null ? null : data.copy();
    }

    private ValueTree()
    {}
}
