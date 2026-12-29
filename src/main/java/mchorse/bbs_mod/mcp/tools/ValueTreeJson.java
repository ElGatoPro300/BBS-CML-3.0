package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.values.ValueNode;
import mchorse.bbs_mod.api.values.ValueTree;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** Writes a part of a document that a model can read: a few levels, one page at a time, never more than a limit. */
public final class ValueTreeJson
{
    /** Around a quarter as many tokens */
    public static final int MAX_LENGTH = 60000;

    /**
     * @param depth how many levels below the path are opened
     * @param offset the first child of the path to write; the levels below start at their first one
     * @param limit how many children of each value are written
     */
    public static JsonObject describe(BaseValue root, List<String> path, int depth, int offset, int limit)
    {
        ValueNode node = ValueTree.describe(root, path);

        if (node == null)
        {
            throw new McpToolException("There is no value at " + path);
        }

        return limit(describe(root, node, depth, offset, limit, true));
    }

    /** @return the whole data of a value, the way it is written back */
    public static JsonObject read(BaseValue root, List<String> path)
    {
        if (ValueTree.resolve(root, path) == null)
        {
            throw new McpToolException("There is no value at " + path);
        }

        BaseType data = ValueTree.read(root, path);
        JsonObject object = new JsonObject();

        object.add("path", toArray(path));

        if (data != null)
        {
            object.add("data", DataJson.toJson(data));
        }

        return limit(object);
    }

    public static JsonArray toArray(List<String> path)
    {
        JsonArray array = new JsonArray();

        path.forEach(array::add);

        return array;
    }

    private static JsonObject describe(BaseValue root, ValueNode node, int depth, int offset, int limit, boolean top)
    {
        JsonObject object = new JsonObject();
        List<String> path = node.path();

        if (top)
        {
            object.add("path", toArray(path));
        }
        else
        {
            object.addProperty("id", path.get(path.size() - 1));
        }

        object.addProperty("type", node.type());

        if (!node.keyframeType().isEmpty())
        {
            object.addProperty("keyframe_type", node.keyframeType());
        }

        if (node.data() != null)
        {
            object.add("data", DataJson.toJson(node.data()));
        }

        if (node.children() == 0)
        {
            return object;
        }

        object.addProperty("count", node.children());

        if (depth > 0)
        {
            JsonArray children = new JsonArray();
            List<ValueNode> nodes = ValueTree.children(root, path);

            for (int i = offset; i < nodes.size() && i < offset + limit; i++)
            {
                children.add(describe(root, nodes.get(i), depth - 1, 0, limit, false));
            }

            object.add("children", children);
        }

        return object;
    }

    /** @return the same object, when it is not longer than what a model can take */
    public static JsonObject limit(JsonObject object)
    {
        int length = object.toString().length();

        if (length > MAX_LENGTH)
        {
            throw new McpToolException("The answer would have " + length + " characters, and the limit is " + MAX_LENGTH
                + ": ask for a deeper path, a smaller depth or a smaller limit");
        }

        return object;
    }

    private ValueTreeJson()
    {}
}
